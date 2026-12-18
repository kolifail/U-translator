package com.example.translation

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import android.util.LruCache
import com.example.comic_detection.ComicPanelDetector
import com.example.data.local.HistoryRepository
import com.example.data.local.UserPreferences
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslatedBlock
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationProviderType
import com.example.domain.model.TranslationSessionResult
import com.example.ocr.UniversalOcrEngine
import java.util.UUID

class UrduTranslationCoordinator(
    private val context: Context,
    private val ocrEngine: UniversalOcrEngine,
    private val comicDetector: ComicPanelDetector,
    val geminiProvider: GeminiUrduTranslationProvider,
    val mlKitProvider: MlKitOnDeviceTranslationProvider,
    private val historyRepository: HistoryRepository
) {
    private val translationCache = LruCache<String, String>(400)

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    suspend fun translateBitmap(
        bitmap: Bitmap,
        mode: TranslationMode,
        prefs: UserPreferences,
        saveToHistory: Boolean = true
    ): TranslationSessionResult {
        val isComic = mode == TranslationMode.MANGA_MANHWA || prefs.mangaManhwaMode
        val rawBlocks = ocrEngine.recognizeText(
            bitmap = bitmap,
            sourceLanguage = prefs.sourceLanguage,
            comicModeEnabled = isComic
        )

        val orderedBlocks = if (isComic && rawBlocks.isNotEmpty()) {
            comicDetector.processComicBlocks(
                bitmap = bitmap,
                rawBlocks = rawBlocks,
                readingOrder = prefs.panelReadingOrder,
                detectBubbles = prefs.speechBubbleDetection,
                groupDialogue = prefs.dialogueGrouping
            )
        } else {
            rawBlocks
        }

        // Multimodal Gemini Vision fallback if local OCR found no text (e.g. stylized manga SFX or ornate fonts)
        if (orderedBlocks.isEmpty()) {
            if (canUseGemini(prefs.providerType)) {
                return try {
                    val visionBlocks = geminiProvider.translateBitmapVision(
                        bitmap = bitmap,
                        sourceLanguage = prefs.sourceLanguage,
                        isComicMode = isComic
                    )
                    if (visionBlocks.isEmpty()) {
                        errorSession(
                            mode, prefs.sourceLanguage, bitmap,
                            "No readable text was detected in this screen or image."
                        )
                    } else {
                        if (saveToHistory) persistSession(visionBlocks, prefs.sourceLanguage, mode, "Gemini Vision + Urdu", isComic)
                        TranslationSessionResult(
                            id = UUID.randomUUID().toString(),
                            timestamp = System.currentTimeMillis(),
                            mode = mode,
                            sourceLanguage = prefs.sourceLanguage,
                            providerUsed = "Gemini Vision + Urdu",
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height,
                            blocks = visionBlocks
                        )
                    }
                } catch (e: Exception) {
                    errorSession(mode, prefs.sourceLanguage, bitmap, e.localizedMessage ?: "OCR & translation failed.")
                }
            }
            return errorSession(
                mode,
                prefs.sourceLanguage,
                bitmap,
                if (isNetworkConnected()) "No readable text was detected."
                else "No text recognized locally and device is offline for Vision OCR."
            )
        }

        return translateRecognizedBlocks(
            blocks = orderedBlocks,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            mode = mode,
            prefs = prefs,
            isComic = isComic,
            saveToHistory = saveToHistory
        )
    }

    suspend fun translateRecognizedBlocks(
        blocks: List<OcrTextBlock>,
        imageWidth: Int,
        imageHeight: Int,
        mode: TranslationMode,
        prefs: UserPreferences,
        isComic: Boolean,
        saveToHistory: Boolean = true
    ): TranslationSessionResult {
        val uncached = mutableListOf<OcrTextBlock>()
        val cachedMap = mutableMapOf<String, String>()

        for (block in blocks) {
            val key = cacheKey(block.text, prefs.sourceLanguage, isComic)
            val cached = translationCache.get(key)
            if (cached != null) {
                cachedMap[block.id] = cached
            } else {
                uncached.add(block)
            }
        }

        if (uncached.isEmpty()) {
            val resolved = blocks.map { block ->
                TranslatedBlock(
                    id = block.id,
                    sourceBlock = block,
                    translatedUrdu = cachedMap[block.id] ?: block.text,
                    isSpeechBubble = block.category == com.example.domain.model.TextBlockCategory.SPEECH_BUBBLE
                )
            }
            return TranslationSessionResult(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                mode = mode,
                sourceLanguage = prefs.sourceLanguage,
                providerUsed = "Cached Translation",
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                blocks = resolved
            )
        }

        val (translatedUncached, providerUsed, isOffline) = try {
            routeBlocksTranslation(uncached, prefs, isComic)
        } catch (e: Exception) {
            Log.e(TAG, "Translation routing failed", e)
            return TranslationSessionResult(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                mode = mode,
                sourceLanguage = prefs.sourceLanguage,
                providerUsed = "Unavailable",
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                blocks = emptyList(),
                errorMessage = e.localizedMessage ?: "Translation failed."
            )
        }

        val uncachedById = translatedUncached.associateBy { it.id }
        translatedUncached.forEach { tb ->
            translationCache.put(cacheKey(tb.sourceBlock.text, prefs.sourceLanguage, isComic), tb.translatedUrdu)
        }

        val allTranslated = blocks.map { block ->
            uncachedById[block.id] ?: TranslatedBlock(
                id = block.id,
                sourceBlock = block,
                translatedUrdu = cachedMap[block.id] ?: block.text,
                isSpeechBubble = block.category == com.example.domain.model.TextBlockCategory.SPEECH_BUBBLE
            )
        }

        if (saveToHistory) {
            persistSession(allTranslated, prefs.sourceLanguage, mode, providerUsed, isComic)
        }

        return TranslationSessionResult(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            mode = mode,
            sourceLanguage = prefs.sourceLanguage,
            providerUsed = providerUsed,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            blocks = allTranslated,
            isOfflineResult = isOffline
        )
    }

    suspend fun translateManualText(
        text: String,
        sourceLanguage: SourceLanguage,
        prefs: UserPreferences,
        saveToHistory: Boolean = true
    ): Result<Pair<String, String>> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Please enter text to translate."))

        val key = cacheKey(trimmed, sourceLanguage, prefs.mangaManhwaMode)
        translationCache.get(key)?.let { cached ->
            return Result.success(cached to "Cached Translation")
        }

        return try {
            val (urdu, providerName) = when (prefs.providerType) {
                TranslationProviderType.GEMINI_AI -> {
                    if (!isNetworkConnected()) {
                        throw TranslationFailure.NetworkUnavailable("Internet connection required for Gemini Cloud AI.")
                    }
                    geminiProvider.translateSingleText(
                        trimmed, sourceLanguage, prefs.mangaManhwaMode, prefs.preserveNamesAndTerms
                    ) to geminiProvider.displayName
                }
                TranslationProviderType.ML_KIT_ON_DEVICE -> {
                    mlKitProvider.translateSingleText(
                        trimmed, sourceLanguage, prefs.mangaManhwaMode, prefs.preserveNamesAndTerms
                    ) to mlKitProvider.displayName
                }
                TranslationProviderType.AUTO_SMART -> {
                    if (isNetworkConnected()) {
                        try {
                            geminiProvider.translateSingleText(
                                trimmed, sourceLanguage, prefs.mangaManhwaMode, prefs.preserveNamesAndTerms
                            ) to geminiProvider.displayName
                        } catch (geminiErr: Exception) {
                            Log.w(TAG, "Gemini failed, checking ML Kit fallback: ${geminiErr.message}")
                            mlKitProvider.translateSingleText(
                                trimmed, sourceLanguage, prefs.mangaManhwaMode, prefs.preserveNamesAndTerms
                            ) to "${mlKitProvider.displayName} (Fallback)"
                        }
                    } else {
                        mlKitProvider.translateSingleText(
                            trimmed, sourceLanguage, prefs.mangaManhwaMode, prefs.preserveNamesAndTerms
                        ) to mlKitProvider.displayName
                    }
                }
            }

            translationCache.put(key, urdu)
            if (saveToHistory) {
                historyRepository.saveTranslation(
                    sourceText = trimmed,
                    translatedUrdu = urdu,
                    sourceLanguage = sourceLanguage.displayName,
                    mode = TranslationMode.MANUAL_TEXT.label,
                    providerUsed = providerName,
                    isComic = false,
                    blockCount = 1
                )
            }
            Result.success(urdu to providerName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun routeBlocksTranslation(
        blocks: List<OcrTextBlock>,
        prefs: UserPreferences,
        isComic: Boolean
    ): Triple<List<TranslatedBlock>, String, Boolean> {
        return when (prefs.providerType) {
            TranslationProviderType.GEMINI_AI -> {
                if (!isNetworkConnected()) {
                    throw TranslationFailure.NetworkUnavailable("Internet connection is required for Gemini Cloud translation.")
                }
                val res = geminiProvider.translateBlocks(blocks, prefs.sourceLanguage, isComic, prefs.preserveNamesAndTerms)
                Triple(res, geminiProvider.displayName, false)
            }
            TranslationProviderType.ML_KIT_ON_DEVICE -> {
                val res = mlKitProvider.translateBlocks(blocks, prefs.sourceLanguage, isComic, prefs.preserveNamesAndTerms)
                Triple(res, mlKitProvider.displayName, true)
            }
            TranslationProviderType.AUTO_SMART -> {
                if (isNetworkConnected()) {
                    try {
                        val res = geminiProvider.translateBlocks(blocks, prefs.sourceLanguage, isComic, prefs.preserveNamesAndTerms)
                        Triple(res, geminiProvider.displayName, false)
                    } catch (e: Exception) {
                        Log.w(TAG, "Gemini failed; attempting offline ML Kit fallback", e)
                        try {
                            val fallback = mlKitProvider.translateBlocks(blocks, prefs.sourceLanguage, isComic, prefs.preserveNamesAndTerms)
                            Triple(fallback, "${mlKitProvider.displayName} (Fallback)", true)
                        } catch (_: Exception) {
                            throw e
                        }
                    }
                } else {
                    val res = mlKitProvider.translateBlocks(blocks, prefs.sourceLanguage, isComic, prefs.preserveNamesAndTerms)
                    Triple(res, mlKitProvider.displayName, true)
                }
            }
        }
    }

    private suspend fun persistSession(
        blocks: List<TranslatedBlock>,
        sourceLanguage: SourceLanguage,
        mode: TranslationMode,
        providerUsed: String,
        isComic: Boolean
    ) {
        val combinedOriginal = blocks.joinToString("\n\n") { it.sourceBlock.text }
        val combinedUrdu = blocks.joinToString("\n\n") { it.translatedUrdu }
        historyRepository.saveTranslation(
            sourceText = combinedOriginal,
            translatedUrdu = combinedUrdu,
            sourceLanguage = sourceLanguage.displayName,
            mode = mode.label,
            providerUsed = providerUsed,
            isComic = isComic,
            blockCount = blocks.size
        )
    }

    private fun canUseGemini(type: TranslationProviderType): Boolean =
        type != TranslationProviderType.ML_KIT_ON_DEVICE && isNetworkConnected()

    private fun cacheKey(text: String, source: SourceLanguage, isComic: Boolean): String =
        "${source.bcp47}|$isComic|${text.trim().hashCode()}|${text.trim()}"

    private fun errorSession(
        mode: TranslationMode,
        sourceLanguage: SourceLanguage,
        bitmap: Bitmap,
        message: String
    ) = TranslationSessionResult(
        id = UUID.randomUUID().toString(),
        timestamp = System.currentTimeMillis(),
        mode = mode,
        sourceLanguage = sourceLanguage,
        providerUsed = "None",
        imageWidth = bitmap.width,
        imageHeight = bitmap.height,
        blocks = emptyList(),
        errorMessage = message
    )

    companion object {
        private const val TAG = "UrduCoordinator"
    }
}
