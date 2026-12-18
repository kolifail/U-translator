package com.example.translation

import android.util.Log
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.OfflineModelStatus
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslatedBlock
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MlKitOnDeviceTranslationProvider : TranslationProvider {

    override val providerId: String = "mlkit_offline"
    override val displayName: String = "ML Kit On-Device (Urdu)"

    private val modelManager: RemoteModelManager by lazy {
        RemoteModelManager.getInstance()
    }

    fun resolveMlKitSourceCode(sourceLanguage: SourceLanguage, detectedBcp47: String? = null): String? {
        val explicit = sourceLanguage.mlKitTranslateCode
        if (explicit != null) return explicit
        if (detectedBcp47.isNullOrBlank() || detectedBcp47 == "und") return TranslateLanguage.ENGLISH
        return TranslateLanguage.fromLanguageTag(detectedBcp47)
    }

    suspend fun getModelStatus(sourceLanguage: SourceLanguage): OfflineModelStatus =
        withContext(Dispatchers.IO) {
            val effectiveSource = if (sourceLanguage == SourceLanguage.AUTO) {
                SourceLanguage.ENGLISH
            } else {
                sourceLanguage
            }
            val sourceCode = effectiveSource.mlKitTranslateCode
                ?: return@withContext OfflineModelStatus(
                    sourceLanguage = effectiveSource,
                    errorMessage = "${effectiveSource.displayName} is not supported by offline ML Kit."
                )
            try {
                val downloaded = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
                val codes = downloaded.map { it.language }.toSet()
                OfflineModelStatus(
                    sourceLanguage = effectiveSource,
                    isSourceDownloaded = sourceCode in codes,
                    isUrduDownloaded = TranslateLanguage.URDU in codes
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to query ML Kit models", e)
                OfflineModelStatus(
                    sourceLanguage = effectiveSource,
                    errorMessage = e.localizedMessage ?: "Unable to check offline models."
                )
            }
        }

    suspend fun downloadLanguagePair(sourceLanguage: SourceLanguage): OfflineModelStatus =
        withContext(Dispatchers.IO) {
            val effectiveSource = if (sourceLanguage == SourceLanguage.AUTO) {
                SourceLanguage.ENGLISH
            } else {
                sourceLanguage
            }
            val sourceCode = effectiveSource.mlKitTranslateCode
                ?: return@withContext OfflineModelStatus(
                    sourceLanguage = effectiveSource,
                    errorMessage = "Unsupported offline source language."
                )

            try {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(sourceCode)
                    .setTargetLanguage(TranslateLanguage.URDU)
                    .build()
                val translator = Translation.getClient(options)
                val conditions = DownloadConditions.Builder().build()
                translator.downloadModelIfNeeded(conditions).await()
                translator.close()
                getModelStatus(effectiveSource)
            } catch (e: Exception) {
                Log.e(TAG, "Model download failed for $sourceCode -> ur", e)
                OfflineModelStatus(
                    sourceLanguage = effectiveSource,
                    errorMessage = e.localizedMessage ?: "Model download failed. Check your connection."
                )
            }
        }

    suspend fun deleteUrduAndSourceModels(sourceLanguage: SourceLanguage) = withContext(Dispatchers.IO) {
        val code = sourceLanguage.mlKitTranslateCode ?: return@withContext
        runCatching {
            modelManager.deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
        }
    }

    override suspend fun translateBlocks(
        blocks: List<OcrTextBlock>,
        sourceLanguage: SourceLanguage,
        isComicMode: Boolean,
        preserveNamesAndTerms: Boolean
    ): List<TranslatedBlock> = withContext(Dispatchers.IO) {
        if (blocks.isEmpty()) return@withContext emptyList()
        val firstDetected = blocks.firstOrNull()?.detectedLanguage
        val sourceCode = resolveMlKitSourceCode(sourceLanguage, firstDetected)
            ?: throw TranslationFailure.UnsupportedLanguage(
                sourceLanguage,
                "On-device ML Kit does not support translating from ${sourceLanguage.displayName} to Urdu."
            )

        val downloaded = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }
            .toSet()
        if (sourceCode !in downloaded || TranslateLanguage.URDU !in downloaded) {
            throw TranslationFailure.OfflineModelMissing(
                sourceLanguage = SourceLanguage.fromBcp47(sourceCode),
                message = "Offline Urdu translation model is not downloaded yet. Download it in Settings → Translation or connect to internet for Gemini AI."
            )
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(TranslateLanguage.URDU)
            .build()
        val translator = Translation.getClient(options)
        try {
            blocks.map { block ->
                val blockCode = resolveMlKitSourceCode(sourceLanguage, block.detectedLanguage) ?: sourceCode
                val translated = if (blockCode == sourceCode) {
                    translator.translate(block.text).await()
                } else if (blockCode in downloaded) {
                    val altTranslator = Translation.getClient(
                        TranslatorOptions.Builder()
                            .setSourceLanguage(blockCode)
                            .setTargetLanguage(TranslateLanguage.URDU)
                            .build()
                    )
                    try {
                        altTranslator.translate(block.text).await()
                    } finally {
                        altTranslator.close()
                    }
                } else {
                    translator.translate(block.text).await()
                }
                TranslatedBlock(
                    id = block.id,
                    sourceBlock = block,
                    translatedUrdu = translated.trim(),
                    isSpeechBubble = block.category == com.example.domain.model.TextBlockCategory.SPEECH_BUBBLE
                )
            }
        } finally {
            translator.close()
        }
    }

    override suspend fun translateSingleText(
        text: String,
        sourceLanguage: SourceLanguage,
        isComicDialogue: Boolean,
        preserveNamesAndTerms: Boolean
    ): String = withContext(Dispatchers.IO) {
        val sourceCode = resolveMlKitSourceCode(sourceLanguage, null)
            ?: throw TranslationFailure.UnsupportedLanguage(
                sourceLanguage,
                "Offline ML Kit does not support ${sourceLanguage.displayName}."
            )
        val downloaded = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }
            .toSet()
        if (sourceCode !in downloaded || TranslateLanguage.URDU !in downloaded) {
            throw TranslationFailure.OfflineModelMissing(
                sourceLanguage = sourceLanguage,
                message = "Offline ML Kit Urdu model is not downloaded. Open Settings to download it (~30MB) or switch to Gemini Cloud AI."
            )
        }
        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(TranslateLanguage.URDU)
                .build()
        )
        try {
            translator.translate(text).await().trim()
        } finally {
            translator.close()
        }
    }

    companion object {
        private const val TAG = "MlKitUrduProvider"
    }
}
