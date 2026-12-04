package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dictionary_entries",
    indices = [
        Index(value = ["language", "lemma"]),
        Index(value = ["language", "reading"])
    ]
)
data class DictionaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val language: String,
    val lemma: String,
    val reading: String,
    val romanization: String,
    val partOfSpeech: String,
    val glosses: String
)

@Fts4(contentEntity = DictionaryEntryEntity::class)
@Entity(tableName = "dictionary_fts")
data class DictionaryFtsEntity(
    val language: String,
    val lemma: String,
    val reading: String,
    val glosses: String
)
