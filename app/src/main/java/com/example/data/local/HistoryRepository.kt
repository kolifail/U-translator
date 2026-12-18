package com.example.data.local

import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val dao: TranslationHistoryDao) {
    val allHistory: Flow<List<TranslationHistoryEntity>> = dao.getAll()

    fun recentHistory(limit: Int = 5): Flow<List<TranslationHistoryEntity>> = dao.getRecent(limit)

    fun searchHistory(query: String): Flow<List<TranslationHistoryEntity>> =
        if (query.isBlank()) dao.getAll() else dao.search(query.trim())

    suspend fun saveTranslation(
        sourceText: String,
        translatedUrdu: String,
        sourceLanguage: String,
        mode: String,
        providerUsed: String,
        isComic: Boolean,
        blockCount: Int
    ): Long {
        if (sourceText.isBlank() || translatedUrdu.isBlank()) return -1L
        return dao.insert(
            TranslationHistoryEntity(
                sourceText = sourceText.trim(),
                translatedUrdu = translatedUrdu.trim(),
                sourceLanguage = sourceLanguage,
                mode = mode,
                providerUsed = providerUsed,
                isComic = isComic,
                blockCount = blockCount
            )
        )
    }

    suspend fun toggleFavorite(id: Long) = dao.toggleFavorite(id)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
