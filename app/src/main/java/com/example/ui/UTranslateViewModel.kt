package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.UTranslateContainer
import com.example.data.local.TranslationHistoryEntity
import com.example.data.local.UserPreferences
import com.example.domain.model.BubbleIconStyle
import com.example.domain.model.MenuLayoutStyle
import com.example.domain.model.OfflineModelStatus
import com.example.domain.model.OverlayLayoutStyle
import com.example.domain.model.OverlayTextAlignment
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.PermissionStatusSummary
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationProviderType
import com.example.domain.model.TranslationSessionResult
import com.example.domain.model.UrduFontStyle
import com.example.floating.FloatingTranslatorService
import com.example.floating.FloatingUiState
import com.example.tts.TtsPlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ManualTranslateState {
    data object Idle : ManualTranslateState
    data object Loading : ManualTranslateState
    data class Success(val urduText: String, val providerUsed: String) : ManualTranslateState
    data class Error(val message: String) : ManualTranslateState
}

sealed interface ImageTranslateState {
    data object Idle : ImageTranslateState
    data object Loading : ImageTranslateState
    data class Success(
        val bitmap: Bitmap,
        val result: TranslationSessionResult,
        val selectedIndex: Int = 0,
        val showOriginal: Boolean = false,
        val showTranslation: Boolean = true
    ) : ImageTranslateState
    data class Error(val message: String) : ImageTranslateState
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    COMICS("Comics / WEBTOON"),
    FAVORITES("Favorites")
}

