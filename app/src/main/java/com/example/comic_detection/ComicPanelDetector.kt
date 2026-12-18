package com.example.comic_detection

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.model.ComicPanel
import com.example.domain.model.OcrTextBlock
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.RectBounds
import com.example.domain.model.TextBlockCategory
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Computer-vision comic panel, speech-bubble, and reading-order analyzer.
 * Uses pure Bitmap luminance/variance scanning and spatial clustering so it runs
 * across all Android ABIs with low memory overhead and zero native-library crashes.
 */
class ComicPanelDetector {

    fun processComicBlocks(
        bitmap: Bitmap?,
        rawBlocks: List<OcrTextBlock>,
        readingOrder: PanelReadingOrder,
        detectBubbles: Boolean,
        groupDialogue: Boolean
    ): List<OcrTextBlock> {
        if (rawBlocks.isEmpty()) return emptyList()

        val taggedBlocks = if (bitmap != null && detectBubbles) {
            rawBlocks.map { block ->
                val inBubble = isInsideBrightBubble(bitmap, block.bounds)
                if (inBubble) {
                    block.copy(category = TextBlockCategory.SPEECH_BUBBLE)
                } else {
                    block
                }
            }
        } else {
            rawBlocks
        }

        val grouped = if (groupDialogue) {
            groupAdjacentBubbleBlocks(taggedBlocks)
        } else {
            taggedBlocks
        }

        val panels = if (bitmap != null) {
            detectHorizontalPanels(bitmap, grouped)
        } else {
            listOf(
                ComicPanel(
                    panelIndex = 0,
                    bounds = RectBounds(0f, 0f, 1080f, 2400f),
                    blocks = grouped
                )
            )
        }

        val ordered = mutableListOf<OcrTextBlock>()
        var globalIndex = 0
        panels.forEach { panel ->
            val sortedPanelBlocks = sortBlocksInPanel(panel.blocks, readingOrder)
            sortedPanelBlocks.forEach { block ->
                ordered.add(block.copy(readingOrderIndex = globalIndex++))
            }
        }
        return ordered
    }

