package com.example.domain.model

import kotlinx.serialization.Serializable

enum class SourceLanguage(
    val displayName: String,
    val bcp47: String,
    val mlKitTranslateCode: String?,
    val scriptHint: String
) {
    AUTO("Auto Detect", "und", null, "Latin / Korean / Japanese / Chinese"),
    ENGLISH("English", "en", "en", "Latin"),
    KOREAN("Korean (한국어)", "ko", "ko", "Hangul"),
    JAPANESE("Japanese (日本語)", "ja", "ja", "Hiragana / Katakana / Kanji"),
    CHINESE("Chinese (中文)", "zh", "zh", "Hanzi"),
    SPANISH("Spanish", "es", "es", "Latin"),
    FRENCH("French", "fr", "fr", "Latin"),
    ARABIC("Arabic (العربية)", "ar", "ar", "Arabic"),
    GERMAN("German", "de", "de", "Latin");

    companion object {
        fun fromBcp47(tag: String?): SourceLanguage {
            if (tag.isNullOrBlank()) return AUTO
            val normalized = tag.lowercase().substringBefore("-")
            return entries.firstOrNull { it.bcp47 == normalized } ?: AUTO
        }
    }
}

enum class TranslationMode(val label: String, val shortLabel: String) {
    FULL_SCREEN("Full Screen Translate", "Full Screen"),
    QUICK("Quick Translate", "Quick"),
    SELECT_AREA("Select Area", "Area"),
    AUTO("Auto Translate", "Auto"),
    IMAGE("Image Translate", "Image"),
    MANGA_MANHWA("Manga / Manhwa / WEBTOON", "Comic Mode"),
    MANUAL_TEXT("Manual Text", "Manual")
}

enum class TranslationProviderType(val label: String, val description: String) {
    AUTO_SMART(
        "Smart Hybrid (Recommended)",
        "Uses Gemini AI when online for natural Urdu & comics, falls back to offline ML Kit when downloaded."
    ),
    GEMINI_AI(
        "Gemini Cloud AI (Urdu Literary & Comic)",
        "Highest quality Standard Urdu script, context-aware web novels, and comic speech bubbles (requires internet)."
    ),
    ML_KIT_ON_DEVICE(
        "On-Device ML Kit (Offline)",
        "Runs locally after downloading the Urdu model (~30MB). Works offline without network requests."
    )
}

enum class TextBlockCategory(val label: String) {
    PARAGRAPH("Paragraph"),
    DIALOGUE("Dialogue"),
    SPEECH_BUBBLE("Speech Bubble"),
    HEADING("Heading"),
    CAPTION("Caption"),
    IMAGE_TEXT("Image Text")
}

enum class PanelReadingOrder(val label: String, val description: String) {
    WEBTOON_TOP_TO_BOTTOM("WEBTOON (Top to Bottom)", "Vertical scroll strips & Korean webtoons"),
    MANGA_RIGHT_TO_LEFT("Manga (Right to Left)", "Traditional Japanese pages"),
    MANHWA_LEFT_TO_RIGHT("Manhwa / Comic (Left to Right)", "Western & left-to-right panels")
}

enum class UrduFontStyle(val label: String) {
    NASTALIQ("Noto Nastaliq Urdu"),
    NASKH("Noto Naskh Arabic")
}

enum class OverlayLayoutStyle(val label: String) {
    CARD("Floating Urdu Card"),
    SPEECH_BUBBLE("Comic Speech Bubble"),
    MINIMAL_BANNER("Minimal Translucent Strip")
}

enum class OverlayTextAlignment(val label: String) {
    RIGHT("Right (Standard RTL)"),
    CENTER("Center (Comic Bubbles)"),
    JUSTIFY("Justify (Paragraphs)")
}

enum class BubbleIconStyle(val label: String) {
    TRANSLATE_URDU("اُردو Badge"),
    SPEECH_SPARK("Bubble Spark"),
    COMIC_PANEL("Comic Grid"),
    MINIMAL_ORB("Minimal Orb")
}

enum class MenuLayoutStyle(val label: String) {
    GRID("Compact 4x5 Grid"),
    COMPACT_LIST("Action List")
}

@Serializable
data class RectBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val area: Float get() = width * height

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    fun intersects(other: RectBounds): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top
}

data class OcrTextBlock(
    val id: String,
    val text: String,
    val bounds: RectBounds,
    val lines: List<String> = listOf(text),
    val angle: Float = 0f,
    val confidence: Float = 0.9f,
    val detectedLanguage: String = "en",
    val category: TextBlockCategory = TextBlockCategory.PARAGRAPH,
    val readingOrderIndex: Int = 0,
    val isVertical: Boolean = false
)

data class TranslatedBlock(
    val id: String,
    val sourceBlock: OcrTextBlock,
    val translatedUrdu: String,
    val contextNote: String? = null,
    val isSpeechBubble: Boolean = sourceBlock.category == TextBlockCategory.SPEECH_BUBBLE,
    val panelGroupId: Int? = null
)

data class ComicPanel(
    val panelIndex: Int,
    val bounds: RectBounds,
    val blocks: List<OcrTextBlock>
)

data class TranslationSessionResult(
    val id: String,
    val timestamp: Long,
    val mode: TranslationMode,
    val sourceLanguage: SourceLanguage,
    val providerUsed: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val blocks: List<TranslatedBlock>,
    val isProtectedScreenDetected: Boolean = false,
    val isOfflineResult: Boolean = false,
    val errorMessage: String? = null
)

enum class FloatingMenuAction(val label: String, val shortLabel: String) {
    FULL_SCREEN_TRANSLATE("Full Screen Translate", "Full Screen"),
    QUICK_TRANSLATE("Quick Translate", "Quick"),
    SELECT_AREA("Select Area", "Select Area"),
    AUTO_TRANSLATE("Auto Translate", "Auto"),
    IMAGE_TRANSLATE("Image Translate", "Image"),
    MANGA_MANHWA_MODE("Manga / Manhwa Mode", "Comic Mode"),
    SHOW_ORIGINAL_TEXT("Show Original Text", "Show Orig"),
    HIDE_ORIGINAL_TEXT("Hide Original Text", "Hide Orig"),
    SHOW_TRANSLATION("Show Translation", "Show Urdu"),
    HIDE_TRANSLATION("Hide Translation", "Hide Urdu"),
    COPY_TRANSLATION("Copy Translation", "Copy"),
    TEXT_TO_SPEECH("Text-to-Speech", "Speak"),
    REPEAT_SPEECH("Repeat Speech", "Repeat"),
    PREVIOUS_DETECTED_TEXT("Previous Detected Text", "Prev"),
    NEXT_DETECTED_TEXT("Next Detected Text", "Next"),
    TRANSLATION_HISTORY("Translation History", "History"),
    PAUSE_SCANNING("Pause Scanning", "Pause"),
    RESUME_SCANNING("Resume Scanning", "Resume"),
    TRANSLATION_SETTINGS("Translation Settings", "Settings"),
    CLOSE_FLOATING_MODE("Close Floating Mode", "Close")
}

data class PermissionStatusSummary(
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val hasMediaProjectionConsent: Boolean = false,
    val isUrduTtsAvailable: Boolean = false,
    val urduTtsStatusMessage: String = "Checking TTS voice..."
)

data class OfflineModelStatus(
    val sourceLanguage: SourceLanguage,
    val isSourceDownloaded: Boolean = false,
    val isUrduDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val errorMessage: String? = null
) {
    val isPairReady: Boolean get() = isSourceDownloaded && isUrduDownloaded
}
