package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.BookmarkedSentenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkedSentenceDao {
    @Query("SELECT * FROM bookmarked_sentences ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkedSentenceEntity>>

    @Query("SELECT segmentIndex FROM bookmarked_sentences WHERE videoId = :videoId")
    fun observeBookmarkedIndices(videoId: String): Flow<List<Int>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sentence: BookmarkedSentenceEntity)

    @Query("DELETE FROM bookmarked_sentences WHERE videoId = :videoId AND segmentIndex = :segmentIndex")
    suspend fun delete(videoId: String, segmentIndex: Int)

    @Query("DELETE FROM bookmarked_sentences WHERE id = :id")
    suspend fun deleteById(id: Long)
}
