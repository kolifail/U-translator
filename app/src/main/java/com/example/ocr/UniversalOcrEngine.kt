package com.example.ocr

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.RectBounds
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TextBlockCategory
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

class UniversalOcrEngine {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val koreanRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }
    private val japaneseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val chineseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val languageIdentifier by lazy {
        LanguageIdentification.getClient()
    }

    suspend fun recognizeText(
        bitmap: Bitmap,
        sourceLanguage: SourceLanguage,
        comicModeEnabled: Boolean
    ): List<OcrTextBlock> = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val rawBlocks = when (sourceLanguage) {
            SourceLanguage.KOREAN -> runRecognizer(koreanRecognizer, inputImage, "ko")
            SourceLanguage.JAPANESE -> runRecognizer(japaneseRecognizer, inputImage, "ja")
            SourceLanguage.CHINESE -> runRecognizer(chineseRecognizer, inputImage, "zh")
            SourceLanguage.ENGLISH,
            SourceLanguage.SPANISH,
            SourceLanguage.FRENCH,
            SourceLanguage.GERMAN -> runRecognizer(latinRecognizer, inputImage, sourceLanguage.bcp47)
            SourceLanguage.ARABIC -> runRecognizer(latinRecognizer, inputImage, "ar")
            SourceLanguage.AUTO -> runAutoMultiScript(inputImage, comicModeEnabled)
        }

        if (rawBlocks.isEmpty()) return@withContext emptyList()

        val filtered = rawBlocks.filter { it.text.trim().length >= 2 || hasMeaningfulCjk(it.text) }
        val deduplicated = deduplicateOverlappingBlocks(filtered)
        val classified = deduplicated.mapIndexed { index, block ->
            val detected = if (sourceLanguage == SourceLanguage.AUTO) {
                detectLanguageSafe(block.text, block.detectedLanguage)
            } else {
                sourceLanguage.bcp47
            }
            val category = classifyBlock(block, bitmap.width, bitmap.height, comicModeEnabled)
            block.copy(
                detectedLanguage = detected,
                category = category,
                readingOrderIndex = index
            )
        }
        classified
    }

    private suspend fun runAutoMultiScript(
        image: InputImage,
        comicModeEnabled: Boolean
    ): List<OcrTextBlock> = coroutineScope {
        val latinDeferred = async { runRecognizer(latinRecognizer, image, "en") }
        val koreanDeferred = async { runRecognizer(koreanRecognizer, image, "ko") }
        val japaneseDeferred = async {
            if (comicModeEnabled) runRecognizer(japaneseRecognizer, image, "ja") else emptyList()
        }
        val chineseDeferred = async {
            if (comicModeEnabled) runRecognizer(chineseRecognizer, image, "zh") else emptyList()
        }

        val all = buildList {
            addAll(koreanDeferred.await().filter { containsHangul(it.text) })
            addAll(japaneseDeferred.await().filter { containsKanaOrKanji(it.text) })
            addAll(chineseDeferred.await().filter { containsCjk(it.text) })
            addAll(latinDeferred.await())
        }
        all
    }

    private suspend fun runRecognizer(
        recognizer: TextRecognizer,
        image: InputImage,
        langHint: String
    ): List<OcrTextBlock> {
        return try {
            val result = recognizer.process(image).await()
            mapMlKitText(result, langHint)
        } catch (e: Exception) {
            Log.w(TAG, "OCR recognizer ($langHint) failed: ${e.message}")
            emptyList()
        }
    }

    private fun mapMlKitText(result: Text, langHint: String): List<OcrTextBlock> {
        return result.textBlocks.mapNotNull { block ->
            val rect = block.boundingBox ?: return@mapNotNull null
            val cleanText = block.text.trim()
            if (cleanText.isBlank()) return@mapNotNull null
            val lines = block.lines.map { it.text.trim() }.filter { it.isNotEmpty() }
            val avgConfidence = block.lines
                .mapNotNull { it.confidence }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.toFloat() ?: 0.85f
            val firstAngle = block.lines.firstOrNull()?.angle ?: 0f
            val bounds = RectBounds(
                left = rect.left.toFloat(),
                top = rect.top.toFloat(),
                right = rect.right.toFloat(),
                bottom = rect.bottom.toFloat()
            )
            val isVertical = bounds.height > bounds.width * 1.45f &&
                (containsKanaOrKanji(cleanText) || containsCjk(cleanText) || lines.size >= 3)

            OcrTextBlock(
                id = UUID.randomUUID().toString(),
                text = cleanText,
                bounds = bounds,
                lines = lines.ifEmpty { listOf(cleanText) },
                angle = firstAngle,
                confidence = avgConfidence,
                detectedLanguage = inferScriptLang(cleanText, langHint),
                isVertical = isVertical
            )
        }
    }

    private suspend fun detectLanguageSafe(text: String, fallback: String): String {
        if (containsHangul(text)) return "ko"
        if (containsKana(text)) return "ja"
        if (containsCjk(text)) return "zh"
        return try {
            val lang = languageIdentifier.identifyLanguage(text).await()
            if (lang == "und") fallback else lang
        } catch (_: Exception) {
            fallback
        }
    }

    private fun classifyBlock(
        block: OcrTextBlock,
        imageWidth: Int,
        imageHeight: Int,
        comicMode: Boolean
    ): TextBlockCategory {
        val lineCount = block.lines.size
        val aspect = if (block.bounds.height > 0f) block.bounds.width / block.bounds.height else 1f
        val relHeight = if (imageHeight > 0) block.bounds.height / imageHeight else 0f
        val relWidth = if (imageWidth > 0) block.bounds.width / imageWidth else 0f

        return when {
            comicMode && (aspect in 0.45f..2.6f) && block.text.length <= 140 ->
                TextBlockCategory.SPEECH_BUBBLE
            comicMode && lineCount <= 2 && relWidth < 0.45f ->
                TextBlockCategory.DIALOGUE
            lineCount == 1 && relHeight in 0.025f..0.09f && block.text.length in 3..65 ->
                TextBlockCategory.HEADING
            lineCount == 1 && relHeight < 0.024f ->
                TextBlockCategory.CAPTION
            block.text.contains("\"") || block.text.contains("“") || block.text.startsWith("-") ->
                TextBlockCategory.DIALOGUE
            lineCount >= 2 || block.text.length > 90 ->
                TextBlockCategory.PARAGRAPH
            else -> TextBlockCategory.IMAGE_TEXT
        }
    }

    fun deduplicateOverlappingBlocks(blocks: List<OcrTextBlock>): List<OcrTextBlock> {
        val kept = mutableListOf<OcrTextBlock>()
        for (candidate in blocks) {
            val existingIndex = kept.indexOfFirst { existing ->
                computeIoU(existing.bounds, candidate.bounds) > 0.42f
            }
            if (existingIndex == -1) {
                kept.add(candidate)
            } else {
                val existing = kept[existingIndex]
                val candidateScore = scriptRichnessScore(candidate.text) + candidate.confidence
                val existingScore = scriptRichnessScore(existing.text) + existing.confidence
                if (candidateScore > existingScore) {
                    kept[existingIndex] = candidate
                }
            }
        }
        return kept
    }

    private fun scriptRichnessScore(text: String): Float {
        var score = 0f
        if (containsHangul(text) || containsKana(text) || containsCjk(text)) score += 1.5f
        if (text.any { it.isLetterOrDigit() }) score += 0.3f
        return score
    }

    private fun computeIoU(a: RectBounds, b: RectBounds): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interW = (interRight - interLeft).coerceAtLeast(0f)
        val interH = (interBottom - interTop).coerceAtLeast(0f)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f
        val unionArea = a.area + b.area - interArea
        return if (unionArea <= 0f) 0f else interArea / unionArea
    }

    private fun inferScriptLang(text: String, fallback: String): String = when {
        containsHangul(text) -> "ko"
        containsKana(text) -> "ja"
        containsCjk(text) -> "zh"
        else -> fallback
    }

    private fun hasMeaningfulCjk(text: String): Boolean =
        containsHangul(text) || containsKana(text) || containsCjk(text)

    private fun containsHangul(text: String): Boolean =
        text.any { it in '\uAC00'..'\uD7AF' || it in '\u1100'..'\u11FF' }

    private fun containsKana(text: String): Boolean =
        text.any { it in '\u3040'..'\u30FF' }

    private fun containsKanaOrKanji(text: String): Boolean =
        containsKana(text) || containsCjk(text)

    private fun containsCjk(text: String): Boolean =
        text.any { it in '\u4E00'..'\u9FFF' }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { koreanRecognizer.close() }
        runCatching { japaneseRecognizer.close() }
        runCatching { chineseRecognizer.close() }
        runCatching { languageIdentifier.close() }
    }

    companion object {
        private const val TAG = "UniversalOcrEngine"
    }
}