class UTranslateViewModel(
    application: Application,
    private val container: UTranslateContainer
) : AndroidViewModel(application) {

    val preferences: StateFlow<UserPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val floatingState: StateFlow<FloatingUiState> = container.floatingState.uiState

    val recentHistory: StateFlow<List<TranslationHistoryEntity>> =
        container.historyRepository.recentHistory(4)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    val filteredHistory: StateFlow<List<TranslationHistoryEntity>> = combine(
        container.historyRepository.allHistory,
        _searchQuery,
        _historyFilter
    ) { items, query, filter ->
        val byFilter = when (filter) {
            HistoryFilter.ALL -> items
            HistoryFilter.COMICS -> items.filter { it.isComic }
            HistoryFilter.FAVORITES -> items.filter { it.isFavorite }
        }
        if (query.isBlank()) byFilter else {
            val q = query.trim().lowercase()
            byFilter.filter {
                it.sourceText.lowercase().contains(q) || it.translatedUrdu.contains(q)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissionStatus = MutableStateFlow(container.permissionManager.currentStatus())
    val permissionStatus: StateFlow<PermissionStatusSummary> = _permissionStatus.asStateFlow()

    private val _offlineModelStatus = MutableStateFlow(OfflineModelStatus(SourceLanguage.ENGLISH))
    val offlineModelStatus: StateFlow<OfflineModelStatus> = _offlineModelStatus.asStateFlow()

    private val _manualState = MutableStateFlow<ManualTranslateState>(ManualTranslateState.Idle)
    val manualState: StateFlow<ManualTranslateState> = _manualState.asStateFlow()

    private val _imageState = MutableStateFlow<ImageTranslateState>(ImageTranslateState.Idle)
    val imageState: StateFlow<ImageTranslateState> = _imageState.asStateFlow()

    private val _isOnline = MutableStateFlow(container.translationCoordinator.isNetworkConnected())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    val ttsPlaybackState: StateFlow<TtsPlaybackState> = container.ttsManager.playbackState
    val isUrduTtsAvailable: StateFlow<Boolean> = container.ttsManager.urduVoiceAvailable
    val ttsStatusMessage: StateFlow<String> = container.ttsManager.voiceStatusMessage

    init {
        refreshSystemStatus()
        viewModelScope.launch {
            combine(
                container.screenCaptureManager.hasActiveConsent,
                container.ttsManager.urduVoiceAvailable,
                container.ttsManager.voiceStatusMessage
            ) { consent, ttsReady, ttsMsg ->
                PermissionStatusSummary(
                    canDrawOverlays = container.permissionManager.canDrawOverlays(),
                    hasNotificationPermission = container.permissionManager.hasNotificationPermission(),
                    hasMediaProjectionConsent = consent,
                    isUrduTtsAvailable = ttsReady,
                    urduTtsStatusMessage = ttsMsg
                )
            }.collect { summary ->
                _permissionStatus.value = summary
            }
        }
    }

    fun refreshSystemStatus() {
        _permissionStatus.value = container.permissionManager.currentStatus()
        _isOnline.value = container.translationCoordinator.isNetworkConnected()
        viewModelScope.launch {
            val lang = preferences.value.sourceLanguage
            _offlineModelStatus.value = container.translationCoordinator.mlKitProvider.getModelStatus(lang)
        }
    }

    fun toggleFloatingService(): Boolean {
        val ctx = getApplication<Application>()
        if (!container.permissionManager.canDrawOverlays()) {
            refreshSystemStatus()
            return false
        }
        if (floatingState.value.isServiceRunning) {
            FloatingTranslatorService.stop(ctx)
        } else {
            FloatingTranslatorService.start(ctx)
        }
        return true
    }

    fun startFloatingWithAction(action: String): Boolean {
        val ctx = getApplication<Application>()
        if (!container.permissionManager.canDrawOverlays()) {
            refreshSystemStatus()
            return false
        }
        FloatingTranslatorService.start(ctx, action)
        return true
    }

    fun translateManualText(text: String, sourceLanguage: SourceLanguage) {
        viewModelScope.launch {
            _manualState.value = ManualTranslateState.Loading
            try {
                val prefs = container.preferencesRepository.preferencesFlow.first()
                val res = container.translationCoordinator.translateManualText(text, sourceLanguage, prefs)
                res.onSuccess { (urdu, provider) ->
                    _manualState.value = ManualTranslateState.Success(urdu, provider)
                }.onFailure { err ->
                    _manualState.value = ManualTranslateState.Error(err.localizedMessage ?: "Translation failed.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _manualState.value = ManualTranslateState.Error(e.localizedMessage ?: "Translation failed.")
            }
        }
    }

    fun translatePickedImage(uri: Uri) {
        viewModelScope.launch {
            _imageState.value = ImageTranslateState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) { decodeBitmapFromUri(uri) }
                val prefs = container.preferencesRepository.preferencesFlow.first()
                val mode = if (prefs.mangaManhwaMode) TranslationMode.MANGA_MANHWA else TranslationMode.IMAGE
                val session = container.translationCoordinator.translateBitmap(
                    bitmap = bitmap,
                    mode = mode,
                    prefs = prefs,
                    saveToHistory = true
                )
                if (session.errorMessage != null && session.blocks.isEmpty()) {
                    _imageState.value = ImageTranslateState.Error(session.errorMessage)
                } else {
                    _imageState.value = ImageTranslateState.Success(
                        bitmap = bitmap,
                        result = session,
                        selectedIndex = 0,
                        showOriginal = prefs.showOriginalText,
                        showTranslation = prefs.showTranslatedText
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageState.value = ImageTranslateState.Error(e.localizedMessage ?: "Failed to process image.")
            }
        }
    }

    fun selectImageBlock(index: Int) {
        val current = _imageState.value as? ImageTranslateState.Success ?: return
        if (index in current.result.blocks.indices) {
            _imageState.value = current.copy(selectedIndex = index)
        }
    }

    fun stepImageBlock(delta: Int) {
        val current = _imageState.value as? ImageTranslateState.Success ?: return
        val count = current.result.blocks.size
        if (count == 0) return
        val next = ((current.selectedIndex + delta) % count + count) % count
        _imageState.value = current.copy(selectedIndex = next)
    }

    fun toggleImageOriginal() {
        val current = _imageState.value as? ImageTranslateState.Success ?: return
        _imageState.value = current.copy(showOriginal = !current.showOriginal)
    }

    fun toggleImageTranslation() {
        val current = _imageState.value as? ImageTranslateState.Success ?: return
        _imageState.value = current.copy(showTranslation = !current.showTranslation)
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap {
        val ctx = getApplication<Application>()
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > 1800) {
                    val scale = 1800f / maxSide.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
        }
        return if (raw.config == Bitmap.Config.ARGB_8888) raw else raw.copy(Bitmap.Config.ARGB_8888, false)
    }

    fun downloadOfflineModel(sourceLanguage: SourceLanguage) {
        viewModelScope.launch {
            _offlineModelStatus.value = _offlineModelStatus.value.copy(isDownloading = true, errorMessage = null)
            _offlineModelStatus.value = container.translationCoordinator.mlKitProvider.downloadLanguagePair(sourceLanguage)
        }
    }

    fun copyToClipboard(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("U-Translate Urdu", text))
    }

    fun speakUrdu(text: String) {
        container.ttsManager.setSpeechRate(preferences.value.ttsSpeechRate)
        container.ttsManager.speak(text)
    }

    fun repeatSpeech() = container.ttsManager.repeat()
    fun stopSpeech() = container.ttsManager.stop()

    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun setHistoryFilter(filter: HistoryFilter) { _historyFilter.value = filter }
    fun toggleFavorite(id: Long) = viewModelScope.launch { container.historyRepository.toggleFavorite(id) }
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { container.historyRepository.deleteById(id) }
    fun clearHistory() = viewModelScope.launch { container.historyRepository.clearAll() }

    // Preference updaters
    fun updateBubbleSize(v: Float) = viewModelScope.launch { container.preferencesRepository.updateBubbleSize(v) }
    fun updateBubbleOpacity(v: Float) = viewModelScope.launch { container.preferencesRepository.updateBubbleOpacity(v) }
    fun updateBubbleColor(hex: Long) = viewModelScope.launch { container.preferencesRepository.updateBubbleColor(hex) }
    fun updateBubbleIcon(style: BubbleIconStyle) = viewModelScope.launch { container.preferencesRepository.updateBubbleIcon(style) }
    fun updateBubbleEdgeSnap(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateBubbleEdgeSnap(v) }
    fun updateMenuLayout(style: MenuLayoutStyle) = viewModelScope.launch { container.preferencesRepository.updateMenuLayout(style) }

    fun updateSourceLanguage(lang: SourceLanguage) = viewModelScope.launch {
        container.preferencesRepository.updateSourceLanguage(lang)
        _offlineModelStatus.value = container.translationCoordinator.mlKitProvider.getModelStatus(lang)
    }
    fun updateAutoDetectLanguage(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateAutoDetectLanguage(v) }
    fun updateProviderType(t: TranslationProviderType) = viewModelScope.launch { container.preferencesRepository.updateProviderType(t) }
    fun updateAutoIntervalSec(sec: Int) = viewModelScope.launch { container.preferencesRepository.updateAutoIntervalSec(sec) }
    fun updatePreserveNames(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updatePreserveNames(v) }

    fun updateUrduFont(font: UrduFontStyle) = viewModelScope.launch { container.preferencesRepository.updateUrduFont(font) }
    fun updateOverlayTextSize(sp: Float) = viewModelScope.launch { container.preferencesRepository.updateOverlayTextSize(sp) }
    fun updateOverlayTextColor(hex: Long) = viewModelScope.launch { container.preferencesRepository.updateOverlayTextColor(hex) }
    fun updateOverlayBgColor(hex: Long) = viewModelScope.launch { container.preferencesRepository.updateOverlayBgColor(hex) }
    fun updateOverlayBgOpacity(v: Float) = viewModelScope.launch { container.preferencesRepository.updateOverlayBgOpacity(v) }
    fun updateOverlayTextAlignment(a: OverlayTextAlignment) = viewModelScope.launch { container.preferencesRepository.updateOverlayTextAlignment(a) }
    fun updateOverlayLayoutStyle(s: OverlayLayoutStyle) = viewModelScope.launch { container.preferencesRepository.updateOverlayLayoutStyle(s) }
    fun updateShowOriginalText(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateShowOriginalText(v) }
    fun updateShowTranslatedText(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateShowTranslatedText(v) }

    fun updateMangaManhwaMode(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateMangaManhwaMode(v) }
    fun updateSpeechBubbleDetection(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateSpeechBubbleDetection(v) }
    fun updateDialogueGrouping(v: Boolean) = viewModelScope.launch { container.preferencesRepository.updateDialogueGrouping(v) }
    fun updatePanelReadingOrder(o: PanelReadingOrder) = viewModelScope.launch { container.preferencesRepository.updatePanelReadingOrder(o) }
    fun updateComicOverlayStyle(s: OverlayLayoutStyle) = viewModelScope.launch { container.preferencesRepository.updateComicOverlayStyle(s) }

    fun updateTtsRate(rate: Float) = viewModelScope.launch {
        container.preferencesRepository.updateTtsRate(rate)
        container.ttsManager.setSpeechRate(rate)
    }

    class Factory(
        private val application: Application,
        private val container: UTranslateContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UTranslateViewModel(application, container) as T
        }
    }
}
