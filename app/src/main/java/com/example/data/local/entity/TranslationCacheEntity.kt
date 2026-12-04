package com.example.data.local.entity

import androidx.room.Entity

@Entity(
    tableName = "translation_cache",
    primaryKeys = ["videoId", "segmentIndex", "sourceLang", "targetLang"]
)
data class TranslationCacheEntity(
    val videoId: String,
    val segmentIndex: Int,
    val sourceLang: String,
    val targetLang: String,
    val sourceText: String,
    val translatedText: String,
    val tierUsed: String, // "TRACK", "MLKIT", "ONLINE_GTX"
    val cachedAt: Long = System.currentTimeMillis()
)
