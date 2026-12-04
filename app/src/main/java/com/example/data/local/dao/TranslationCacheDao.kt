package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.TranslationCacheEntity

@Dao
interface TranslationCacheDao {
    @Query(
        "SELECT * FROM translation_cache " +
            "WHERE videoId = :videoId AND sourceLang = :sourceLang AND targetLang = :targetLang " +
            "ORDER BY segmentIndex ASC"
    )
    suspend fun getCachedTranslations(
        videoId: String,
        sourceLang: String,
        targetLang: String
    ): List<TranslationCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<TranslationCacheEntity>)

    @Query("DELETE FROM translation_cache WHERE videoId = :videoId")
    suspend fun clearForVideo(videoId: String)
}
