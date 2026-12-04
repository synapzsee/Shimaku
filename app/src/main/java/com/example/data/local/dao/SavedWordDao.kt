package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.SavedWordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedWordDao {
    @Query("SELECT * FROM saved_words ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedWordEntity>>

    @Query(
        "SELECT * FROM saved_words " +
            "WHERE word LIKE '%' || :query || '%' " +
            "OR lemma LIKE '%' || :query || '%' " +
            "OR reading LIKE '%' || :query || '%' " +
            "OR romanization LIKE '%' || :query || '%' " +
            "OR definition LIKE '%' || :query || '%' " +
            "ORDER BY createdAt DESC"
    )
    fun search(query: String): Flow<List<SavedWordEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_words WHERE word = :word AND language = :language)")
    fun observeIsSaved(word: String, language: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(word: SavedWordEntity)

    @Query("DELETE FROM saved_words WHERE word = :word AND language = :language")
    suspend fun deleteByWord(word: String, language: String)

    @Query("DELETE FROM saved_words WHERE id = :id")
    suspend fun deleteById(id: Long)
}
