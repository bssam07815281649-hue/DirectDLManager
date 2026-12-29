package io.directdl.manager.app.download

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.directdl.manager.app.DirectDLApp
import io.directdl.manager.app.R
import io.directdl.manager.app.data.AppDatabase
import io.directdl.manager.app.data.DownloadDao
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.data.DownloadStatus
import io.directdl.manager.app.util.ContentKind
import io.directdl.manager.app.util.FormatUtils
import io.directdl.manager.app.util.MediaCategory
import io.directdl.manager.app.util.MediaMetadataParser
import io.directdl.manager.app.util.ParsedMediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class FileDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val dao: DownloadDao = AppDatabase.getInstance(appContext).downloadDao()
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
        if (downloadId <= 0L) return@withContext Result.failure()

        var entity = dao.getById(downloadId) ?: return@withContext Result.failure()
        if (entity.status == DownloadStatus.COMPLETED) return@withContext Result.success()

        val metadata = ParsedMediaMetadata(
            kind = runCatching { ContentKind.valueOf(entity.contentKind) }.getOrDefault(ContentKind.OTHER),
            title = entity.seriesTitle,
            seasonNumber = entity.seasonNumber,
            episodeNumber = entity.episodeNumber,
            year = entity.year
        )
        val subFolder = metadata.relativeFolderSegment()
        val downloadDir = MediaStoreHelper.getAppDownloadsDir(applicationContext, subFolder)
        val partFile = File(downloadDir, "task_${entity.id}.part")
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        try {
            setForeground(createForegroundInfo(entity.id, entity.fileName, 0, true))
        } catch (_: Exception) {
            // Foreground service may be restricted on some OS states; continue download
        }

        dao.updateStatus(entity.id, DownloadStatus.DOWNLOADING)

        try {
            val requestBuilder = Request.Builder().url(entity.url)
            if (!entity.userAgent.isNullOrBlank()) {
                requestBuilder.header("User-Agent", entity.userAgent)
            } else {
                requestBuilder.header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
            }
            if (!entity.cookies.isNullOrBlank()) {
                requestBuilder.header("Cookie", entity.cookies)
            }
            if (!entity.referer.isNullOrBlank()) {
                requestBuilder.header("Referer", entity.referer)
            }
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416 && partFile.exists()) {
                        // Range not satisfiable: start fresh
                        partFile.delete()
                        existingBytes = 0L
                        return@withContext Result.retry()
                    }
                    val msg = "خطأ من الخادم: HTTP ${response.code}"
                    dao.updateStatus(entity.id, DownloadStatus.FAILED, msg)
                    return@withContext Result.failure()
                }

                val isResumed = response.code == 206
                if (!isResumed && existingBytes > 0L) {
                    partFile.delete()
                    existingBytes = 0L
                }

                val body = response.body ?: run {
                    dao.updateStatus(entity.id, DownloadStatus.FAILED, "استجابة فارغة من الخادم")
                    return@withContext Result.failure()
                }

                val contentLength = body.contentLength()
                val totalBytes = when {
                    contentLength > 0L && isResumed -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> entity.totalBytes
                }

                val contentDisposition = response.header("Content-Disposition")
                val contentType = response.header("Content-Type")

                // Resolve file name and MIME using headers before streaming
                val resolved = FormatUtils.resolveFileNameAndMime(
                    url = entity.url,
                    contentDisposition = contentDisposition,
                    contentType = contentType,
                    suggestedName = entity.fileName,
                    isSubtitleHint = entity.isSubtitleHint
                )

                entity = entity.copy(
                    fileName = resolved.fileName,
                    extension = resolved.extension,
                    mimeType = resolved.mimeType,
                    category = resolved.category.name,
                    totalBytes = totalBytes
                )
                dao.update(entity)

                val buffer = ByteArray(64 * 1024)
                var downloaded = existingBytes
                var sniffDone = existingBytes > 0L
                var lastReportTime = System.currentTimeMillis()
                var bytesSinceReport = 0L

                FileOutputStream(partFile, isResumed).use { out ->
                    body.byteStream().use { input ->
                        while (!isStopped) {
                            val read = input.read(buffer)
                            if (read == -1) break

                            // Magic-byte sniffing on the very first chunk!
                            // Crucial for Vodo: detects tiny subtitle files wrongly labeled as `.mp4`!
                            if (!sniffDone && read > 0) {
                                val firstChunk = if (read < buffer.size) buffer.copyOfRange(0, read) else buffer
                                val sniffed = FormatUtils.sniffSubtitleFormat(firstChunk)
                                if (sniffed != null) {
                                    val fixedName = FormatUtils.replaceExtension(entity.fileName, sniffed.extension)
                                    entity = entity.copy(
                                        fileName = fixedName,
                                        extension = sniffed.extension,
                                        mimeType = sniffed.mimeType,
                                        category = MediaCategory.SUBTITLE.name
                                    )
                                    dao.update(entity)
                                }
                                sniffDone = true
                            }

                            out.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceReport += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportTime >= 500L) {
                                val elapsedSec = ((now - lastReportTime).coerceAtLeast(1L)) / 1000.0
                                val speed = (bytesSinceReport / elapsedSec).toLong()
                                dao.updateProgress(entity.id, downloaded, totalBytes, speed, now)
                                val pct = if (totalBytes > 0L) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                                notificationManager.notify(
                                    entity.id.toInt(),
                                    buildProgressNotification(entity.id, entity.fileName, pct, totalBytes <= 0L)
                                )
                                lastReportTime = now
                                bytesSinceReport = 0L
                            }
                        }
                    }
                }

                if (isStopped) {
                    dao.updateStatus(entity.id, DownloadStatus.PAUSED)
                    return@withContext Result.retry()
                }

                // Second-pass sniff for small completed files (in case first chunk was tiny)
                if (partFile.length() in 1L..(5L * 1024L * 1024L)) {
                    val sample = partFile.inputStream().use { inp ->
                        val arr = ByteArray(minOf(partFile.length().toInt(), 4096))
                        val n = inp.read(arr)
                        if (n > 0) arr.copyOfRange(0, n) else ByteArray(0)
                    }
                    val sniffed = FormatUtils.sniffSubtitleFormat(sample)
                    if (sniffed != null && entity.category != MediaCategory.SUBTITLE.name) {
                        val fixedName = FormatUtils.replaceExtension(entity.fileName, sniffed.extension)
                        entity = entity.copy(
                            fileName = fixedName,
                            extension = sniffed.extension,
                            mimeType = sniffed.mimeType,
                            category = MediaCategory.SUBTITLE.name
                        )
                    }
                }

                // Ensure Arabic subtitles are saved cleanly as UTF-8 so ExoPlayer renders them perfectly
                if (entity.category == MediaCategory.SUBTITLE.name && partFile.length() <= 5L * 1024L * 1024L) {
                    try {
                        val rawBytes = partFile.readBytes()
                        val decoded = FormatUtils.decodeSubtitleText(rawBytes)
                        if (decoded.isNotEmpty()) {
                            partFile.writeText(decoded, StandardCharsets.UTF_8)
                        }
                    } catch (_: Exception) {
                        // Keep original file if decoding fails
                    }
                }

                // Re-parse metadata if filename improved after Content-Disposition / sniffing
                val reparsed = MediaMetadataParser.parse(
                    fileName = entity.fileName,
                    pageTitle = entity.pageTitle,
                    sourceUrl = entity.url,
                    category = runCatching { MediaCategory.valueOf(entity.category) }.getOrDefault(MediaCategory.OTHER)
                )
                val finalMeta = if (entity.seriesTitle == "غير مصنف" || MediaMetadataParser.isOpaqueName(entity.seriesTitle)) {
                    reparsed
                } else {
                    metadata
                }
                val finalDir = MediaStoreHelper.getAppDownloadsDir(applicationContext, finalMeta.relativeFolderSegment())
                val finalFile = MediaStoreHelper.uniqueFile(finalDir, FormatUtils.sanitizeFileName(entity.fileName))
                if (partFile.absolutePath != finalFile.absolutePath) {
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                }

                // Copy to public Downloads/DirectDL/<Series>/<Season>/
                val publicUri = MediaStoreHelper.saveToDownloads(
                    context = applicationContext,
                    sourceFile = finalFile,
                    displayName = entity.fileName,
                    mimeType = entity.mimeType,
                    relativeSubFolder = finalMeta.relativeFolderSegment()
                )

                val finalSize = finalFile.length()
                val completedEntity = entity.copy(
                    status = DownloadStatus.COMPLETED,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize,
                    speedBytesPerSec = 0L,
                    localPath = finalFile.absolutePath,
                    publicUri = publicUri?.toString(),
                    errorMessage = null,
                    contentKind = finalMeta.kind.name,
                    seriesTitle = finalMeta.title,
                    seasonNumber = finalMeta.seasonNumber,
                    episodeNumber = finalMeta.episodeNumber,
                    year = finalMeta.year,
                    updatedAt = System.currentTimeMillis()
                )
                dao.update(completedEntity)

                // Automatically pair video <-> subtitle!
                autoLinkMediaPair(completedEntity)

                notificationManager.notify(
                    completedEntity.id.toInt(),
                    buildCompleteNotification(completedEntity)
                )
                Result.success()
            }
        } catch (e: Exception) {
            if (runAttemptCount < 3) {
                dao.updateStatus(entity.id, DownloadStatus.PAUSED, "انقطع الاتصال، سيتم الاستئناف تلقائياً")
                Result.retry()
            } else {
                dao.updateStatus(entity.id, DownloadStatus.FAILED, e.localizedMessage ?: "فشل التنزيل")
                Result.failure()
            }
        }
    }

    private suspend fun autoLinkMediaPair(completed: DownloadEntity) {
        val localPath = completed.localPath ?: return
        when (completed.category) {
            MediaCategory.SUBTITLE.name -> {
                // Link to any completed video with the same groupKey
                if (!completed.groupKey.isNullOrBlank()) {
                    val videos = dao.getCompletedVideosByGroup(completed.groupKey)
                    for (video in videos) {
                        dao.linkSubtitle(video.id, localPath, completed.id)
                    }
                }
                // Or matching same series + season + episode
                if (completed.contentKind == ContentKind.SERIES.name &&
                    completed.episodeNumber != null
                ) {
                    val allVideos = dao.getCompletedVideos()
                    for (video in allVideos) {
                        if (video.linkedSubtitlePath == null &&
                            video.seriesTitle.equals(completed.seriesTitle, ignoreCase = true) &&
                            video.seasonNumber == completed.seasonNumber &&
                            video.episodeNumber == completed.episodeNumber
                        ) {
                            dao.linkSubtitle(video.id, localPath, completed.id)
                        }
                    }
                }
            }
            MediaCategory.VIDEO.name -> {
                // Check same groupKey first
                if (!completed.groupKey.isNullOrBlank()) {
                    val subs = dao.getCompletedSubtitlesByGroup(completed.groupKey)
                    val best = subs.firstOrNull { !it.localPath.isNullOrBlank() }
                    if (best != null) {
                        dao.linkSubtitle(completed.id, best.localPath, best.id)
                        return
                    }
                }
                // Otherwise match same series + season + episode
                if (completed.contentKind == ContentKind.SERIES.name && completed.episodeNumber != null) {
                    val allSubs = dao.getCompletedSubtitles()
                    val match = allSubs.firstOrNull { sub ->
                        !sub.localPath.isNullOrBlank() &&
                            sub.seriesTitle.equals(completed.seriesTitle, ignoreCase = true) &&
                            sub.seasonNumber == completed.seasonNumber &&
                            sub.episodeNumber == completed.episodeNumber
                    }
                    if (match != null) {
                        dao.linkSubtitle(completed.id, match.localPath, match.id)
                    }
                }
            }
        }
    }

    private fun createForegroundInfo(id: Long, title: String, progress: Int, indeterminate: Boolean): ForegroundInfo {
        val notification = buildProgressNotification(id, title, progress, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id.toInt(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id.toInt(), notification)
        }
    }

    private fun buildProgressNotification(id: Long, title: String, progress: Int, indeterminate: Boolean) =
        NotificationCompat.Builder(applicationContext, DirectDLApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("جاري التنزيل")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()

    private fun buildCompleteNotification(entity: DownloadEntity) =
        NotificationCompat.Builder(applicationContext, DirectDLApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(
                if (entity.category == MediaCategory.SUBTITLE.name) "اكتمل تنزيل الترجمة" else "اكتمل التنزيل"
            )
            .setContentText("${entity.fileName} (${FormatUtils.formatBytes(entity.totalBytes)})")
            .setAutoCancel(true)
            .build()

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        fun workNameFor(id: Long) = "directdl_task_$id"
    }
}
