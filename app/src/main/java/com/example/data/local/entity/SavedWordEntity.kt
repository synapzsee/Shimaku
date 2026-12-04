package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "saved_words",
    indices = [Index(value = ["word", "language"], unique = true)]
)
data class SavedWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    val lemma: String,
    val reading: String,
    val romanization: String,
    val partOfSpeech: String,
    val definition: String,
    val sourceSentence: String,
    val sourceTranslation: String,
    val videoId: String,
    val language: String,
    val createdAt: Long = System.currentTimeMillis()
)
