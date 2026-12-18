package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.HistoryRepository
import com.example.data.local.UTranslateDatabase
import com.example.data.local.UserPreferences
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.RectBounds
import com.example.floating.FloatingUiState
import com.example.ocr.UniversalOcrEngine
import com.example.overlay.FloatingMenuDeckContent
import com.example.ui.theme.UTranslateTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UTranslateRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: UTranslateDatabase
    private lateinit var historyRepo: HistoryRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, UTranslateDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepo = HistoryRepository(db.translationHistoryDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `room history repository saves searches favorites and deletes Urdu entries`() = runTest {
        val id = historyRepo.saveTranslation(
            sourceText = "Who goes there?",
            translatedUrdu = "وہاں کون جا رہا ہے؟",
            sourceLanguage = "English",
            mode = "Manga / Manhwa",
            providerUsed = "Gemini AI",
            isComic = true,
            blockCount = 1
        )
        assertTrue(id > 0)

        val searchResults = historyRepo.searchHistory("کون").first()
        assertEquals(1, searchResults.size)
        assertEquals("Who goes there?", searchResults.first().sourceText)

        historyRepo.toggleFavorite(id)
        val afterFav = historyRepo.allHistory.first()
        assertTrue(afterFav.first().isFavorite)

        historyRepo.deleteById(id)
        assertTrue(historyRepo.allHistory.first().isEmpty())
    }

    @Test
    fun `ocr deduplication prefers richer non-latin script for overlapping bounds`() {
        val engine = UniversalOcrEngine()
        val latinFallback = OcrTextBlock(
            id = "lat",
            text = "???",
            bounds = RectBounds(100f, 100f, 300f, 180f),
            confidence = 0.7f
        )
        val koreanMatch = OcrTextBlock(
            id = "kor",
            text = "안녕하세요",
            bounds = RectBounds(105f, 102f, 298f, 178f),
            confidence = 0.92f
        )

        val deduped = engine.deduplicateOverlappingBlocks(listOf(latinFallback, koreanMatch))
        assertEquals(1, deduped.size)
        assertEquals("kor", deduped.first().id)
        engine.close()
    }

    @Test
    fun `floating menu deck displays control panel and action tiles`() {
        composeRule.setContent {
            UTranslateTheme {
                FloatingMenuDeckContent(
                    prefs = UserPreferences(),
                    uiState = FloatingUiState(isServiceRunning = true, isMenuExpanded = true),
                    onAction = {},
                    onMinimize = {},
                    onCollapseMenu = {},
                    onDismissMessage = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_menu_deck").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_action_full_screen_translate").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_action_manga_manhwa_mode").assertIsDisplayed()
    }
}
