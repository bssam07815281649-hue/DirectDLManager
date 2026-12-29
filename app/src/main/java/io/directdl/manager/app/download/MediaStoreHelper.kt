package io.directdl.manager.app.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.directdl.manager.app.util.FormatUtils
import java.io.File
import java.io.FileInputStream

object MediaStoreHelper {

    /**
     * Copies a completed file from app-private storage into the public
     * Downloads/DirectDL/<subFolder>/ directory using the exact MIME type
     * and extension (never overwriting subtitle extensions with `.mp4`).
     */
    fun saveToDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        relativeSubFolder: String = ""
    ): Uri? {
        if (!sourceFile.exists()) return null

        val safeName = FormatUtils.sanitizeFileName(displayName)
        val ext = FormatUtils.extractExtension(safeName)
        val finalMime = if (ext.isNotEmpty() && FormatUtils.EXT_TO_MIME.containsKey(ext)) {
            FormatUtils.EXT_TO_MIME[ext]!!
        } else {
            mimeType.ifBlank { "application/octet-stream" }
        }

        val cleanSub = relativeSubFolder
            .split('/')
            .map { FormatUtils.sanitizeFileName(it) }
            .filter { it.isNotBlank() }
            .joinToString("/")

        val relativeDir = buildString {
            append(Environment.DIRECTORY_DOWNLOADS)
            append("/DirectDL")
            if (cleanSub.isNotEmpty()) {
                append("/")
                append(cleanSub)
            }
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, finalMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativeDir)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: run {
                    resolver.delete(uri, null, null)
                    return null
                }

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(baseDir, if (cleanSub.isNotEmpty()) "DirectDL/$cleanSub" else "DirectDL")
                targetDir.mkdirs()
                val targetFile = uniqueFile(targetDir, safeName)
                sourceFile.copyTo(targetFile, overwrite = false)
                Uri.fromFile(targetFile)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getAppDownloadsDir(context: Context, relativeSubFolder: String = ""): File {
        val root = context.getExternalFilesDir("downloads") ?: File(context.filesDir, "downloads")
        val target = if (relativeSubFolder.isNotBlank()) {
            val clean = relativeSubFolder.split('/')
                .map { FormatUtils.sanitizeFileName(it) }
                .filter { it.isNotBlank() }
                .joinToString("/")
            File(root, clean)
        } else {
            root
        }
        if (!target.exists()) target.mkdirs()
        return target
    }

    fun uniqueFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (true) {
            val next = File(dir, "${base}_($index)$ext")
            if (!next.exists()) return next
            index++
        }
    }
}
