package io.directdl.manager.app.download

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.directdl.manager.app.data.AppDatabase
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.data.DownloadStatus
import io.directdl.manager.app.util.FormatUtils
import io.directdl.manager.app.util.MediaMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

data class EnqueueRequest(
    val url: String,
    val suggestedName: String? = null,
    val mimeHint: String? = null,
    val cookies: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val pageTitle: String? = null,
    val isSubtitleHint: Boolean = false,
    val groupKey: String? = null
)

object DownloadScheduler {

    private const val TAG = "DownloadScheduler"

    suspend fun enqueue(context: Context, req: EnqueueRequest): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val dao = AppDatabase.getInstance(appCtx).downloadDao()
        val resolved = FormatUtils.resolveFileNameAndMime(
            url = req.url,
            contentType = req.mimeHint,
            suggestedName = req.suggestedName,
            isSubtitleHint = req.isSubtitleHint
        )
        val parsed = MediaMetadataParser.parse(
            fileName = resolved.fileName,
            pageTitle = req.pageTitle,
            sourceUrl = req.url,
            category = resolved.category
        )

        val entity = DownloadEntity(
            url = req.url.trim(),
            fileName = resolved.fileName,
            extension = resolved.extension,
            mimeType = resolved.mimeType,
            category = resolved.category.name,
            status = DownloadStatus.QUEUED,
            cookies = req.cookies,
            userAgent = req.userAgent,
            referer = req.referer,
            isSubtitleHint = req.isSubtitleHint,
            pageTitle = req.pageTitle,
            contentKind = parsed.kind.name,
            seriesTitle = parsed.title,
            seasonNumber = parsed.seasonNumber,
            episodeNumber = parsed.episodeNumber,
            year = parsed.year,
            groupKey = req.groupKey ?: UUID.randomUUID().toString()
        )
        val id = dao.insert(entity)
        try {
            scheduleWorker(appCtx, id)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to schedule worker for id=$id", e)
            dao.updateStatus(id, DownloadStatus.FAILED, "تعذر جدولة التنزيل: ${e.localizedMessage ?: "خطأ"}")
        }
        id
    }

    suspend fun enqueueBatch(context: Context, requests: List<EnqueueRequest>): List<Long> =
        withContext(Dispatchers.IO) {
            val sharedGroupKey = UUID.randomUUID().toString()
            requests.map { req ->
                enqueue(context, req.copy(groupKey = req.groupKey ?: sharedGroupKey))
            }
        }

    fun scheduleWorker(context: Context, downloadId: Long) {
        val appCtx = context.applicationContext
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<FileDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(FileDownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(appCtx).enqueueUniqueWork(
            FileDownloadWorker.workNameFor(downloadId),
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    suspend fun pause(context: Context, downloadId: Long) = withContext(Dispatchers.IO) {
        try {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(FileDownloadWorker.workNameFor(downloadId))
            AppDatabase.getInstance(context.applicationContext)
                .downloadDao().updateStatus(downloadId, DownloadStatus.PAUSED)
        } catch (e: Throwable) {
            Log.e(TAG, "pause failed for id=$downloadId", e)
        }
    }

    suspend fun resume(context: Context, downloadId: Long) = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            AppDatabase.getInstance(appCtx)
                .downloadDao().updateStatus(downloadId, DownloadStatus.QUEUED)
            scheduleWorker(appCtx, downloadId)
        } catch (e: Throwable) {
            Log.e(TAG, "resume failed for id=$downloadId", e)
        }
    }
}
