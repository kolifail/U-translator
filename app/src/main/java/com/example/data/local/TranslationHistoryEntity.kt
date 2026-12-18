package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceText: String,
    val translatedUrdu: String,
    val sourceLanguage: String,
    val mode: String,
    val providerUsed: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isComic: Boolean = false,
    val isFavorite: Boolean = false,
    val blockCount: Int = 1
)