    /**
     * Checks pixel luminance along a thin perimeter halo around the text block.
     * Speech bubbles typically exhibit uniform high luminance (> 215) in the interior ring.
     */
    fun isInsideBrightBubble(bitmap: Bitmap, bounds: RectBounds): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 4 || h <= 4) return false

        val pad = 6
        val samplePoints = listOf(
            (bounds.left.toInt() - pad).coerceIn(0, w - 1) to bounds.centerY.toInt().coerceIn(0, h - 1),
            (bounds.right.toInt() + pad).coerceIn(0, w - 1) to bounds.centerY.toInt().coerceIn(0, h - 1),
            bounds.centerX.toInt().coerceIn(0, w - 1) to (bounds.top.toInt() - pad).coerceIn(0, h - 1),
            bounds.centerX.toInt().coerceIn(0, w - 1) to (bounds.bottom.toInt() + pad).coerceIn(0, h - 1)
        )

        var brightCount = 0
        for ((x, y) in samplePoints) {
            val pixel = bitmap.getPixel(x, y)
            val luma = (0.299 * Color.red(pixel) +
                0.587 * Color.green(pixel) +
                0.114 * Color.blue(pixel))
            if (luma >= 205.0) brightCount++
        }
        return brightCount >= 3
    }

    /**
     * Groups closely stacked lines inside the same speech bubble without merging
     * distant dialogue belonging to different characters.
     */
    fun groupAdjacentBubbleBlocks(blocks: List<OcrTextBlock>): List<OcrTextBlock> {
        if (blocks.size <= 1) return blocks
        val remaining = blocks.toMutableList()
        val grouped = mutableListOf<OcrTextBlock>()

        while (remaining.isNotEmpty()) {
            var current = remaining.removeAt(0)
            var mergedAny = true
            while (mergedAny) {
                mergedAny = false
                val iter = remaining.iterator()
                while (iter.hasNext()) {
                    val other = iter.next()
                    if (shouldMergeAsSameBubble(current, other)) {
                        current = mergeTwoBlocks(current, other)
                        iter.remove()
                        mergedAny = true
                    }
                }
            }
            grouped.add(current)
        }
        return grouped
    }

    private fun shouldMergeAsSameBubble(a: OcrTextBlock, b: OcrTextBlock): Boolean {
        val avgHeight = max(18f, min(a.bounds.height, b.bounds.height))
        val horizontalOverlap = min(a.bounds.right, b.bounds.right) - max(a.bounds.left, b.bounds.left)
        val minWidth = min(a.bounds.width, b.bounds.width).coerceAtLeast(1f)
        val centerDx = abs(a.bounds.centerX - b.bounds.centerX)
        val verticalGap = max(a.bounds.top, b.bounds.top) - min(a.bounds.bottom, b.bounds.bottom)

        val horizontallyAligned = horizontalOverlap > minWidth * 0.25f || centerDx < avgHeight * 1.4f
        val closeVertically = verticalGap in -avgHeight * 0.4f..avgHeight * 0.75f
        return horizontallyAligned && closeVertically &&
            a.category == b.category &&
            (a.text.length + b.text.length) < 220
    }

    private fun mergeTwoBlocks(a: OcrTextBlock, b: OcrTextBlock): OcrTextBlock {
        val firstFirst = a.bounds.top <= b.bounds.top
        val topBlock = if (firstFirst) a else b
        val bottomBlock = if (firstFirst) b else a
        return topBlock.copy(
            text = "${topBlock.text}\n${bottomBlock.text}",
            lines = topBlock.lines + bottomBlock.lines,
            bounds = RectBounds(
                left = min(a.bounds.left, b.bounds.left),
                top = min(a.bounds.top, b.bounds.top),
                right = max(a.bounds.right, b.bounds.right),
                bottom = max(a.bounds.bottom, b.bounds.bottom)
            ),
            confidence = (a.confidence + b.confidence) / 2f
        )
    }

    /**
     * Scans vertical strips for uniform panel gutters (white or dark horizontal bands)
     * to partition WEBTOON/Manga panels before sorting dialogue inside each panel.
     */
    fun detectHorizontalPanels(
        bitmap: Bitmap,
        blocks: List<OcrTextBlock>
    ): List<ComicPanel> {
        val width = bitmap.width
        val height = bitmap.height
        if (width < 20 || height < 40) {
            return listOf(ComicPanel(0, RectBounds(0f, 0f, width.toFloat(), height.toFloat()), blocks))
        }

        val stepX = max(8, width / 24)
        val stepY = max(6, height / 160)
        val gutterRows = mutableListOf<Int>()

        for (y in 0 until height step stepY) {
            var firstLuma = -1.0
            var isUniform = true
            for (x in stepX until width - stepX step stepX) {
                val p = bitmap.getPixel(x, y)
                val luma = 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
                if (firstLuma < 0) {
                    firstLuma = luma
                } else if (abs(luma - firstLuma) > 12.0) {
                    isUniform = false
                    break
                }
            }
            if (isUniform && (firstLuma > 240.0 || firstLuma < 20.0)) {
                gutterRows.add(y)
            }
        }

        val splitYs = mutableListOf(0f)
        var lastSplit = 0
        for (row in gutterRows) {
            if (row - lastSplit > height / 6) {
                splitYs.add(row.toFloat())
                lastSplit = row
            }
        }
        splitYs.add(height.toFloat())

        val panels = mutableListOf<ComicPanel>()
        for (i in 0 until splitYs.size - 1) {
            val top = splitYs[i]
            val bottom = splitYs[i + 1]
            val panelBounds = RectBounds(0f, top, width.toFloat(), bottom)
            val panelBlocks = blocks.filter { it.bounds.centerY in top..bottom }
            if (panelBlocks.isNotEmpty()) {
                panels.add(ComicPanel(i, panelBounds, panelBlocks))
            }
        }

        return if (panels.isEmpty()) {
            listOf(ComicPanel(0, RectBounds(0f, 0f, width.toFloat(), height.toFloat()), blocks))
        } else {
            panels
        }
    }

    fun sortBlocksInPanel(
        blocks: List<OcrTextBlock>,
        order: PanelReadingOrder
    ): List<OcrTextBlock> {
        return when (order) {
            PanelReadingOrder.WEBTOON_TOP_TO_BOTTOM -> {
                blocks.sortedWith(
                    compareBy<OcrTextBlock> { (it.bounds.top / 40f).toInt() }
                        .thenBy { it.bounds.left }
                )
            }
            PanelReadingOrder.MANGA_RIGHT_TO_LEFT -> {
                // Traditional Japanese Manga: top-to-bottom bands, right-to-left within band
                blocks.sortedWith(
                    compareBy<OcrTextBlock> { (it.bounds.top / 90f).toInt() }
                        .thenByDescending { it.bounds.right }
                )
            }
            PanelReadingOrder.MANHWA_LEFT_TO_RIGHT -> {
                blocks.sortedWith(
                    compareBy<OcrTextBlock> { (it.bounds.top / 80f).toInt() }
                        .thenBy { it.bounds.left }
                )
            }
        }
    }
}
