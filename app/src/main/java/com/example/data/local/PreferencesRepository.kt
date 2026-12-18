package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.BubbleIconStyle
import com.example.domain.model.MenuLayoutStyle
import com.example.domain.model.OverlayLayoutStyle
import com.example.domain.model.OverlayTextAlignment
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslationProviderType
import com.example.domain.model.UrduFontStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.uTranslateDataStore: DataStore<Preferences> by preferencesDataStore(name = "u_translate_prefs")

class PreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val BUBBLE_SIZE = floatPreferencesKey("bubble_size_dp")
        val BUBBLE_OPACITY = floatPreferencesKey("bubble_opacity")
        val BUBBLE_COLOR = longPreferencesKey("bubble_color_hex")
        val BUBBLE_ICON = stringPreferencesKey("bubble_icon_style")
        val BUBBLE_EDGE_SNAP = booleanPreferencesKey("bubble_edge_snap")
        val BUBBLE_POS_X = intPreferencesKey("bubble_pos_x")
        val BUBBLE_POS_Y = intPreferencesKey("bubble_pos_y")
        val MENU_LAYOUT = stringPreferencesKey("menu_layout_style")

        val SOURCE_LANG = stringPreferencesKey("source_language")
        val AUTO_DETECT_LANG = booleanPreferencesKey("auto_detect_language")
        val PROVIDER_TYPE = stringPreferencesKey("provider_type")
        val AUTO_INTERVAL_SEC = intPreferencesKey("auto_translate_interval_sec")
        val PRESERVE_NAMES = booleanPreferencesKey("preserve_names_terms")

        val URDU_FONT = stringPreferencesKey("urdu_font_style")
        val OVERLAY_TEXT_SIZE = floatPreferencesKey("overlay_text_size_sp")
        val OVERLAY_TEXT_COLOR = longPreferencesKey("overlay_text_color_hex")
        val OVERLAY_BG_COLOR = longPreferencesKey("overlay_bg_color_hex")
        val OVERLAY_BG_OPACITY = floatPreferencesKey("overlay_bg_opacity")
        val OVERLAY_ALIGN = stringPreferencesKey("overlay_text_alignment")
        val OVERLAY_LAYOUT = stringPreferencesKey("overlay_layout_style")
        val SHOW_ORIGINAL = booleanPreferencesKey("show_original_text")
        val SHOW_TRANSLATED = booleanPreferencesKey("show_translated_text")

        val MANGA_MODE = booleanPreferencesKey("manga_manhwa_mode")
        val BUBBLE_DETECTION = booleanPreferencesKey("speech_bubble_detection")
        val DIALOGUE_GROUPING = booleanPreferencesKey("dialogue_grouping")
        val PANEL_ORDER = stringPreferencesKey("panel_reading_order")
        val COMIC_OVERLAY_STYLE = stringPreferencesKey("comic_overlay_style")

        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            UserPreferences(
                bubbleSizeDp = prefs[Keys.BUBBLE_SIZE] ?: 56f,
                bubbleOpacity = prefs[Keys.BUBBLE_OPACITY] ?: 0.92f,
                bubbleColorHex = prefs[Keys.BUBBLE_COLOR] ?: 0xFF0D9488L,
                bubbleIconStyle = safeEnum(prefs[Keys.BUBBLE_ICON], BubbleIconStyle.TRANSLATE_URDU),
                bubbleEdgeSnap = prefs[Keys.BUBBLE_EDGE_SNAP] ?: true,
                bubblePosX = prefs[Keys.BUBBLE_POS_X] ?: 24,
                bubblePosY = prefs[Keys.BUBBLE_POS_Y] ?: 360,
                menuLayoutStyle = safeEnum(prefs[Keys.MENU_LAYOUT], MenuLayoutStyle.GRID),
                sourceLanguage = safeEnum(prefs[Keys.SOURCE_LANG], SourceLanguage.AUTO),
                autoDetectLanguage = prefs[Keys.AUTO_DETECT_LANG] ?: true,
                providerType = safeEnum(prefs[Keys.PROVIDER_TYPE], TranslationProviderType.AUTO_SMART),
                autoTranslateIntervalSec = prefs[Keys.AUTO_INTERVAL_SEC] ?: 4,
                preserveNamesAndTerms = prefs[Keys.PRESERVE_NAMES] ?: true,
                urduFontStyle = safeEnum(prefs[Keys.URDU_FONT], UrduFontStyle.NASTALIQ),
                overlayTextSizeSp = prefs[Keys.OVERLAY_TEXT_SIZE] ?: 15f,
                overlayTextColorHex = prefs[Keys.OVERLAY_TEXT_COLOR] ?: 0xFFF8FAFCL,
                overlayBgColorHex = prefs[Keys.OVERLAY_BG_COLOR] ?: 0xFF0F172AL,
                overlayBgOpacity = prefs[Keys.OVERLAY_BG_OPACITY] ?: 0.88f,
                overlayTextAlignment = safeEnum(prefs[Keys.OVERLAY_ALIGN], OverlayTextAlignment.RIGHT),
                overlayLayoutStyle = safeEnum(prefs[Keys.OVERLAY_LAYOUT], OverlayLayoutStyle.CARD),
                showOriginalText = prefs[Keys.SHOW_ORIGINAL] ?: false,
                showTranslatedText = prefs[Keys.SHOW_TRANSLATED] ?: true,
                mangaManhwaMode = prefs[Keys.MANGA_MODE] ?: true,
                speechBubbleDetection = prefs[Keys.BUBBLE_DETECTION] ?: true,
                dialogueGrouping = prefs[Keys.DIALOGUE_GROUPING] ?: true,
                panelReadingOrder = safeEnum(prefs[Keys.PANEL_ORDER], PanelReadingOrder.WEBTOON_TOP_TO_BOTTOM),
                comicOverlayStyle = safeEnum(prefs[Keys.COMIC_OVERLAY_STYLE], OverlayLayoutStyle.SPEECH_BUBBLE),
                ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 0.95f
            )
        }

    suspend fun updateBubblePosition(x: Int, y: Int) {
        dataStore.edit {
            it[Keys.BUBBLE_POS_X] = x
            it[Keys.BUBBLE_POS_Y] = y
        }
    }

    suspend fun updateBubbleSize(sizeDp: Float) = dataStore.edit { it[Keys.BUBBLE_SIZE] = sizeDp.coerceIn(48f, 84f) }
    suspend fun updateBubbleOpacity(opacity: Float) = dataStore.edit { it[Keys.BUBBLE_OPACITY] = opacity.coerceIn(0.35f, 1f) }
    suspend fun updateBubbleColor(colorHex: Long) = dataStore.edit { it[Keys.BUBBLE_COLOR] = colorHex }
    suspend fun updateBubbleIcon(style: BubbleIconStyle) = dataStore.edit { it[Keys.BUBBLE_ICON] = style.name }
    suspend fun updateBubbleEdgeSnap(enabled: Boolean) = dataStore.edit { it[Keys.BUBBLE_EDGE_SNAP] = enabled }
    suspend fun updateMenuLayout(style: MenuLayoutStyle) = dataStore.edit { it[Keys.MENU_LAYOUT] = style.name }

    suspend fun updateSourceLanguage(lang: SourceLanguage) = dataStore.edit { it[Keys.SOURCE_LANG] = lang.name }
    suspend fun updateAutoDetectLanguage(enabled: Boolean) = dataStore.edit { it[Keys.AUTO_DETECT_LANG] = enabled }
    suspend fun updateProviderType(type: TranslationProviderType) = dataStore.edit { it[Keys.PROVIDER_TYPE] = type.name }
    suspend fun updateAutoIntervalSec(sec: Int) = dataStore.edit { it[Keys.AUTO_INTERVAL_SEC] = sec.coerceIn(2, 15) }
    suspend fun updatePreserveNames(enabled: Boolean) = dataStore.edit { it[Keys.PRESERVE_NAMES] = enabled }

    suspend fun updateUrduFont(font: UrduFontStyle) = dataStore.edit { it[Keys.URDU_FONT] = font.name }
    suspend fun updateOverlayTextSize(sp: Float) = dataStore.edit { it[Keys.OVERLAY_TEXT_SIZE] = sp.coerceIn(12f, 24f) }
    suspend fun updateOverlayTextColor(hex: Long) = dataStore.edit { it[Keys.OVERLAY_TEXT_COLOR] = hex }
    suspend fun updateOverlayBgColor(hex: Long) = dataStore.edit { it[Keys.OVERLAY_BG_COLOR] = hex }
    suspend fun updateOverlayBgOpacity(opacity: Float) = dataStore.edit { it[Keys.OVERLAY_BG_OPACITY] = opacity.coerceIn(0.35f, 1f) }
    suspend fun updateOverlayTextAlignment(align: OverlayTextAlignment) = dataStore.edit { it[Keys.OVERLAY_ALIGN] = align.name }
    suspend fun updateOverlayLayoutStyle(style: OverlayLayoutStyle) = dataStore.edit { it[Keys.OVERLAY_LAYOUT] = style.name }
    suspend fun updateShowOriginalText(show: Boolean) = dataStore.edit { it[Keys.SHOW_ORIGINAL] = show }
    suspend fun updateShowTranslatedText(show: Boolean) = dataStore.edit { it[Keys.SHOW_TRANSLATED] = show }

    suspend fun updateMangaManhwaMode(enabled: Boolean) = dataStore.edit { it[Keys.MANGA_MODE] = enabled }
    suspend fun updateSpeechBubbleDetection(enabled: Boolean) = dataStore.edit { it[Keys.BUBBLE_DETECTION] = enabled }
    suspend fun updateDialogueGrouping(enabled: Boolean) = dataStore.edit { it[Keys.DIALOGUE_GROUPING] = enabled }
    suspend fun updatePanelReadingOrder(order: PanelReadingOrder) = dataStore.edit { it[Keys.PANEL_ORDER] = order.name }
    suspend fun updateComicOverlayStyle(style: OverlayLayoutStyle) = dataStore.edit { it[Keys.COMIC_OVERLAY_STYLE] = style.name }

    suspend fun updateTtsRate(rate: Float) = dataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.5f, 1.8f) }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T =
        try {
            if (raw.isNullOrBlank()) fallback else enumValueOf<T>(raw)
        } catch (_: IllegalArgumentException) {
            fallback
        }
}
