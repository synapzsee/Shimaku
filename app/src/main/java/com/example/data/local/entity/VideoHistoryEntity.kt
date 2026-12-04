package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "video_history",
    indices = [Index(value = ["videoId"], unique = true)]
)
data class VideoHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val title: String,
    val sourceUriOrUrl: String,
    val sourceType: String, // "YOUTUBE" or "LOCAL"
    val subtitleUri: String? = null,
    val detectedLang: String = "und",
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)
