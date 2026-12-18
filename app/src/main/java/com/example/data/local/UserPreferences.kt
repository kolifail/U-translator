package com.example.data.local

import com.example.domain.model.BubbleIconStyle
import com.example.domain.model.MenuLayoutStyle
import com.example.domain.model.OverlayLayoutStyle
import com.example.domain.model.OverlayTextAlignment
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslationProviderType
import com.example.domain.model.UrduFontStyle

data class UserPreferences(
    // Floating Bubble Settings
    val bubbleSizeDp: Float = 56f,
    val bubbleOpacity: Float = 0.92f,
    val bubbleColorHex: Long = 0xFF0D9488L,
    val bubbleIconStyle: BubbleIconStyle = BubbleIconStyle.TRANSLATE_URDU,
    val bubbleEdgeSnap: Boolean = true,
    val bubblePosX: Int = 24,
    val bubblePosY: Int = 360,
    val menuLayoutStyle: MenuLayoutStyle = MenuLayoutStyle.GRID,

    // Translation Settings
    val sourceLanguage: SourceLanguage = SourceLanguage.AUTO,
    val autoDetectLanguage: Boolean = true,
    val providerType: TranslationProviderType = TranslationProviderType.AUTO_SMART,
    val autoTranslateIntervalSec: Int = 4,
    val preserveNamesAndTerms: Boolean = true,

    // Overlay Settings
    val urduFontStyle: UrduFontStyle = UrduFontStyle.NASTALIQ,
    val overlayTextSizeSp: Float = 15f,
    val overlayTextColorHex: Long = 0xFFF8FAACL.let { 0xFFF8FAFCL },
    val overlayBgColorHex: Long = 0xFF0F172AL,
    val overlayBgOpacity: Float = 0.88f,
    val overlayTextAlignment: OverlayTextAlignment = OverlayTextAlignment.RIGHT,
    val overlayLayoutStyle: OverlayLayoutStyle = OverlayLayoutStyle.CARD,
    val showOriginalText: Boolean = false,
    val showTranslatedText: Boolean = true,

    // Comic / Manga / WEBTOON Settings
    val mangaManhwaMode: Boolean = true,
    val speechBubbleDetection: Boolean = true,
    val dialogueGrouping: Boolean = true,
    val panelReadingOrder: PanelReadingOrder = PanelReadingOrder.WEBTOON_TOP_TO_BOTTOM,
    val comicOverlayStyle: OverlayLayoutStyle = OverlayLayoutStyle.SPEECH_BUBBLE,

    // Text-to-Speech Settings
    val ttsSpeechRate: Float = 0.95f
)
