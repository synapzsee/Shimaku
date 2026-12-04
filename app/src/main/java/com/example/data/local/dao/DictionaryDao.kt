package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.DictionaryEntryEntity

@Dao
interface DictionaryDao {
    @Query("SELECT COUNT(*) FROM dictionary_entries")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM dictionary_entries WHERE language = :language")
    suspend fun countByLanguage(language: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<DictionaryEntryEntity>)

    @Query(
        "SELECT * FROM dictionary_entries " +
            "WHERE language = :language AND (lemma = :term OR reading = :term) " +
            "LIMIT 10"
    )
    suspend fun findExact(language: String, term: String): List<DictionaryEntryEntity>

    @Query(
        "SELECT d.* FROM dictionary_entries d " +
            "JOIN dictionary_fts fts ON d.id = fts.rowid " +
            "WHERE dictionary_fts MATCH :ftsQuery AND d.language = :language " +
            "LIMIT 15"
    )
    suspend fun searchFts(language: String, ftsQuery: String): List<DictionaryEntryEntity>

    @Query("SELECT lemma, romanization, glosses FROM dictionary_entries WHERE language = 'zh'")
    suspend fun getAllChineseTerms(): List<ChineseTermTuple>
}

data class ChineseTermTuple(
    val lemma: String,
    val romanization: String,
    val glosses: String
)
