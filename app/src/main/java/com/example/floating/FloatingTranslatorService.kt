package com.example.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.UTranslateApplication
import com.example.core.UTranslateContainer
import com.example.data.local.UserPreferences
import com.example.domain.model.FloatingMenuAction
import com.example.domain.model.RectBounds
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSessionResult
import com.example.overlay.AreaSelectorOverlayContent
import com.example.overlay.FloatingBubbleContent
import com.example.overlay.FloatingMenuDeckContent
import com.example.overlay.TranslationNavigatorBarContent
import com.example.overlay.TranslationOverlayContent
import com.example.screen_capture.CaptureOutcome
import com.example.screen_capture.ScreenCaptureConsentActivity
import com.example.screen_capture.ScreenCaptureManager
import com.example.ui.theme.UTranslateTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingTranslatorService : Service() {

    private lateinit var container: UTranslateContainer
    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var bubbleView: ComposeView? = null
    private var bubbleOwner: ServiceComposeWindowOwner? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var menuView: ComposeView? = null
    private var menuOwner: ServiceComposeWindowOwner? = null
    private var menuParams: WindowManager.LayoutParams? = null

    private var overlayView: ComposeView? = null
    private var overlayOwner: ServiceComposeWindowOwner? = null

    private var overlayNavView: ComposeView? = null
    private var overlayNavOwner: ServiceComposeWindowOwner? = null

    private var areaView: ComposeView? = null
    private var areaOwner: ServiceComposeWindowOwner? = null

    private var autoScanJob: Job? = null
    private var lastAutoSignature: Long? = null
    private var pendingCaptureAction: String? = null
    private var dragAccumulator = 0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        container = (application as UTranslateApplication).container
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        createNotificationChannel()
        startForegroundWithNotification(isPaused = false)

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please grant Display over other apps permission first.", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }

        container.floatingState.update {
            it.copy(isServiceRunning = true, isBubbleVisible = true, errorMessage = null)
        }

        serviceScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            attachBubbleWindow(prefs)
            observeStateForWindows()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> handleMenuAction(FloatingMenuAction.PAUSE_SCANNING)
            ACTION_RESUME -> handleMenuAction(FloatingMenuAction.RESUME_SCANNING)
            ACTION_STOP -> handleMenuAction(FloatingMenuAction.CLOSE_FLOATING_MODE)
            ACTION_TRIGGER_FULL_SCREEN -> handleMenuAction(FloatingMenuAction.FULL_SCREEN_TRANSLATE)
            ACTION_TRIGGER_QUICK -> handleMenuAction(FloatingMenuAction.QUICK_TRANSLATE)
            ACTION_TRIGGER_SELECT_AREA -> handleMenuAction(FloatingMenuAction.SELECT_AREA)
            ACTION_TRIGGER_AUTO -> toggleAutoTranslate(true)
            ACTION_MEDIA_PROJECTION_RESULT -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val pending = intent.getStringExtra(EXTRA_PENDING_ACTION) ?: pendingCaptureAction
                pendingCaptureAction = null
                if (data != null && container.screenCaptureManager.initializeProjection(code, data)) {
                    container.floatingState.update {
                        it.copy(statusBanner = "Screen capture ready.", errorMessage = null)
                    }
                    serviceScope.launch {
                        // Allow Android system MediaProjection consent dialog to finish dismissing
                        delay(450L)
                        when (pending) {
                            FloatingMenuAction.FULL_SCREEN_TRANSLATE.name -> performScreenTranslation(TranslationMode.FULL_SCREEN)
                            FloatingMenuAction.QUICK_TRANSLATE.name -> performScreenTranslation(TranslationMode.QUICK)
                            FloatingMenuAction.SELECT_AREA.name -> openAreaSelector()
                            FloatingMenuAction.AUTO_TRANSLATE.name -> toggleAutoTranslate(true)
                        }
                    }
                } else {
                    container.floatingState.update {
                        it.copy(errorMessage = "Screen capture consent was cancelled.")
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun observeStateForWindows() {
        serviceScope.launch {
            container.floatingState.uiState.collect { state ->
                if (state.isMenuExpanded && menuView == null) {
                    attachMenuWindow()
                } else if (!state.isMenuExpanded && menuView != null) {
                    removeMenuWindow()
                }

                val shouldShowOverlay = state.currentResult != null &&
                    (state.showTranslationOverlay || state.showOriginalOverlay)
                if (shouldShowOverlay && overlayView == null) {
                    attachTranslationOverlayWindow()
                } else if (!shouldShowOverlay && overlayView != null) {
                    removeTranslationOverlayWindow()
                }

                if (state.isAreaSelectorVisible && areaView == null) {
                    attachAreaSelectorWindow()
                } else if (!state.isAreaSelectorVisible && areaView != null) {
                    removeAreaSelectorWindow()
                }
            }
        }
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun attachBubbleWindow(prefs: UserPreferences) {
        if (bubbleView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.bubblePosX
            y = prefs.bubblePosY
        }

        val owner = ServiceComposeWindowOwner().apply { onCreate() }
        val view = ComposeView(this).apply {
            owner.attachToView(this)
            setContent {
                val currentPrefs by container.preferencesRepository.preferencesFlow.collectAsState(initial = prefs)
                val uiState by container.floatingState.uiState.collectAsState()
                UTranslateTheme {
                    FloatingBubbleContent(
                        prefs = currentPrefs,
                        uiState = uiState,
                        onTapBubble = {
                            if (dragAccumulator < 18f) {
                                container.floatingState.update {
                                    it.copy(isMenuExpanded = !it.isMenuExpanded)
                                }
                            }
                            dragAccumulator = 0f
                        },
                        onRestoreFromMinimized = {
                            container.floatingState.update {
                                it.copy(isBubbleMinimized = false, isMenuExpanded = true)
                            }
                        },
                        onDragDelta = { dx, dy ->
                            dragAccumulator += abs(dx) + abs(dy)
                            val p = bubbleParams ?: return@FloatingBubbleContent
                            p.x += dx.toInt()
                            p.y += dy.toInt()
                            runCatching { windowManager.updateViewLayout(this, p) }
                        },
                        onDragEnd = {
                            val p = bubbleParams ?: return@FloatingBubbleContent
                            serviceScope.launch {
                                val latest = container.preferencesRepository.preferencesFlow.first()
                                val screenW = resources.displayMetrics.widthPixels
                                val screenH = resources.displayMetrics.heightPixels
                                val finalX = if (latest.bubbleEdgeSnap) {
                                    if (p.x < screenW / 2) 16 else (screenW - 180).coerceAtLeast(16)
                                } else {
                                    p.x.coerceIn(0, (screenW - 140).coerceAtLeast(16))
                                }
                                val finalY = p.y.coerceIn(60, (screenH - 200).coerceAtLeast(120))
                                p.x = finalX
                                p.y = finalY
                                runCatching { windowManager.updateViewLayout(this@apply, p) }
                                container.preferencesRepository.updateBubblePosition(finalX, finalY)
                            }
                        }
                    )
                }
            }
        }
        bubbleParams = params
        bubbleOwner = owner
        bubbleView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun attachMenuWindow() {
        if (menuView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        val owner = ServiceComposeWindowOwner().apply { onCreate() }
        val view = ComposeView(this).apply {
            owner.attachToView(this)
            setContent {
                val prefs by container.preferencesRepository.preferencesFlow.collectAsState(initial = UserPreferences())
                val uiState by container.floatingState.uiState.collectAsState()
                UTranslateTheme {
                    FloatingMenuDeckContent(
                        prefs = prefs,
                        uiState = uiState,
                        onAction = ::handleMenuAction,
                        onMinimize = {
                            container.floatingState.update {
                                it.copy(isMenuExpanded = false, isBubbleMinimized = true)
                            }
                        },
                        onCollapseMenu = {
                            container.floatingState.update { it.copy(isMenuExpanded = false) }
                        },
                        onDismissMessage = { container.floatingState.clearStatusAndError() }
                    )
                }
            }
        }
        menuParams = params
        menuOwner = owner
        menuView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun removeMenuWindow() {
        menuView?.let { runCatching { windowManager.removeView(it) } }
        menuOwner?.onDestroy()
        menuView = null
        menuOwner = null
        menuParams = null
    }

    private fun attachTranslationOverlayWindow() {
        if (overlayView != null) return
        // FLAG_NOT_TOUCHABLE preserves full touch/scroll usability on underlying apps (WEBTOON, Chrome, etc.)
        val cardParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val cardOwner = ServiceComposeWindowOwner().apply { onCreate() }
        val cardView = ComposeView(this).apply {
            cardOwner.attachToView(this)
            setContent {
                val prefs by container.preferencesRepository.preferencesFlow.collectAsState(initial = UserPreferences())
                val uiState by container.floatingState.uiState.collectAsState()
                UTranslateTheme {
                    TranslationOverlayContent(
                        prefs = prefs,
                        uiState = uiState
                    )
                }
            }
        }
        overlayOwner = cardOwner
        overlayView = cardView
        runCatching { windowManager.addView(cardView, cardParams) }

        // Separate compact interactive navigator pill at the bottom
        val navParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 24
        }

        val navOwner = ServiceComposeWindowOwner().apply { onCreate() }
        val navView = ComposeView(this).apply {
            navOwner.attachToView(this)
            setContent {
                val uiState by container.floatingState.uiState.collectAsState()
                UTranslateTheme {
                    TranslationNavigatorBarContent(
                        uiState = uiState,
                        onPrevious = { handleMenuAction(FloatingMenuAction.PREVIOUS_DETECTED_TEXT) },
                        onNext = { handleMenuAction(FloatingMenuAction.NEXT_DETECTED_TEXT) },
                        onCopyActive = { handleMenuAction(FloatingMenuAction.COPY_TRANSLATION) },
                        onSpeakActive = { handleMenuAction(FloatingMenuAction.TEXT_TO_SPEECH) },
                        onToggleOriginal = {
                            val showOrig = !uiState.showOriginalOverlay
                            container.floatingState.update { it.copy(showOriginalOverlay = showOrig) }
                        },
                        onHideOverlays = {
                            container.floatingState.update {
                                it.copy(showTranslationOverlay = false, showOriginalOverlay = false)
                            }
                        }
                    )
                }
            }
        }
        overlayNavOwner = navOwner
        overlayNavView = navView
        runCatching { windowManager.addView(navView, navParams) }
    }

    private fun removeTranslationOverlayWindow() {
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        overlayOwner?.onDestroy()
        overlayView = null
        overlayOwner = null

        overlayNavView?.let { runCatching { windowManager.removeView(it) } }
        overlayNavOwner?.onDestroy()
        overlayNavView = null
        overlayNavOwner = null
    }

    private fun attachAreaSelectorWindow() {
        if (areaView != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val owner = ServiceComposeWindowOwner().apply { onCreate() }
        val view = ComposeView(this).apply {
            owner.attachToView(this)
            setContent {
                UTranslateTheme {
                    AreaSelectorOverlayContent(
                        onConfirmArea = { crop ->
                            container.floatingState.update { it.copy(isAreaSelectorVisible = false) }
                            performScreenTranslation(TranslationMode.SELECT_AREA, crop)
                        },
                        onCancel = {
                            container.floatingState.update { it.copy(isAreaSelectorVisible = false) }
                        }
                    )
                }
            }
        }
        areaOwner = owner
        areaView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun removeAreaSelectorWindow() {
        areaView?.let { runCatching { windowManager.removeView(it) } }
        areaOwner?.onDestroy()
        areaView = null
        areaOwner = null
    }

    private fun handleMenuAction(action: FloatingMenuAction) {
        when (action) {
            FloatingMenuAction.FULL_SCREEN_TRANSLATE -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                performScreenTranslation(TranslationMode.FULL_SCREEN)
            }
            FloatingMenuAction.QUICK_TRANSLATE -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                performScreenTranslation(TranslationMode.QUICK)
            }
            FloatingMenuAction.SELECT_AREA -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                openAreaSelector()
            }
            FloatingMenuAction.AUTO_TRANSLATE -> {
                val next = !container.floatingState.uiState.value.isAutoTranslateActive
                toggleAutoTranslate(next)
            }
            FloatingMenuAction.IMAGE_TRANSLATE -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                launchMainAppRoute(MainActivity.ROUTE_ACTION_IMAGE)
            }
            FloatingMenuAction.MANGA_MANHWA_MODE -> {
                serviceScope.launch {
                    val prefs = container.preferencesRepository.preferencesFlow.first()
                    val next = !prefs.mangaManhwaMode
                    container.preferencesRepository.updateMangaManhwaMode(next)
                    container.floatingState.update {
                        it.copy(statusBanner = if (next) "Manga / Manhwa / WEBTOON mode ON" else "Standard page mode ON")
                    }
                }
            }
            FloatingMenuAction.SHOW_ORIGINAL_TEXT -> {
                serviceScope.launch { container.preferencesRepository.updateShowOriginalText(true) }
                container.floatingState.update { it.copy(showOriginalOverlay = true, statusBanner = "Original text visible") }
            }
            FloatingMenuAction.HIDE_ORIGINAL_TEXT -> {
                serviceScope.launch { container.preferencesRepository.updateShowOriginalText(false) }
                container.floatingState.update { it.copy(showOriginalOverlay = false, statusBanner = "Original text hidden") }
            }
            FloatingMenuAction.SHOW_TRANSLATION -> {
                serviceScope.launch { container.preferencesRepository.updateShowTranslatedText(true) }
                container.floatingState.update { it.copy(showTranslationOverlay = true, statusBanner = "Urdu overlay visible") }
            }
            FloatingMenuAction.HIDE_TRANSLATION -> {
                serviceScope.launch { container.preferencesRepository.updateShowTranslatedText(false) }
                container.floatingState.update { it.copy(showTranslationOverlay = false, statusBanner = "Urdu overlay hidden") }
            }
            FloatingMenuAction.COPY_TRANSLATION -> {
                val state = container.floatingState.uiState.value
                val text = state.activeBlock?.translatedUrdu
                    ?: state.currentResult?.blocks?.joinToString("\n") { it.translatedUrdu }
                if (text.isNullOrBlank()) {
                    container.floatingState.update { it.copy(errorMessage = "No Urdu translation to copy yet.") }
                } else {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("U-Translate Urdu", text))
                    container.floatingState.update { it.copy(statusBanner = "Copied Urdu translation to clipboard") }
                    if (!state.isMenuExpanded) {
                        Toast.makeText(this, "Copied Urdu translation", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            FloatingMenuAction.TEXT_TO_SPEECH -> {
                val state = container.floatingState.uiState.value
                val text = state.activeBlock?.translatedUrdu
                    ?: state.currentResult?.blocks?.joinToString("۔ ") { it.translatedUrdu }
                if (text.isNullOrBlank()) {
                    container.floatingState.update { it.copy(errorMessage = "Translate screen text before speaking.") }
                } else {
                    serviceScope.launch {
                        val rate = container.preferencesRepository.preferencesFlow.first().ttsSpeechRate
                        container.ttsManager.setSpeechRate(rate)
                        container.ttsManager.speak(text)
                    }
                    if (!container.ttsManager.urduVoiceAvailable.value) {
                        val msg = container.ttsManager.voiceStatusMessage.value
                        container.floatingState.update {
                            it.copy(errorMessage = msg)
                        }
                        if (!state.isMenuExpanded) {
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        }
                    } else {
                        container.floatingState.update { it.copy(statusBanner = "Speaking Urdu translation...") }
                    }
                }
            }
            FloatingMenuAction.REPEAT_SPEECH -> {
                container.ttsManager.repeat()
                container.floatingState.update { it.copy(statusBanner = "Repeating Urdu speech") }
            }
            FloatingMenuAction.PREVIOUS_DETECTED_TEXT -> {
                container.floatingState.selectPreviousBlock()
            }
            FloatingMenuAction.NEXT_DETECTED_TEXT -> {
                container.floatingState.selectNextBlock()
            }
            FloatingMenuAction.TRANSLATION_HISTORY -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                launchMainAppRoute(MainActivity.ROUTE_ACTION_HISTORY)
            }
            FloatingMenuAction.PAUSE_SCANNING -> {
                container.floatingState.update {
                    it.copy(isScanningPaused = true, statusBanner = "Scanning paused")
                }
                startForegroundWithNotification(isPaused = true)
            }
            FloatingMenuAction.RESUME_SCANNING -> {
                container.floatingState.update {
                    it.copy(isScanningPaused = false, statusBanner = "Scanning resumed")
                }
                startForegroundWithNotification(isPaused = false)
            }
            FloatingMenuAction.TRANSLATION_SETTINGS -> {
                container.floatingState.update { it.copy(isMenuExpanded = false) }
                launchMainAppRoute(MainActivity.ROUTE_ACTION_SETTINGS)
            }
            FloatingMenuAction.CLOSE_FLOATING_MODE -> {
                stopSelf()
            }
        }
    }

    private fun openAreaSelector() {
        if (!container.screenCaptureManager.hasActiveConsent.value) {
            requestMediaProjectionConsent(FloatingMenuAction.SELECT_AREA.name)
            return
        }
        container.floatingState.update {
            it.copy(
                isMenuExpanded = false,
                isAreaSelectorVisible = true,
                showTranslationOverlay = false,
                showOriginalOverlay = false
            )
        }
    }

    private fun toggleAutoTranslate(enable: Boolean) {
        if (enable && !container.screenCaptureManager.hasActiveConsent.value) {
            requestMediaProjectionConsent(FloatingMenuAction.AUTO_TRANSLATE.name)
            return
        }
        container.floatingState.update {
            it.copy(
                isAutoTranslateActive = enable,
                isScanningPaused = false,
                isMenuExpanded = false,
                statusBanner = if (enable) "Auto Translate active" else "Auto Translate stopped"
            )
        }
        autoScanJob?.cancel()
        if (enable) {
            autoScanJob = serviceScope.launch {
                while (isActive && container.floatingState.uiState.value.isAutoTranslateActive) {
                    val state = container.floatingState.uiState.value
                    val prefs = container.preferencesRepository.preferencesFlow.first()
                    if (!state.isScanningPaused && !state.isCapturingOrTranslating) {
                        performScreenTranslation(TranslationMode.AUTO, skipIfUnchanged = true)
                    }
                    delay((prefs.autoTranslateIntervalSec * 1000L).coerceAtLeast(2000L))
                }
            }
        }
    }

    private fun performScreenTranslation(
        mode: TranslationMode,
        crop: ScreenCaptureManager.CropRect? = null,
        skipIfUnchanged: Boolean = false
    ) {
        if (container.floatingState.uiState.value.isScanningPaused) {
            container.floatingState.update {
                it.copy(errorMessage = "Scanning is paused. Tap Resume Scanning first.")
            }
            return
        }

        if (!container.screenCaptureManager.hasActiveConsent.value) {
            val actionKey = when (mode) {
                TranslationMode.QUICK -> FloatingMenuAction.QUICK_TRANSLATE.name
                TranslationMode.SELECT_AREA -> FloatingMenuAction.SELECT_AREA.name
                else -> FloatingMenuAction.FULL_SCREEN_TRANSLATE.name
            }
            requestMediaProjectionConsent(actionKey)
            return
        }

        serviceScope.launch {
            container.floatingState.update {
                it.copy(isCapturingOrTranslating = true, errorMessage = null, statusBanner = "Capturing screen...")
            }

            // Temporarily hide U-Translate windows so OCR does not read our own overlay cards
            setOverlayViewsVisibility(android.view.View.INVISIBLE)
            delay(130L)

            val outcome = container.screenCaptureManager.captureScreen(crop)
            setOverlayViewsVisibility(android.view.View.VISIBLE)

            when (outcome) {
                is CaptureOutcome.ConsentRequired -> {
                    container.floatingState.update {
                        it.copy(isCapturingOrTranslating = false, errorMessage = outcome.reason)
                    }
                    requestMediaProjectionConsent(FloatingMenuAction.FULL_SCREEN_TRANSLATE.name)
                }
                is CaptureOutcome.ProtectedScreen -> {
                    container.floatingState.update {
                        it.copy(
                            isCapturingOrTranslating = false,
                            isAutoTranslateActive = false,
                            errorMessage = outcome.message,
                            isMenuExpanded = true
                        )
                    }
                }
                is CaptureOutcome.Error -> {
                    container.floatingState.update {
                        it.copy(isCapturingOrTranslating = false, errorMessage = outcome.message)
                    }
                }
                is CaptureOutcome.Success -> {
                    if (skipIfUnchanged && lastAutoSignature == outcome.frameSignature) {
                        outcome.bitmap.recycle()
                        container.floatingState.update { it.copy(isCapturingOrTranslating = false) }
                        return@launch
                    }
                    lastAutoSignature = outcome.frameSignature

                    val prefs = container.preferencesRepository.preferencesFlow.first()
                    val rawSession: TranslationSessionResult = try {
                        container.translationCoordinator.translateBitmap(
                            bitmap = outcome.bitmap,
                            mode = mode,
                            prefs = prefs,
                            saveToHistory = true
                        )
                    } finally {
                        outcome.bitmap.recycle()
                    }

                    val session = if (outcome.cropOffsetX != 0 || outcome.cropOffsetY != 0) {
                        val dx = outcome.cropOffsetX.toFloat()
                        val dy = outcome.cropOffsetY.toFloat()
                        rawSession.copy(
                            imageWidth = outcome.fullWidth,
                            imageHeight = outcome.fullHeight,
                            blocks = rawSession.blocks.map { block ->
                                val b = block.sourceBlock.bounds
                                block.copy(
                                    sourceBlock = block.sourceBlock.copy(
                                        bounds = RectBounds(
                                            left = b.left + dx,
                                            top = b.top + dy,
                                            right = b.right + dx,
                                            bottom = b.bottom + dy
                                        )
                                    )
                                )
                            }
                        )
                    } else {
                        rawSession
                    }

                    container.floatingState.update {
                        it.copy(
                            isCapturingOrTranslating = false,
                            currentResult = if (session.blocks.isNotEmpty()) session else it.currentResult,
                            selectedBlockIndex = 0,
                            showTranslationOverlay = prefs.showTranslatedText,
                            showOriginalOverlay = prefs.showOriginalText,
                            errorMessage = session.errorMessage,
                            statusBanner = if (session.blocks.isNotEmpty()) {
                                "Translated ${session.blocks.size} region(s) via ${session.providerUsed}"
                            } else null
                        )
                    }
                }
            }
        }
    }

    private fun setOverlayViewsVisibility(visibility: Int) {
        bubbleView?.visibility = visibility
        menuView?.visibility = visibility
        overlayView?.visibility = visibility
        overlayNavView?.visibility = visibility
    }

    private fun requestMediaProjectionConsent(pendingAction: String) {
        pendingCaptureAction = pendingAction
        startActivity(ScreenCaptureConsentActivity.createIntent(this, pendingAction))
    }

    private fun launchMainAppRoute(routeAction: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = routeAction
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        bubbleView?.let { v ->
            val p = bubbleParams ?: return@let
            val w = resources.displayMetrics.widthPixels
            val h = resources.displayMetrics.heightPixels
            p.x = p.x.coerceIn(16, (w - 160).coerceAtLeast(16))
            p.y = p.y.coerceIn(60, (h - 200).coerceAtLeast(120))
            runCatching { windowManager.updateViewLayout(v, p) }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification(isPaused: Boolean) {
        val notification = buildNotification(isPaused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleActionIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingTranslatorService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingTranslatorService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(
                getString(
                    if (isPaused) R.string.notification_subtitle_paused
                    else R.string.notification_subtitle_ready
                )
            )
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(
                0,
                getString(if (isPaused) R.string.action_resume else R.string.action_pause),
                toggleActionIntent
            )
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        autoScanJob?.cancel()
        serviceScope.cancel()
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleOwner?.onDestroy()
        removeMenuWindow()
        removeTranslationOverlayWindow()
        removeAreaSelectorWindow()
        container.screenCaptureManager.releaseProjectionResources()
        container.floatingState.update {
            it.copy(
                isServiceRunning = false,
                isAutoTranslateActive = false,
                isMenuExpanded = false,
                isAreaSelectorVisible = false
            )
        }
        Log.i(TAG, "FloatingTranslatorService destroyed cleanly")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FloatingTranslatorSvc"
        private const val CHANNEL_ID = "u_translate_floating"
        private const val NOTIFICATION_ID = 1042

        const val ACTION_PAUSE = "com.example.action.PAUSE"
        const val ACTION_RESUME = "com.example.action.RESUME"
        const val ACTION_STOP = "com.example.action.STOP"
        const val ACTION_TRIGGER_FULL_SCREEN = "com.example.action.TRIGGER_FULL_SCREEN"
        const val ACTION_TRIGGER_QUICK = "com.example.action.TRIGGER_QUICK"
        const val ACTION_TRIGGER_SELECT_AREA = "com.example.action.TRIGGER_SELECT_AREA"
        const val ACTION_TRIGGER_AUTO = "com.example.action.TRIGGER_AUTO"
        const val ACTION_MEDIA_PROJECTION_RESULT = "com.example.action.MEDIA_PROJECTION_RESULT"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_PENDING_ACTION = "extra_pending_action"

        fun start(context: Context, action: String? = null) {
            val intent = Intent(context, FloatingTranslatorService::class.java).apply {
                if (action != null) this.action = action
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingTranslatorService::class.java))
        }
    }
}
