package com.example.translation

import com.example.domain.model.OcrTextBlock
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslatedBlock

interface TranslationProvider {
    val providerId: String
    val displayName: String

    suspend fun translateBlocks(
        blocks: List<OcrTextBlock>,
        sourceLanguage: SourceLanguage,
        isComicMode: Boolean,
        preserveNamesAndTerms: Boolean
    ): List<TranslatedBlock>

    suspend fun translateSingleText(
        text: String,
        sourceLanguage: SourceLanguage,
        isComicDialogue: Boolean,
        preserveNamesAndTerms: Boolean
    ): String
}

sealed class TranslationFailure(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NetworkUnavailable(message: String) : TranslationFailure(message)
    class OfflineModelMissing(val sourceLanguage: SourceLanguage, message: String) : TranslationFailure(message)
    class UnsupportedLanguage(val sourceLanguage: SourceLanguage, message: String) : TranslationFailure(message)
    class QuotaExceeded(message: String) : TranslationFailure(message)
    class AppCheckError(message: String) : TranslationFailure(message)
    class Timeout(message: String) : TranslationFailure(message)
    class ProviderError(message: String, cause: Throwable? = null) : TranslationFailure(message, cause)
}
