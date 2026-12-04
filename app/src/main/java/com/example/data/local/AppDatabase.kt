package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.BookmarkedSentenceDao
import com.example.data.local.dao.DictionaryDao
import com.example.data.local.dao.SavedWordDao
import com.example.data.local.dao.TranslationCacheDao
import com.example.data.local.dao.VideoHistoryDao
import com.example.data.local.entity.BookmarkedSentenceEntity
import com.example.data.local.entity.DictionaryEntryEntity
import com.example.data.local.entity.DictionaryFtsEntity
import com.example.data.local.entity.SavedWordEntity
import com.example.data.local.entity.TranslationCacheEntity
import com.example.data.local.entity.VideoHistoryEntity

@Database(
    entities = [
        VideoHistoryEntity::class,
        TranslationCacheEntity::class,
        SavedWordEntity::class,
        BookmarkedSentenceEntity::class,
        DictionaryEntryEntity::class,
        DictionaryFtsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun videoHistoryDao(): VideoHistoryDao
    abstract fun translationCacheDao(): TranslationCacheDao
    abstract fun savedWordDao(): SavedWordDao
    abstract fun bookmarkedSentenceDao(): BookmarkedSentenceDao
    abstract fun dictionaryDao(): DictionaryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "shimaku.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
