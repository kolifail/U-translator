package com.example.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.domain.model.BubbleIconStyle
import com.example.domain.model.FloatingMenuAction
import com.example.domain.model.MenuLayoutStyle
import com.example.domain.model.OverlayLayoutStyle
import com.example.domain.model.OverlayTextAlignment
import com.example.domain.model.TranslatedBlock
import com.example.domain.model.UrduFontStyle
import com.example.floating.FloatingUiState
import com.example.screen_capture.ScreenCaptureManager
import kotlin.math.roundToInt

@Composable
fun urduFontFamily(style: UrduFontStyle): FontFamily = remember(style) {
    when (style) {
        UrduFontStyle.NASTALIQ -> FontFamily(Font(R.font.noto_nastaliq_urdu))
        UrduFontStyle.NASKH -> FontFamily(Font(R.font.noto_naskh_arabic))
    }
}

@Composable
fun FloatingBubbleContent(
    prefs: UserPreferences,
    uiState: FloatingUiState,
    onTapBubble: () -> Unit,
    onRestoreFromMinimized: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val bubbleCd = stringResource(R.string.cd_floating_bubble)
    val bubbleColor = Color(prefs.bubbleColorHex.toInt())

    if (uiState.isBubbleMinimized) {
        Surface(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(width = 34.dp, height = 64.dp)
                .alpha(prefs.bubbleOpacity)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() }
                    ) { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    }
                }
                .clickable(onClick = onRestoreFromMinimized)
                .semantics { contentDescription = bubbleCd }
                .testTag("floating_bubble_minimized"),
            shape = RoundedCornerShape(18.dp),
            color = bubbleColor,
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "اُ",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    val sizeDp = prefs.bubbleSizeDp.coerceIn(48f, 84f).dp
    Box(
        modifier = Modifier
            .size(sizeDp)
            .alpha(prefs.bubbleOpacity)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .clip(CircleShape)
            .clickable(onClick = onTapBubble)
            .semantics { contentDescription = bubbleCd }
            .testTag("floating_bubble"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            color = bubbleColor,
            shadowElevation = 10.dp,
            border = BorderStroke(
                width = if (uiState.isAutoTranslateActive && !uiState.isScanningPaused) 2.5.dp else 1.5.dp,
                color = if (uiState.isAutoTranslateActive && !uiState.isScanningPaused) {
                    Color(0xFFF59E0B)
                } else {
                    Color.White.copy(alpha = 0.8f)
                }
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (uiState.isCapturingOrTranslating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(sizeDp - 10.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    when (prefs.bubbleIconStyle) {
                        BubbleIconStyle.TRANSLATE_URDU -> Text(
                            text = "اُردو",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        BubbleIconStyle.SPEECH_SPARK -> Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                        BubbleIconStyle.COMIC_PANEL -> Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                        BubbleIconStyle.MINIMAL_ORB -> Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        if (uiState.isScanningPaused) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .border(1.dp, Color.White, CircleShape)
            )
        } else if (uiState.isAutoTranslateActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B))
                    .border(1.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
fun FloatingMenuDeckContent(
    prefs: UserPreferences,
    uiState: FloatingUiState,
    onAction: (FloatingMenuAction) -> Unit,
    onMinimize: () -> Unit,
    onCollapseMenu: () -> Unit,
    onDismissMessage: () -> Unit
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 290.dp, max = 350.dp)
            .heightIn(max = 500.dp)
            .testTag("floating_menu_deck"),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.96f),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        shadowElevation = 14.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "U-Translate Controls",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(prefs.sourceLanguage.displayName)
                            append(" → اردو")
                            if (prefs.mangaManhwaMode) append(" • Comic")
                            if (uiState.isAutoTranslateActive) append(" • Auto")
                            if (uiState.isScanningPaused) append(" • Paused")
                        },
                        color = Color(0xFF94A3B8),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row {
                    FilledTonalButton(
                        onClick = onMinimize,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Edge", fontSize = 11.sp)
                    }
                    IconButton(onClick = onCollapseMenu) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Collapse menu",
                            tint = Color(0xFFCBD5E1)
                        )
                    }
                }
            }

            if (uiState.errorMessage != null || uiState.statusBanner != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val isErr = uiState.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isErr) Color(0xFF7F1D1D) else Color(0xFF134E4A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismissMessage)
                ) {
                    Text(
                        text = uiState.errorMessage ?: uiState.statusBanner.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val actions = remember { FloatingMenuAction.entries }

            if (prefs.menuLayoutStyle == MenuLayoutStyle.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    items(actions, key = { it.name }) { action ->
                        val active = isActionHighlighted(action, prefs, uiState)
                        FloatingActionGridTile(
                            action = action,
                            isActive = active,
                            onClick = { onAction(action) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    items(actions, key = { it.name }) { action ->
                        val active = isActionHighlighted(action, prefs, uiState)
                        FloatingActionListRow(
                            action = action,
                            isActive = active,
                            onClick = { onAction(action) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingActionGridTile(
    action: FloatingMenuAction,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        action == FloatingMenuAction.CLOSE_FLOATING_MODE -> Color(0xFF7F1D1D)
        isActive -> Color(0xFF0D9488)
        else -> Color(0xFF1E293B)
    }
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("floating_action_${action.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) Color(0xFF5EEAD4) else Color(0xFF334155)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = iconForFloatingAction(action),
                contentDescription = action.label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = action.shortLabel,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FloatingActionListRow(
    action: FloatingMenuAction,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        action == FloatingMenuAction.CLOSE_FLOATING_MODE -> Color(0xFF7F1D1D)
        isActive -> Color(0xFF0D9488)
        else -> Color(0xFF1E293B)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("floating_action_${action.name.lowercase()}"),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = iconForFloatingAction(action),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = action.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

private fun isActionHighlighted(
    action: FloatingMenuAction,
    prefs: UserPreferences,
    uiState: FloatingUiState
): Boolean = when (action) {
    FloatingMenuAction.AUTO_TRANSLATE -> uiState.isAutoTranslateActive
    FloatingMenuAction.MANGA_MANHWA_MODE -> prefs.mangaManhwaMode
    FloatingMenuAction.SHOW_ORIGINAL_TEXT -> uiState.showOriginalOverlay
    FloatingMenuAction.HIDE_ORIGINAL_TEXT -> !uiState.showOriginalOverlay
    FloatingMenuAction.SHOW_TRANSLATION -> uiState.showTranslationOverlay
    FloatingMenuAction.HIDE_TRANSLATION -> !uiState.showTranslationOverlay
    FloatingMenuAction.PAUSE_SCANNING -> uiState.isScanningPaused
    FloatingMenuAction.RESUME_SCANNING -> !uiState.isScanningPaused
    else -> false
}

private fun iconForFloatingAction(action: FloatingMenuAction): ImageVector = when (action) {
    FloatingMenuAction.FULL_SCREEN_TRANSLATE -> Icons.Filled.Fullscreen
    FloatingMenuAction.QUICK_TRANSLATE -> Icons.Filled.Bolt
    FloatingMenuAction.SELECT_AREA -> Icons.Filled.CropFree
    FloatingMenuAction.AUTO_TRANSLATE -> Icons.Filled.Autorenew
    FloatingMenuAction.IMAGE_TRANSLATE -> Icons.Filled.Image
    FloatingMenuAction.MANGA_MANHWA_MODE -> Icons.AutoMirrored.Filled.MenuBook
    FloatingMenuAction.SHOW_ORIGINAL_TEXT -> Icons.Filled.Visibility
    FloatingMenuAction.HIDE_ORIGINAL_TEXT -> Icons.Filled.VisibilityOff
    FloatingMenuAction.SHOW_TRANSLATION -> Icons.Filled.Translate
    FloatingMenuAction.HIDE_TRANSLATION -> Icons.Filled.VisibilityOff
    FloatingMenuAction.COPY_TRANSLATION -> Icons.Filled.ContentCopy
    FloatingMenuAction.TEXT_TO_SPEECH -> Icons.AutoMirrored.Filled.VolumeUp
    FloatingMenuAction.REPEAT_SPEECH -> Icons.Filled.Replay
    FloatingMenuAction.PREVIOUS_DETECTED_TEXT -> Icons.AutoMirrored.Filled.NavigateBefore
    FloatingMenuAction.NEXT_DETECTED_TEXT -> Icons.AutoMirrored.Filled.NavigateNext
    FloatingMenuAction.TRANSLATION_HISTORY -> Icons.Filled.History
    FloatingMenuAction.PAUSE_SCANNING -> Icons.Filled.PauseCircle
    FloatingMenuAction.RESUME_SCANNING -> Icons.Filled.PlayCircle
    FloatingMenuAction.TRANSLATION_SETTINGS -> Icons.Filled.Settings
    FloatingMenuAction.CLOSE_FLOATING_MODE -> Icons.Filled.Close
}

@Composable
fun AreaSelectorOverlayContent(
    onConfirmArea: (ScreenCaptureManager.CropRect) -> Unit,
    onCancel: () -> Unit
) {
    var leftPct by remember { mutableFloatStateOf(0.12f) }
    var topPct by remember { mutableFloatStateOf(0.25f) }
    var rightPct by remember { mutableFloatStateOf(0.88f) }
    var bottomPct by remember { mutableFloatStateOf(0.58f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .testTag("area_selector_overlay")
    ) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val l = leftPct * size.width
            val t = topPct * size.height
            val r = rightPct * size.width
            val b = bottomPct * size.height
            drawRect(
                color = Color(0xFF0D9488).copy(alpha = 0.16f),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t)
            )
            drawRect(
                color = Color(0xFF5EEAD4),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                style = Stroke(width = 5f)
            )
        }

        // Top-left drag handle
        DragCornerHandle(
            xPx = leftPct * wPx,
            yPx = topPct * hPx,
            onDrag = { dx, dy ->
                leftPct = (leftPct + dx / wPx).coerceIn(0.03f, rightPct - 0.12f)
                topPct = (topPct + dy / hPx).coerceIn(0.06f, bottomPct - 0.08f)
            }
        )
        // Bottom-right drag handle
        DragCornerHandle(
            xPx = rightPct * wPx,
            yPx = bottomPct * hPx,
            onDrag = { dx, dy ->
                rightPct = (rightPct + dx / wPx).coerceIn(leftPct + 0.12f, 0.97f)
                bottomPct = (bottomPct + dy / hPx).coerceIn(topPct + 0.08f, 0.92f)
            }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF334155))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onCancel) {
                    Text("Cancel", color = Color.White)
                }
                Button(
                    onClick = {
                        onConfirmArea(
                            ScreenCaptureManager.CropRect(leftPct, topPct, rightPct, bottomPct)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488))
                ) {
                    Text("Translate Area")
                }
            }
        }
    }
}

@Composable
private fun DragCornerHandle(
    xPx: Float,
    yPx: Float,
    onDrag: (Float, Float) -> Unit
) {
    Box(
        modifier = Modifier
            .offset { IntOffset((xPx - 24.dp.toPx()).roundToInt(), (yPx - 24.dp.toPx()).roundToInt()) }
            .size(48.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFFF59E0B))
                .border(2.dp, Color.White, CircleShape)
        )
    }
}

@Composable
fun TranslationOverlayContent(
    prefs: UserPreferences,
    uiState: FloatingUiState,
    onSelectBlock: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCopyActive: () -> Unit,
    onSpeakActive: () -> Unit,
    onToggleOriginal: () -> Unit,
    onHideOverlays: () -> Unit
) {
    val result = uiState.currentResult ?: return
    val blocks = result.blocks
    val showAny = uiState.showTranslationOverlay || uiState.showOriginalOverlay
    if (!showAny || blocks.isEmpty()) return

    val urduFont = urduFontFamily(prefs.urduFontStyle)
    val bgColor = Color(prefs.overlayBgColorHex.toInt()).copy(alpha = prefs.overlayBgOpacity)
    val textColor = Color(prefs.overlayTextColorHex.toInt())
    val layoutStyle = if (prefs.mangaManhwaMode) prefs.comicOverlayStyle else prefs.overlayLayoutStyle

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("translation_overlay_root")
    ) {
        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val imgW = result.imageWidth.toFloat().coerceAtLeast(1f)
        val imgH = result.imageHeight.toFloat().coerceAtLeast(1f)
        val scaleX = containerW / imgW
        val scaleY = containerH / imgH

        blocks.forEachIndexed { index, block ->
            val isSelected = index == uiState.selectedBlockIndex
            val rawX = (block.sourceBlock.bounds.left * scaleX).roundToInt()
            val rawY = (block.sourceBlock.bounds.top * scaleY).roundToInt()
            val targetWidthDp = with(density) {
                (block.sourceBlock.bounds.width * scaleX)
                    .coerceIn(130.dp.toPx(), (containerW * 0.82f))
                    .toDp()
            }
            val safeX = rawX.coerceIn(8, (containerW - 220f).roundToInt().coerceAtLeast(16))
            val safeY = rawY.coerceIn(24, (containerH - 220f).roundToInt().coerceAtLeast(48))

            OverlayBlockCard(
                block = block,
                isSelected = isSelected,
                layoutStyle = layoutStyle,
                prefs = prefs,
                urduFont = urduFont,
                bgColor = bgColor,
                textColor = textColor,
                showOriginal = uiState.showOriginalOverlay,
                showTranslation = uiState.showTranslationOverlay,
                modifier = Modifier
                    .offset { IntOffset(safeX, safeY) }
                    .widthIn(min = 120.dp, max = targetWidthDp.coerceAtLeast(180.dp))
                    .clickable { onSelectBlock(index) }
            )
        }

        // Compact floating dialogue navigator bar at bottom
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .testTag("overlay_navigator_bar"),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0F172A).copy(alpha = 0.94f),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous", tint = Color.White)
                }
                Text(
                    text = "${uiState.selectedBlockIndex + 1}/${blocks.size}",
                    color = Color(0xFF5EEAD4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next", tint = Color.White)
                }
                IconButton(onClick = onSpeakActive) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak Urdu", tint = Color.White)
                }
                IconButton(onClick = onCopyActive) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Urdu", tint = Color.White)
                }
                IconButton(onClick = onToggleOriginal) {
                    Icon(
                        imageVector = if (uiState.showOriginalOverlay) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "Toggle Original",
                        tint = Color(0xFFF59E0B)
                    )
                }
                IconButton(onClick = onHideOverlays) {
                    Icon(Icons.Filled.Close, contentDescription = "Hide Overlays", tint = Color(0xFFF87171))
                }
            }
        }
    }
}

