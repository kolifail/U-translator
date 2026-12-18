package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.domain.model.BubbleIconStyle
import com.example.domain.model.MenuLayoutStyle
import com.example.domain.model.OfflineModelStatus
import com.example.domain.model.OverlayLayoutStyle
import com.example.domain.model.OverlayTextAlignment
import com.example.domain.model.PanelReadingOrder
import com.example.domain.model.SourceLanguage
import com.example.domain.model.TranslationProviderType
import com.example.domain.model.UrduFontStyle
import com.example.overlay.urduFontFamily
import com.example.ui.UTranslateViewModel

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    offlineModelStatus: OfflineModelStatus,
    isOnline: Boolean,
    isUrduTtsAvailable: Boolean,
    ttsStatusMessage: String,
    viewModel: UTranslateViewModel,
    onOpenPermissions: () -> Unit,
    onOpenTtsSettings: () -> Unit
) {
    val urduFont = urduFontFamily(prefs.urduFontStyle)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "U-Translate Settings",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Customize floating bubble controls, Standard Urdu overlay styling, comic panel reading order, and offline models.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Translation & Provider Settings
        item {
            SettingsGroupCard("Translation & Language Engine") {
                Text("Source Language", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SourceLanguage.entries) { lang ->
                        FilterChip(
                            selected = prefs.sourceLanguage == lang,
                            onClick = { viewModel.updateSourceLanguage(lang) },
                            label = { Text(lang.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Auto-Detect Source Script",
                    subtitle = "Identifies English, Korean, Japanese, Chinese automatically",
                    checked = prefs.autoDetectLanguage,
                    onCheckedChange = viewModel::updateAutoDetectLanguage
                )
                SettingToggleRow(
                    title = "Preserve Names & Terms",
                    subtitle = "Keeps character names, honorifics & numbers accurate in Urdu",
                    checked = prefs.preserveNamesAndTerms,
                    onCheckedChange = viewModel::updatePreserveNames
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text("Translation Provider (${if (isOnline) "Online" else "Offline"})", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                TranslationProviderType.entries.forEach { provider ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (prefs.providerType == provider) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (prefs.providerType == provider) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.updateProviderType(provider) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(provider.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                provider.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Auto Translate Scan Interval: ${prefs.autoTranslateIntervalSec}s",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = prefs.autoTranslateIntervalSec.toFloat(),
                    onValueChange = { viewModel.updateAutoIntervalSec(it.toInt()) },
                    valueRange = 2f..15f,
                    steps = 12
                )

                // Offline ML Kit Model Status & Downloader
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Offline Urdu Model (${offlineModelStatus.sourceLanguage.displayName} → Urdu)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = when {
                                offlineModelStatus.isDownloading -> "Downloading ML Kit offline language models..."
                                offlineModelStatus.isPairReady -> "Downloaded and ready for offline Urdu translation."
                                offlineModelStatus.errorMessage != null -> offlineModelStatus.errorMessage
                                else -> "Not downloaded (~30MB). Gemini Cloud AI is used when online."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { viewModel.downloadOfflineModel(prefs.sourceLanguage) },
                            enabled = !offlineModelStatus.isDownloading && !offlineModelStatus.isPairReady,
                            modifier = Modifier.testTag("download_offline_model_button")
                        ) {
                            if (offlineModelStatus.isDownloading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Downloading...")
                            } else {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (offlineModelStatus.isPairReady) "Offline Model Ready" else "Download Offline Urdu Model")
                            }
                        }
                    }
                }
            }
        }

        // 2. Floating Bubble Settings
        item {
            SettingsGroupCard("Floating Bubble Controls") {
                Text("Bubble Size: ${prefs.bubbleSizeDp.toInt()} dp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.bubbleSizeDp,
                    onValueChange = viewModel::updateBubbleSize,
                    valueRange = 48f..84f
                )

                Text("Bubble Opacity: ${(prefs.bubbleOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.bubbleOpacity,
                    onValueChange = viewModel::updateBubbleOpacity,
                    valueRange = 0.35f..1f
                )

                Text("Bubble Color", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                val bubblePalette = listOf(0xFF0D9488L, 0xFF2563EBL, 0xFFD97706L, 0xFF7C3AEDL, 0xFFDC2626L, 0xFF1E293BL)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    bubblePalette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(
                                    width = if (prefs.bubbleColorHex == hex) 3.dp else 1.dp,
                                    color = if (prefs.bubbleColorHex == hex) Color.White else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { viewModel.updateBubbleColor(hex) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Bubble Icon", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BubbleIconStyle.entries) { style ->
                        FilterChip(
                            selected = prefs.bubbleIconStyle == style,
                            onClick = { viewModel.updateBubbleIcon(style) },
                            label = { Text(style.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Floating Menu Layout", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuLayoutStyle.entries.forEach { layout ->
                        FilterChip(
                            selected = prefs.menuLayoutStyle == layout,
                            onClick = { viewModel.updateMenuLayout(layout) },
                            label = { Text(layout.label) }
                        )
                    }
                }

                SettingToggleRow(
                    title = "Edge Snapping",
                    subtitle = "Snap bubble neatly to left or right screen edge after dragging",
                    checked = prefs.bubbleEdgeSnap,
                    onCheckedChange = viewModel::updateBubbleEdgeSnap
                )
            }
        }

        // 3. Overlay & Urdu Typography Settings (with Live Preview)
        item {
            SettingsGroupCard("Urdu Overlay & Typography") {
                // Live Urdu Preview Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(prefs.overlayBgColorHex.toInt()).copy(alpha = prefs.overlayBgOpacity),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (prefs.showOriginalText) {
                            Text(
                                text = "Preview: \"Don't move! Let's read this panel together.\"",
                                color = Color(prefs.overlayTextColorHex.toInt()).copy(alpha = 0.72f),
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        if (prefs.showTranslatedText) {
                            val align = when (prefs.overlayTextAlignment) {
                                OverlayTextAlignment.RIGHT -> TextAlign.Right
                                OverlayTextAlignment.CENTER -> TextAlign.Center
                                OverlayTextAlignment.JUSTIFY -> TextAlign.Justify
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = "پیش نظارہ: ہلیے مت! آئیں یہ پینل مل کر پڑھتے ہیں۔",
                                    color = Color(prefs.overlayTextColorHex.toInt()),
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

                Spacer(modifier = Modifier.height(10.dp))
                Text("Urdu Script Font", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UrduFontStyle.entries.forEach { font ->
                        FilterChip(
                            selected = prefs.urduFontStyle == font,
                            onClick = { viewModel.updateUrduFont(font) },
                            label = { Text(font.label) }
                        )
                    }
                }

                Text("Urdu Font Size: ${prefs.overlayTextSizeSp.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.overlayTextSizeSp,
                    onValueChange = viewModel::updateOverlayTextSize,
                    valueRange = 12f..24f
                )

                Text("Overlay Background Opacity: ${(prefs.overlayBgOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.overlayBgOpacity,
                    onValueChange = viewModel::updateOverlayBgOpacity,
                    valueRange = 0.35f..1f
                )

                Text("Overlay Background & Text Theme", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.updateOverlayBgColor(0xFF0F172AL)
                        viewModel.updateOverlayTextColor(0xFFF8FAFCL)
                    }) { Text("Obsidian") }
                    OutlinedButton(onClick = {
                        viewModel.updateOverlayBgColor(0xFFFFFFFFL)
                        viewModel.updateOverlayTextColor(0xFF0F172AL)
                    }) { Text("Comic White") }
                    OutlinedButton(onClick = {
                        viewModel.updateOverlayBgColor(0xFFFEF3C7L)
                        viewModel.updateOverlayTextColor(0xFF451A03L)
                    }) { Text("Warm Paper") }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Text Alignment", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OverlayTextAlignment.entries) { align ->
                        FilterChip(
                            selected = prefs.overlayTextAlignment == align,
                            onClick = { viewModel.updateOverlayTextAlignment(align) },
                            label = { Text(align.label) }
                        )
                    }
                }

                Text("Standard Overlay Layout", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OverlayLayoutStyle.entries) { layout ->
                        FilterChip(
                            selected = prefs.overlayLayoutStyle == layout,
                            onClick = { viewModel.updateOverlayLayoutStyle(layout) },
                            label = { Text(layout.label) }
                        )
                    }
                }

                SettingToggleRow(
                    title = "Show Original Text in Overlays",
                    subtitle = "Display extracted source text above Urdu translation",
                    checked = prefs.showOriginalText,
                    onCheckedChange = viewModel::updateShowOriginalText
                )
                SettingToggleRow(
                    title = "Show Urdu Translation",
                    subtitle = "Display RTL Urdu cards over detected blocks",
                    checked = prefs.showTranslatedText,
                    onCheckedChange = viewModel::updateShowTranslatedText
                )
            }
        }

        // 4. Manga / Manhwa / WEBTOON Mode Settings
        item {
            SettingsGroupCard("Manga, Manhwa & WEBTOON Mode") {
                SettingToggleRow(
                    title = "Enable Comic Mode",
                    subtitle = "Dedicated speech-bubble detection and panel reading order",
                    checked = prefs.mangaManhwaMode,
                    onCheckedChange = viewModel::updateMangaManhwaMode
                )
                SettingToggleRow(
                    title = "Speech Bubble Detection",
                    subtitle = "Distinguish white/bright comic dialogue bubbles from narration",
                    checked = prefs.speechBubbleDetection,
                    onCheckedChange = viewModel::updateSpeechBubbleDetection
                )
                SettingToggleRow(
                    title = "Smart Dialogue Grouping",
                    subtitle = "Merge multi-line speech inside one bubble without mixing characters",
                    checked = prefs.dialogueGrouping,
                    onCheckedChange = viewModel::updateDialogueGrouping
                )

                Spacer(modifier = Modifier.height(6.dp))
                Text("Panel Reading Order", style = MaterialTheme.typography.labelLarge)
                PanelReadingOrder.entries.forEach { order ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (prefs.panelReadingOrder == order) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.updatePanelReadingOrder(order) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(order.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                order.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Comic Overlay Style", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OverlayLayoutStyle.entries) { style ->
                        FilterChip(
                            selected = prefs.comicOverlayStyle == style,
                            onClick = { viewModel.updateComicOverlayStyle(style) },
                            label = { Text(style.label) }
                        )
                    }
                }
            }
        }

        // 5. Text-to-Speech & Permissions
        item {
            SettingsGroupCard("Urdu Text-to-Speech & Permissions") {
                Text(
                    text = "Urdu Voice Status: ${if (isUrduTtsAvailable) "Available" else "Missing Urdu Voice Pack"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isUrduTtsAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Text(
                    text = ttsStatusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Speech Rate: ${String.format("%.2fx", prefs.ttsSpeechRate)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.ttsSpeechRate,
                    onValueChange = viewModel::updateTtsRate,
                    valueRange = 0.5f..1.8f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onOpenTtsSettings) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("System TTS Settings")
                    }
                    OutlinedButton(onClick = onOpenPermissions) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Permissions Guide")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
