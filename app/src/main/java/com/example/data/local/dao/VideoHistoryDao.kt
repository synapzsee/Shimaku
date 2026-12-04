package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.VideoHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoHistoryDao {
    @Query("SELECT * FROM video_history ORDER BY updatedAt DESC LIMIT 30")
    fun observeRecentVideos(): Flow<List<VideoHistoryEntity>>

    @Query("SELECT * FROM video_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: String): VideoHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: VideoHistoryEntity)

    @Query("UPDATE video_history SET lastPositionMs = :positionMs, updatedAt = :updatedAt WHERE videoId = :videoId")
    suspend fun updatePlaybackPosition(videoId: String, positionMs: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM video_history WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)
}
