package io.directdl.manager.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun observeById(id: Long): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' AND category = 'SUBTITLE' ORDER BY createdAt DESC")
    suspend fun getCompletedSubtitles(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' AND category = 'VIDEO' ORDER BY createdAt DESC")
    suspend fun getCompletedVideos(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE groupKey = :groupKey AND category = 'VIDEO' AND status = 'COMPLETED'")
    suspend fun getCompletedVideosByGroup(groupKey: String): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE groupKey = :groupKey AND category = 'SUBTITLE' AND status = 'COMPLETED'")
    suspend fun getCompletedSubtitlesByGroup(groupKey: String): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Update
    suspend fun update(entity: DownloadEntity)

    @Delete
    suspend fun delete(entity: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, errorMessage = :error, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, error: String? = null, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET downloadedBytes = :downloaded, totalBytes = :total, speedBytesPerSec = :speed, updatedAt = :now WHERE id = :id")
    suspend fun updateProgress(id: Long, downloaded: Long, total: Long, speed: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET linkedSubtitlePath = :subPath, linkedSubtitleId = :subId, updatedAt = :now WHERE id = :videoId")
    suspend fun linkSubtitle(videoId: Long, subPath: String?, subId: Long?, now: Long = System.currentTimeMillis())

    @Query("""
        UPDATE downloads 
        SET contentKind = :kind, seriesTitle = :title, seasonNumber = :season, episodeNumber = :episode, updatedAt = :now 
        WHERE id = :id
    """)
    suspend fun updateMetadata(
        id: Long,
        kind: String,
        title: String,
        season: Int?,
        episode: Int?,
        now: Long = System.currentTimeMillis()
    )
}
