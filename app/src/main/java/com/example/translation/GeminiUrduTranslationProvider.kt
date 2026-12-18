package com.example.translation

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.RectBounds
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TextBlockCategory
import com.example.domain.model.TranslatedBlock
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

class GeminiUrduTranslationProvider : TranslationProvider {

    override val providerId: String = "gemini_ai"
    override val displayName: String = "Gemini AI (Standard Urdu)"

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val batchTranslationSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "Zero-based index matching input block"),
                        "urdu" to Schema.string(description = "Natural Standard Urdu script (اردو) translation"),
                        "note" to Schema.string(description = "Optional brief tone or SFX note", nullable = true)
                    ),
                    optionalProperties = listOf("note")
                ),
                description = "Translated items preserving input indices"
            )
        )
    )

    private val visionComicSchema = Schema.obj(
        properties = mapOf(
            "regions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "originalText" to Schema.string(description = "Recognized text in source script"),
                        "urdu" to Schema.string(description = "Standard Urdu script (اردو) translation"),
                        "kind" to Schema.enumeration(
                            values = listOf("SPEECH_BUBBLE", "DIALOGUE", "CAPTION", "HEADING", "PARAGRAPH", "IMAGE_TEXT"),
                            description = "Region classification"
                        ),
                        "xPct" to Schema.double(description = "Normalized left X (0.0 to 1.0)"),
                        "yPct" to Schema.double(description = "Normalized top Y (0.0 to 1.0)"),
                        "wPct" to Schema.double(description = "Normalized width (0.0 to 1.0)"),
                        "hPct" to Schema.double(description = "Normalized height (0.0 to 1.0)")
                    )
                )
            )
        )
    )

    private fun systemPrompt(isComicMode: Boolean, preserveNames: Boolean) = content {
        text(
            buildString {
                appendLine("You are U-Translate, an expert literary and comic translator translating text into Standard Urdu script (اردو).")
                appendLine("CRITICAL RULES:")
                appendLine("1. Output MUST be in Standard Urdu script (Arabic/Nastaliq Urdu script, e.g., 'آپ کیسے ہیں؟'). NEVER output Roman Urdu.")
                appendLine("2. Preserve natural Urdu grammar, idioms, gender/politeness context, and right-to-left punctuation (۔ ؟ ، !).")
                if (preserveNames) {
                    appendLine("3. Keep character names, proper nouns, numbers, and technical terms accurate (transliterated cleanly into Urdu script or kept recognizable when appropriate).")
                }
                if (isComicMode) {
                    appendLine("4. This content is from a comic/manga/manhwa/WEBTOON. Keep speech bubble dialogue punchy, conversational, and expressive. Translate sound effects concisely in Urdu if present.")
                } else {
                    appendLine("4. Preserve paragraph structure, tone, and clarity for web novels, UI screens, or articles.")
                }
            }
        )
    }

    private fun createBatchModel(
        modelName: String,
        level: ThinkingLevel,
        isComicMode: Boolean,
        preserveNames: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt(isComicMode, preserveNames),
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = batchTranslationSchema
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        isComicMode: Boolean,
        preserveNames: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt(isComicMode, preserveNames),
        generationConfig = generationConfig {
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            systemInstruction = systemPrompt(isComicMode = true, preserveNames = true),
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionComicSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            systemInstruction = systemPrompt(isComicMode = true, preserveNames = true),
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionComicSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    override suspend fun translateBlocks(
        blocks: List<OcrTextBlock>,
        sourceLanguage: SourceLanguage,
        isComicMode: Boolean,
        preserveNamesAndTerms: Boolean
    ): List<TranslatedBlock> {
        if (blocks.isEmpty()) return emptyList()

        val primary by lazy {
            createBatchModel(PRIMARY_MODEL, ThinkingLevel.LOW, isComicMode, preserveNamesAndTerms)
        }
        val fallback by lazy {
            createBatchModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, isComicMode, preserveNamesAndTerms)
        }

        val promptText = buildString {
            appendLine("Source language hint: ${sourceLanguage.displayName}.")
            appendLine("Translate each indexed text block below into natural Standard Urdu (اردو).")
            blocks.forEachIndexed { idx, block ->
                appendLine("[$idx] (${block.category.label}, lang=${block.detectedLanguage}): ${block.text}")
            }
        }

        val rawJson = executeWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (rawJson.isBlank()) {
            throw TranslationFailure.ProviderError("Gemini returned an empty translation response.")
        }

        val parsed = jsonParser.decodeFromString<BatchResponse>(rawJson)
        val byIndex = parsed.items.associateBy { it.index }
        return blocks.mapIndexed { idx, block ->
            val item = byIndex[idx]
            TranslatedBlock(
                id = block.id,
                sourceBlock = block,
                translatedUrdu = item?.urdu?.trim()?.takeIf { it.isNotEmpty() } ?: block.text,
                contextNote = item?.note,
                isSpeechBubble = block.category == TextBlockCategory.SPEECH_BUBBLE
            )
        }
    }

    override suspend fun translateSingleText(
        text: String,
        sourceLanguage: SourceLanguage,
        isComicDialogue: Boolean,
        preserveNamesAndTerms: Boolean
    ): String {
        if (text.isBlank()) return ""
        val primary by lazy {
            createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, isComicDialogue, preserveNamesAndTerms)
        }
        val fallback by lazy {
            createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, isComicDialogue, preserveNamesAndTerms)
        }

        val promptText = buildString {
            appendLine("Source language: ${sourceLanguage.displayName}.")
            appendLine("Translate the following text into natural Standard Urdu script (اردو) ONLY. Do not include English commentary or Roman Urdu.")
            appendLine()
            append(text)
        }

        val result = executeWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }

        if (result.isBlank()) {
            throw TranslationFailure.ProviderError("Gemini returned an empty translation.")
        }
        return result
    }

    /**
     * Multimodal OCR + Urdu translation fallback for stylized comic SFX, curved speech text,
     * or images where on-device ML Kit detected zero blocks.
     */
    suspend fun translateBitmapVision(
        bitmap: Bitmap,
        sourceLanguage: SourceLanguage,
        isComicMode: Boolean
    ): List<TranslatedBlock> {
        val scaled = scaleDownForVision(bitmap, maxDim = 1440)
        val promptContent = content {
            image(scaled)
            text(
                buildString {
                    appendLine("Extract all readable text (including speech bubbles, captions, narration boxes, and dialogue) from this image.")
                    appendLine("Source language hint: ${sourceLanguage.displayName}.")
                    appendLine("Mode: ${if (isComicMode) "Manga / Manhwa / WEBTOON" else "Screen / Document"}.")
                    appendLine("Translate every detected region into Standard Urdu script (اردو) and return normalized bounding coordinates (0.0 to 1.0).")
                }
            )
        }

        val rawJson = executeWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (rawJson.isBlank()) return emptyList()
        val parsed = jsonParser.decodeFromString<VisionResponse>(rawJson)
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)

        return parsed.regions.mapIndexed { idx, region ->
            val left = (region.xPct.toFloat().coerceIn(0f, 0.95f)) * w
            val top = (region.yPct.toFloat().coerceIn(0f, 0.95f)) * h
            val right = ((region.xPct + region.wPct).toFloat().coerceIn(0.05f, 1f)) * w
            val bottom = ((region.yPct + region.hPct).toFloat().coerceIn(0.05f, 1f)) * h
            val category = runCatching { TextBlockCategory.valueOf(region.kind) }
                .getOrDefault(TextBlockCategory.SPEECH_BUBBLE)
            val ocrBlock = OcrTextBlock(
                id = UUID.randomUUID().toString(),
                text = region.originalText.trim(),
                bounds = RectBounds(left, top, right.coerceAtLeast(left + 20f), bottom.coerceAtLeast(top + 20f)),
                detectedLanguage = sourceLanguage.bcp47,
                category = category,
                readingOrderIndex = idx
            )
            TranslatedBlock(
                id = ocrBlock.id,
                sourceBlock = ocrBlock,
                translatedUrdu = region.urdu.trim(),
                isSpeechBubble = category == TextBlockCategory.SPEECH_BUBBLE
            )
        }
    }

    private fun scaleDownForVision(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private suspend fun <T> executeWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw mapToTypedFailure(e)
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }

        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: TimeoutCancellationException) {
            throw TranslationFailure.Timeout("Translation request timed out. Please check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapToTypedFailure(e)
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun mapToTypedFailure(e: Exception): TranslationFailure {
        val msg = e.localizedMessage ?: "Translation service failed."
        val lower = msg.lowercase()
        return when {
            e is QuotaExceededException || "quota" in lower || "429" in lower ->
                TranslationFailure.QuotaExceeded("Gemini API rate or quota limit reached. Try again shortly or use offline ML Kit.")
            "app check" in lower || "403" in lower ->
                TranslationFailure.AppCheckError("Firebase App Check attestation error (403): $msg")
            else -> TranslationFailure.ProviderError(msg, e)
        }
    }

    @Serializable
    private data class BatchResponse(val items: List<BatchItem> = emptyList())

    @Serializable
    private data class BatchItem(
        val index: Int,
        val urdu: String,
        val note: String? = null
    )

    @Serializable
    private data class VisionResponse(val regions: List<VisionRegion> = emptyList())

    @Serializable
    private data class VisionRegion(
        val originalText: String,
        val urdu: String,
        val kind: String = "SPEECH_BUBBLE",
        val xPct: Double = 0.1,
        val yPct: Double = 0.1,
        val wPct: Double = 0.3,
        val hPct: Double = 0.1
    )

    companion object {
        private const val TAG = "GeminiUrduProvider"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
