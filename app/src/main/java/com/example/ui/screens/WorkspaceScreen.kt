package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.domain.model.SourceLanguage
import com.example.overlay.urduFontFamily
import com.example.tts.TtsPlaybackState
import com.example.ui.ImageTranslateState
import com.example.ui.ManualTranslateState
import kotlin.math.roundToInt

@Composable
fun WorkspaceScreen(
    initialTab: Int = 0,
    prefs: UserPreferences,
    manualState: ManualTranslateState,
    imageState: ImageTranslateState,
    ttsState: TtsPlaybackState,
    isUrduTtsAvailable: Boolean,
    ttsStatusMessage: String,
    onTranslateManual: (String, SourceLanguage) -> Unit,
    onImagePicked: (android.net.Uri) -> Unit,
    onSelectImageBlock: (Int) -> Unit,
    onStepImageBlock: (Int) -> Unit,
    onToggleImageOriginal: () -> Unit,
    onToggleImageTranslation: () -> Unit,
    onCopyUrdu: (String) -> Unit,
    onSpeakUrdu: (String) -> Unit,
    onRepeatSpeech: () -> Unit,
    onStopSpeech: () -> Unit
) {
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("workspace_screen")
    ) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Image & Comic OCR") },
                modifier = Modifier.testTag("tab_image_translator")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Manual Urdu") },
                modifier = Modifier.testTag("tab_manual_translator")
            )
        }

        when (selectedTab) {
            0 -> ImageTranslatorPane(
                prefs = prefs,
                imageState = imageState,
                ttsState = ttsState,
                onImagePicked = onImagePicked,
                onSelectImageBlock = onSelectImageBlock,
                onStepImageBlock = onStepImageBlock,
                onToggleImageOriginal = onToggleImageOriginal,
                onToggleImageTranslation = onToggleImageTranslation,
                onCopyUrdu = onCopyUrdu,
                onSpeakUrdu = onSpeakUrdu
            )
            else -> ManualTranslatorPane(
                prefs = prefs,
                manualState = manualState,
                ttsState = ttsState,
                isUrduTtsAvailable = isUrduTtsAvailable,
                ttsStatusMessage = ttsStatusMessage,
                onTranslateManual = onTranslateManual,
                onCopyUrdu = onCopyUrdu,
                onSpeakUrdu = onSpeakUrdu,
                onRepeatSpeech = onRepeatSpeech,
                onStopSpeech = onStopSpeech
            )
        }
    }
}

