package io.directdl.manager.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    /** VIDEO, AUDIO, SUBTITLE, DOCUMENT, ARCHIVE, OTHER */
    val category: String,
    val status: String = DownloadStatus.QUEUED,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val localPath: String? = null,
    val publicUri: String? = null,
    val errorMessage: String? = null,
    // Request headers from browser
    val cookies: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val isSubtitleHint: Boolean = false,
    // Organization metadata (Vodo / Series / Movies)
    val pageTitle: String? = null,
    /** SERIES, MOVIE, OTHER */
    val contentKind: String = "OTHER",
    val seriesTitle: String = "غير مصنف",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val year: Int? = null,
    /** Shared key linking a video and its subtitle(s) downloaded from the same page/action */
    val groupKey: String? = null,
    /** Local file path of an attached/matched subtitle for this video */
    val linkedSubtitlePath: String? = null,
    val linkedSubtitleId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
