package com.example

import com.example.comic_detection.ComicPanelDetector
import com.example.domain.model.FloatingMenuAction
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.RectBounds
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TextBlockCategory
import com.example.domain.model.TranslatedBlock
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSessionResult
import com.example.floating.FloatingControllerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicAndControllerUnitTest {

    private val detector = ComicPanelDetector()

    @Test
    fun `manga right-to-left reading order prioritizes rightmost bubble in top band`() {
        val leftBubble = OcrTextBlock(
            id = "left",
            text = "Second line",
            bounds = RectBounds(40f, 100f, 220f, 190f),
            category = TextBlockCategory.SPEECH_BUBBLE
        )
        val rightBubble = OcrTextBlock(
            id = "right",
            text = "First line!",
            bounds = RectBounds(620f, 110f, 820f, 200f),
            category = TextBlockCategory.SPEECH_BUBBLE
        )
        val lowerBubble = OcrTextBlock(
            id = "bottom",
            text = "Third line",
            bounds = RectBounds(500f, 620f, 740f, 700f),
            category = TextBlockCategory.SPEECH_BUBBLE
        )

        val ordered = detector.sortBlocksInPanel(
            listOf(leftBubble, lowerBubble, rightBubble),
            PanelReadingOrder.MANGA_RIGHT_TO_LEFT
        )

        assertEquals(listOf("right", "left", "bottom"), ordered.map { it.id })
    }

    @Test
    fun `webtoon top-to-bottom order sorts vertically`() {
        val b1 = OcrTextBlock("1", "Top", RectBounds(100f, 50f, 300f, 110f))
        val b2 = OcrTextBlock("2", "Middle", RectBounds(120f, 350f, 320f, 410f))
        val b3 = OcrTextBlock("3", "Bottom", RectBounds(110f, 800f, 310f, 870f))

        val ordered = detector.sortBlocksInPanel(listOf(b3, b1, b2), PanelReadingOrder.WEBTOON_TOP_TO_BOTTOM)
        assertEquals(listOf("1", "2", "3"), ordered.map { it.id })
    }

    @Test
    fun `adjacent bubble lines merge without mixing distant character dialogue`() {
        val line1 = OcrTextBlock("a", "Wait...", RectBounds(100f, 100f, 260f, 130f), category = TextBlockCategory.SPEECH_BUBBLE)
        val line2 = OcrTextBlock("b", "Who is there?", RectBounds(105f, 138f, 270f, 168f), category = TextBlockCategory.SPEECH_BUBBLE)
        val distantOtherChar = OcrTextBlock("c", "It's me.", RectBounds(620f, 120f, 800f, 160f), category = TextBlockCategory.SPEECH_BUBBLE)

        val grouped = detector.groupAdjacentBubbleBlocks(listOf(line1, line2, distantOtherChar))
        assertEquals(2, grouped.size)
        assertTrue(grouped[0].text.contains("Wait..."))
        assertTrue(grouped[0].text.contains("Who is there?"))
        assertEquals("It's me.", grouped[1].text)
    }

    @Test
    fun `floating controller cycles next and previous blocks cleanly`() {
        val controller = FloatingControllerState()
        val blocks = listOf(
            TranslatedBlock("1", OcrTextBlock("1", "Hello", RectBounds(0f, 0f, 100f, 40f)), "سلام"),
            TranslatedBlock("2", OcrTextBlock("2", "Run!", RectBounds(0f, 60f, 100f, 100f)), "بھاگو!"),
            TranslatedBlock("3", OcrTextBlock("3", "Stop", RectBounds(0f, 120f, 100f, 160f)), "رکو")
        )
        controller.update {
            it.copy(
                currentResult = TranslationSessionResult(
                    id = "s1",
                    timestamp = 1L,
                    mode = TranslationMode.MANGA_MANHWA,
                    sourceLanguage = SourceLanguage.ENGLISH,
                    providerUsed = "Gemini",
                    imageWidth = 1080,
                    imageHeight = 1920,
                    blocks = blocks
                )
            )
        }

        assertEquals(0, controller.uiState.value.selectedBlockIndex)
        controller.selectPreviousBlock()
        assertEquals(2, controller.uiState.value.selectedBlockIndex)
        controller.selectNextBlock()
        assertEquals(0, controller.uiState.value.selectedBlockIndex)
        controller.selectNextBlock()
        assertEquals(1, controller.uiState.value.selectedBlockIndex)
    }

    @Test
    fun `all 20 floating menu actions are registered`() {
        assertEquals(20, FloatingMenuAction.entries.size)
    }

    @Test
    fun `manhwa left-to-right order sorts top-to-bottom then left-to-right`() {
        val left = OcrTextBlock("L", "First", RectBounds(30f, 100f, 200f, 150f))
        val right = OcrTextBlock("R", "Second", RectBounds(520f, 105f, 700f, 155f))
        val ordered = com.example.comic_detection.ComicPanelDetector()
            .sortBlocksInPanel(listOf(right, left), PanelReadingOrder.MANHWA_LEFT_TO_RIGHT)
        assertEquals(listOf("L", "R"), ordered.map { it.id })
    }

    @Test
    fun `ocr deduplication selects Korean hangul block over overlapping latin noise`() {
        val engine = com.example.ocr.UniversalOcrEngine()
        val noise = OcrTextBlock("n", "??", RectBounds(100f, 100f, 300f, 180f), confidence = 0.7f)
        val hangul = OcrTextBlock("k", "안녕하세요", RectBounds(105f, 104f, 295f, 176f), confidence = 0.92f)
        val deduped = engine.deduplicateOverlappingBlocks(listOf(noise, hangul))
        assertEquals(1, deduped.size)
        assertEquals("k", deduped.first().id)
        engine.close()
    }

    @Test
    fun `source language resolves bcp47 tags and rect bounds intersections`() {
        assertEquals(SourceLanguage.KOREAN, SourceLanguage.fromBcp47("ko-KR"))
        assertEquals(SourceLanguage.JAPANESE, SourceLanguage.fromBcp47("ja"))
        assertEquals(SourceLanguage.CHINESE, SourceLanguage.fromBcp47("zh-Hans"))
        val a = RectBounds(10f, 10f, 100f, 100f)
        val b = RectBounds(50f, 50f, 150f, 150f)
        assertTrue(a.intersects(b))
        assertTrue(a.contains(25f, 25f))
    }
}
