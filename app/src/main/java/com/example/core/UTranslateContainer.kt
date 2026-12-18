package com.example.core

import android.content.Context
import com.example.comic_detection.ComicPanelDetector
import com.example.data.local.HistoryRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.UTranslateDatabase
import com.example.data.local.uTranslateDataStore
import com.example.floating.FloatingControllerState
import com.example.ocr.UniversalOcrEngine
import com.example.screen_capture.ScreenCaptureManager
import com.example.translation.GeminiUrduTranslationProvider
import com.example.translation.MlKitOnDeviceTranslationProvider
import com.example.translation.UrduTranslationCoordinator
import com.example.tts.UrduTtsManager

class UTranslateContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: UTranslateDatabase by lazy { UTranslateDatabase.build(appContext) }
    val historyRepository: HistoryRepository by lazy { HistoryRepository(database.translationHistoryDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(appContext.uTranslateDataStore) }

    val ocrEngine: UniversalOcrEngine by lazy { UniversalOcrEngine() }
    val comicDetector: ComicPanelDetector by lazy { ComicPanelDetector() }
    val geminiProvider: GeminiUrduTranslationProvider by lazy { GeminiUrduTranslationProvider() }
    val mlKitProvider: MlKitOnDeviceTranslationProvider by lazy { MlKitOnDeviceTranslationProvider() }

    val translationCoordinator: UrduTranslationCoordinator by lazy {
        UrduTranslationCoordinator(
            context = appContext,
            ocrEngine = ocrEngine,
            comicDetector = comicDetector,
            geminiProvider = geminiProvider,
            mlKitProvider = mlKitProvider,
            historyRepository = historyRepository
        )
    }

    val screenCaptureManager: ScreenCaptureManager by lazy { ScreenCaptureManager(appContext) }
    val ttsManager: UrduTtsManager by lazy { UrduTtsManager(appContext) }
    val permissionManager: PermissionManager by lazy {
        PermissionManager(appContext, screenCaptureManager, ttsManager)
    }
    val floatingState: FloatingControllerState by lazy { FloatingControllerState() }
}
