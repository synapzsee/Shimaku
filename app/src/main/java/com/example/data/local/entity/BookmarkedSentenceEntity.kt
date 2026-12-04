package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookmarked_sentences",
    indices = [Index(value = ["videoId", "segmentIndex"], unique = true)]
)
data class BookmarkedSentenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val videoTitle: String,
    val segmentIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String,
    val language: String,
    val createdAt: Long = System.currentTimeMillis()
)