@Composable
private fun ImageTranslatorPane(
    prefs: UserPreferences,
    imageState: ImageTranslateState,
    ttsState: TtsPlaybackState,
    onImagePicked: (android.net.Uri) -> Unit,
    onSelectImageBlock: (Int) -> Unit,
    onStepImageBlock: (Int) -> Unit,
    onToggleImageOriginal: () -> Unit,
    onToggleImageTranslation: () -> Unit,
    onCopyUrdu: (String) -> Unit,
    onSpeakUrdu: (String) -> Unit
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onImagePicked) }
    )
    val urduFont = urduFontFamily(prefs.urduFontStyle)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Screenshot, Manga, Manhwa & WEBTOON Image Translator",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uses Android's zero-permission Photo Picker. Ideal when apps like WEBTOON protect live screen capture via FLAG_SECURE, or for translating saved comic panels.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("pick_image_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Image / Comic Screenshot")
                    }
                }
            }
        }

        when (imageState) {
            ImageTranslateState.Idle -> Unit
            ImageTranslateState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Running multi-script OCR & Urdu translation...")
                        }
                    }
                }
            }
            is ImageTranslateState.Error -> {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = imageState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is ImageTranslateState.Success -> {
                val session = imageState.result
                val active = session.blocks.getOrNull(imageState.selectedIndex)

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${session.blocks.size} regions • ${session.providerUsed}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row {
                            FilterChip(
                                selected = imageState.showOriginal,
                                onClick = onToggleImageOriginal,
                                label = { Text("Original") },
                                leadingIcon = {
                                    Icon(
                                        if (imageState.showOriginal) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            FilterChip(
                                selected = imageState.showTranslation,
                                onClick = onToggleImageTranslation,
                                label = { Text("Urdu") }
                            )
                        }
                    }
                }

                // Visual Overlay Preview over Original Image (Non-destructive!)
                item {
                    val bmp = imageState.bitmap
                    val aspect = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)).coerceIn(0.15f, 2.5f)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                    ) {
                        val density = LocalDensity.current
                        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                        val scaleX = boxW / bmp.width.toFloat().coerceAtLeast(1f)
                        val scaleY = boxH / bmp.height.toFloat().coerceAtLeast(1f)

                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Imported comic or screenshot",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (imageState.showTranslation || imageState.showOriginal) {
                            session.blocks.forEachIndexed { idx, block ->
                                val isSelected = idx == imageState.selectedIndex
                                val x = (block.sourceBlock.bounds.left * scaleX).roundToInt()
                                    .coerceIn(4, (boxW - 150f).roundToInt().coerceAtLeast(8))
                                val y = (block.sourceBlock.bounds.top * scaleY).roundToInt()
                                    .coerceIn(4, (boxH - 80f).roundToInt().coerceAtLeast(8))
                                Surface(
                                    modifier = Modifier
                                        .offset { IntOffset(x, y) }
                                        .widthIn(min = 90.dp, max = 210.dp)
                                        .clickable { onSelectImageBlock(idx) },
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 16.dp,
                                        bottomEnd = if (block.isSpeechBubble) 4.dp else 16.dp
                                    ),
                                    color = Color(prefs.overlayBgColorHex.toInt()).copy(alpha = prefs.overlayBgOpacity),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.35f)
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                        if (imageState.showOriginal) {
                                            Text(
                                                text = block.sourceBlock.text,
                                                color = Color(prefs.overlayTextColorHex.toInt()).copy(alpha = 0.72f),
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp
                                            )
                                        }
                                        if (imageState.showTranslation) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Text(
                                                    text = block.translatedUrdu,
                                                    color = Color(prefs.overlayTextColorHex.toInt()),
                                                    fontFamily = urduFont,
                                                    fontSize = prefs.overlayTextSizeSp.sp,
                                                    lineHeight = (prefs.overlayTextSizeSp * 1.55f).sp,
                                                    textAlign = TextAlign.Right,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Dialogue-by-dialogue navigation bar
                if (active != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Dialogue ${imageState.selectedIndex + 1} of ${session.blocks.size} (${active.sourceBlock.category.label})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Row {
                                        IconButton(onClick = { onStepImageBlock(-1) }) {
                                            Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous block")
                                        }
                                        IconButton(onClick = { onStepImageBlock(1) }) {
                                            Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next block")
                                        }
                                        IconButton(onClick = { onSpeakUrdu(active.translatedUrdu) }) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak Urdu")
                                        }
                                        IconButton(onClick = { onCopyUrdu(active.translatedUrdu) }) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Urdu")
                                        }
                                    }
                                }
                                Text(
                                    text = active.sourceBlock.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = active.translatedUrdu,
                                        fontFamily = urduFont,
                                        fontSize = 19.sp,
                                        lineHeight = 32.sp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (ttsState is TtsPlaybackState.Unavailable || ttsState is TtsPlaybackState.Error) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val msg = when (ttsState) {
                                        is TtsPlaybackState.Unavailable -> ttsState.reason
                                        is TtsPlaybackState.Error -> ttsState.message
                                    }
                                    Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualTranslatorPane(
    prefs: UserPreferences,
    manualState: ManualTranslateState,
    ttsState: TtsPlaybackState,
    isUrduTtsAvailable: Boolean,
    ttsStatusMessage: String,
    onTranslateManual: (String, SourceLanguage) -> Unit,
    onCopyUrdu: (String) -> Unit,
    onSpeakUrdu: (String) -> Unit,
    onRepeatSpeech: () -> Unit,
    onStopSpeech: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var chosenLang by rememberSaveable(prefs.sourceLanguage) { mutableStateOf(prefs.sourceLanguage) }
    val urduFont = urduFontFamily(prefs.urduFontStyle)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Source Language",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SourceLanguage.entries) { lang ->
                    FilterChip(
                        selected = chosenLang == lang,
                        onClick = { chosenLang = lang },
                        label = { Text(lang.displayName) }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Paste or type text (English, Korean, Japanese, Chinese, Arabic...)") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_input_field")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onTranslateManual(inputText, chosenLang) },
                    enabled = inputText.isNotBlank() && manualState !is ManualTranslateState.Loading,
                    modifier = Modifier.testTag("manual_translate_button")
                ) {
                    Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Translate to Urdu")
                }
                if (inputText.isNotEmpty()) {
                    OutlinedButton(onClick = { inputText = "" }) {
                        Text("Clear")
                    }
                }
            }
        }

        when (manualState) {
            ManualTranslateState.Idle -> Unit
            ManualTranslateState.Loading -> {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Translating to Standard Urdu (اردو)...")
                    }
                }
            }
            is ManualTranslateState.Error -> {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = manualState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is ManualTranslateState.Success -> {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("manual_urdu_result_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Standard Urdu (اردو) • ${manualState.providerUsed}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    IconButton(onClick = { onCopyUrdu(manualState.urduText) }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Urdu")
                                    }
                                    IconButton(onClick = { onSpeakUrdu(manualState.urduText) }) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak Urdu")
                                    }
                                    IconButton(onClick = onRepeatSpeech) {
                                        Icon(Icons.Filled.Replay, contentDescription = "Repeat speech")
                                    }
                                    if (ttsState is TtsPlaybackState.Speaking) {
                                        IconButton(onClick = onStopSpeech) {
                                            Icon(Icons.Filled.Stop, contentDescription = "Stop speech")
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = manualState.urduText,
                                    fontFamily = urduFont,
                                    fontSize = 20.sp,
                                    lineHeight = 36.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (!isUrduTtsAvailable) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = ttsStatusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