@Composable
private fun OverlayBlockCard(
    block: TranslatedBlock,
    isSelected: Boolean,
    layoutStyle: OverlayLayoutStyle,
    prefs: UserPreferences,
    urduFont: FontFamily,
    bgColor: Color,
    textColor: Color,
    showOriginal: Boolean,
    showTranslation: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = when (layoutStyle) {
        OverlayLayoutStyle.SPEECH_BUBBLE -> RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = 20.dp,
            bottomEnd = 4.dp
        )
        OverlayLayoutStyle.CARD -> RoundedCornerShape(14.dp)
        OverlayLayoutStyle.MINIMAL_BANNER -> RoundedCornerShape(8.dp)
    }

    val effectiveBg = if (layoutStyle == OverlayLayoutStyle.SPEECH_BUBBLE && block.isSpeechBubble) {
        bgColor.copy(alpha = (prefs.overlayBgOpacity + 0.08f).coerceAtMost(1f))
    } else {
        bgColor
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = effectiveBg,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.25f)
        ),
        shadowElevation = if (isSelected) 8.dp else 3.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            if (showOriginal) {
                Text(
                    text = block.sourceBlock.text,
                    color = textColor.copy(alpha = 0.72f),
                    fontSize = (prefs.overlayTextSizeSp - 3f).coerceAtLeast(10f).sp,
                    lineHeight = (prefs.overlayTextSizeSp + 1f).sp
                )
                if (showTranslation) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
            if (showTranslation) {
                val align = when (prefs.overlayTextAlignment) {
                    OverlayTextAlignment.RIGHT -> TextAlign.Right
                    OverlayTextAlignment.CENTER -> TextAlign.Center
                    OverlayTextAlignment.JUSTIFY -> TextAlign.Justify
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = block.translatedUrdu,
                        color = textColor,
                        fontFamily = urduFont,
                        fontSize = prefs.overlayTextSizeSp.sp,
                        lineHeight = (prefs.overlayTextSizeSp * 1.65f).sp,
                        textAlign = align,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
