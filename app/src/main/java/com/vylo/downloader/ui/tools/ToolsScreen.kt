package com.vylo.downloader.ui.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vylo.core.AudioQuality
import com.vylo.core.TextTools
import com.vylo.downloader.converter.AudioExportFormat
import com.vylo.downloader.converter.MediaTechnicalInfo
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.ui.ConverterUiState
import com.vylo.downloader.ui.components.GlassCard
import com.vylo.downloader.ui.components.LiquidGradientButton
import com.vylo.downloader.ui.components.VyloTab
import com.vylo.downloader.ui.sheet.copyToClipboard

private enum class ActiveToolModal {
    HASHTAGS,
    CAPTION,
    INFO,
    FRAME
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    defaultAudioQuality: AudioQuality,
    converterState: ConverterUiState,
    inspectedInfo: MediaTechnicalInfo?,
    onConvert: (Uri, AudioExportFormat, AudioQuality, String) -> Unit,
    onExtractFrame: (Uri, Long, String) -> Unit,
    onInspectMedia: (Uri) -> Unit,
    onResetConverter: () -> Unit,
    onNavigateTab: (VyloTab) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current

    var activeModal by remember { mutableStateOf<ActiveToolModal?>(null) }
    var textInput by remember { mutableStateOf("") }
    var selectedQuality by remember(defaultAudioQuality) { mutableStateOf(defaultAudioQuality) }
    var pendingConvertFormat by remember { mutableStateOf<AudioExportFormat?>(null) }
    var selectedFrameUri by remember { mutableStateOf<Uri?>(null) }
    var frameTimestampMs by remember { mutableLongStateOf(1000L) }

    val convertPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val fmt = pendingConvertFormat
        if (uri != null && fmt != null) {
            val baseName = "vylo_audio_${System.currentTimeMillis()}"
            onConvert(uri, fmt, selectedQuality, baseName)
        }
    }

    val inspectPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onInspectMedia(uri)
            activeModal = ActiveToolModal.INFO
        }
    }

    val framePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedFrameUri = uri
            onInspectMedia(uri)
            frameTimestampMs = 1000L
            activeModal = ActiveToolModal.FRAME
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Creator Toolkit", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Text(
                    "Real local media conversion, Unicode hashtag extraction, frame capture & metadata tools.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            }
        }

        // Live Converter Status Banner
        if (converterState !is ConverterUiState.Idle) {
            item {
                GlassCard(highlightBorder = true, cornerRadius = 20.dp, padding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (converterState) {
                            is ConverterUiState.Working -> {
                                Text(converterState.label, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                LinearProgressIndicator(
                                    progress = { converterState.progress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = colors.tertiary,
                                    trackColor = colors.onSurfaceMuted.copy(alpha = 0.2f)
                                )
                                Text("${(converterState.progress * 100).toInt()}% complete", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            }
                            is ConverterUiState.Done -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.success)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Saved ${converterState.fileName}", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                        Text(TextTools.formatBytes(converterState.sizeBytes), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                                    }
                                    TextButton(onClick = onResetConverter) { Text("Done", color = colors.tertiary) }
                                }
                            }
                            is ConverterUiState.Error -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Tool Failed", style = MaterialTheme.typography.titleMedium, color = colors.error)
                                        Text(converterState.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
                                    }
                                    TextButton(onClick = onResetConverter) { Text("Dismiss", color = colors.tertiary) }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }

        // Audio Export Bitrate selector
        item {
            GlassCard(cornerRadius = 18.dp, padding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Converter Audio Quality", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQuality.entries.forEach { q ->
                            val sel = q == selectedQuality
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) colors.primary else colors.surfaceVariant,
                                border = BorderStroke(1.dp, if (sel) colors.primary else colors.glassBorder.copy(alpha = 0.2f)),
                                modifier = Modifier.clickable { selectedQuality = q }
                            ) {
                                Text(
                                    q.label,
                                    color = if (sel) Color.White else colors.onBackground,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Media Conversion Cards
        item { Text("Audio & Video Tools", style = MaterialTheme.typography.titleLarge, color = colors.onBackground) }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolCard(
                    title = "Video to MP3",
                    subtitle = "Pure LAME MP3 encoder (${selectedQuality.kbps}k)",
                    icon = Icons.Rounded.MusicNote,
                    accent = colors.primary,
                    modifier = Modifier.weight(1f)
                ) {
                    pendingConvertFormat = AudioExportFormat.MP3
                    convertPicker.launch(arrayOf("video/*", "audio/*"))
                }
                ToolCard(
                    title = "Video to M4A",
                    subtitle = "Lossless AAC copy or transcode",
                    icon = Icons.Rounded.AudioFile,
                    accent = colors.tertiary,
                    modifier = Modifier.weight(1f)
                ) {
                    pendingConvertFormat = AudioExportFormat.M4A
                    convertPicker.launch(arrayOf("video/*", "audio/*"))
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolCard(
                    title = "Frame Extractor",
                    subtitle = "Capture exact PNG frame",
                    icon = Icons.Rounded.BurstMode,
                    accent = colors.secondary,
                    modifier = Modifier.weight(1f)
                ) {
                    framePicker.launch(arrayOf("video/*"))
                }
                ToolCard(
                    title = "Media Info Viewer",
                    subtitle = "Codec, size, resolution & fps",
                    icon = Icons.Rounded.VideoFile,
                    accent = colors.indigo,
                    modifier = Modifier.weight(1f)
                ) {
                    inspectPicker.launch(arrayOf("video/*", "audio/*"))
                }
            }
        }

        // Text & Metadata Tools
        item { Text("Caption & Metadata Tools", style = MaterialTheme.typography.titleLarge, color = colors.onBackground) }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolCard(
                    title = "Hashtag Extractor",
                    subtitle = "Unicode, emojis & multilingual",
                    icon = Icons.Rounded.Tag,
                    accent = Color(0xFFEC4899),
                    modifier = Modifier.weight(1f)
                ) { activeModal = ActiveToolModal.HASHTAGS }
                ToolCard(
                    title = "Caption Copier",
                    subtitle = "Clean & copy full text",
                    icon = Icons.Rounded.ContentCopy,
                    accent = Color(0xFF8B5CF6),
                    modifier = Modifier.weight(1f)
                ) { activeModal = ActiveToolModal.CAPTION }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolCard(
                    title = "Thumbnail Saver",
                    subtitle = "YouTube HD art preview",
                    icon = Icons.Rounded.Image,
                    accent = Color(0xFF22D3EE),
                    modifier = Modifier.weight(1f)
                ) {
                    onToast("Paste a YouTube link on Home to save HD thumbnails")
                    onNavigateTab(VyloTab.HOME)
                }
                ToolCard(
                    title = "IG Cover Saver",
                    subtitle = "Reel cover & post preview",
                    icon = Icons.Rounded.AutoAwesome,
                    accent = Color(0xFFF472B6),
                    modifier = Modifier.weight(1f)
                ) {
                    onToast("Paste an Instagram link on Home to analyze cover")
                    onNavigateTab(VyloTab.HOME)
                }
            }
        }
        item {
            ToolCard(
                title = "YouTube Description Copier",
                subtitle = "Analyze a YouTube video on Home to copy full description, title & hashtags (API key optional)",
                icon = Icons.Rounded.Description,
                accent = Color(0xFFEF4444),
                modifier = Modifier.fillMaxWidth()
            ) {
                onNavigateTab(VyloTab.HOME)
            }
        }
    }

    // Hashtag Extractor Modal
    if (activeModal == ActiveToolModal.HASHTAGS) {
        val tags = remember(textInput) { TextTools.extractHashtags(textInput) }
        AlertDialog(
            onDismissRequest = { activeModal = null },
            containerColor = colors.surface,
            title = { Text("Hashtag Extractor", color = colors.onBackground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Paste caption in any language with #hashtags…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary)
                    )
                    if (tags.isNotEmpty()) {
                        Text("${tags.size} unique hashtags found (tap to copy one):", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tags.forEach { tag ->
                                AssistChip(
                                    onClick = { copyToClipboard(context, "Hashtag", tag, onToast) },
                                    label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = colors.surfaceVariant,
                                        labelColor = colors.tertiary
                                    )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tags.isNotEmpty(),
                    onClick = { copyToClipboard(context, "All Hashtags", tags.joinToString(" "), onToast) }
                ) { Text("Copy All", color = colors.primary) }
            },
            dismissButton = { TextButton(onClick = { activeModal = null }) { Text("Close", color = colors.onSurfaceMuted) } }
        )
    }

    // Caption Copier Modal
    if (activeModal == ActiveToolModal.CAPTION) {
        AlertDialog(
            onDismissRequest = { activeModal = null },
            containerColor = colors.surface,
            title = { Text("Caption Copier", color = colors.onBackground) },
            text = {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("Edit or paste caption (supports emojis & Unicode)…") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = textInput.isNotBlank(),
                    onClick = { copyToClipboard(context, "Caption", textInput, onToast) }
                ) { Text("Copy Caption", color = colors.primary) }
            },
            dismissButton = { TextButton(onClick = { activeModal = null }) { Text("Close", color = colors.onSurfaceMuted) } }
        )
    }

    // Media Info Modal
    if (activeModal == ActiveToolModal.INFO) {
        AlertDialog(
            onDismissRequest = { activeModal = null },
            containerColor = colors.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.tertiary)
                    Spacer(Modifier.width(8.dp))
                    Text("Media Information", color = colors.onBackground)
                }
            },
            text = {
                val info = inspectedInfo
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (info == null) {
                        Text("Inspecting file…", color = colors.onSurfaceMuted)
                    } else {
                        InfoRow("Title", info.title ?: "Unknown")
                        InfoRow("MIME Type", info.mimeType ?: "Unknown")
                        InfoRow("Duration", info.durationMs?.let { TextTools.formatDurationMs(it) } ?: "Unknown")
                        if (info.width != null && info.height != null) {
                            InfoRow("Resolution", "${info.width}×${info.height}")
                        }
                        info.bitrateBps?.let { InfoRow("Bitrate", "${it / 1000} kbps") }
                        InfoRow("Tracks", buildString {
                            if (info.hasVideo) append("Video ")
                            if (info.hasAudio) append("Audio")
                        }.trim().ifBlank { "None detected" })
                        InfoRow("File Size", TextTools.formatBytes(info.fileSizeBytes))
                        info.rotation?.let { InfoRow("Rotation", "$it°") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeModal = null }) { Text("Close", color = colors.primary) } }
        )
    }

    // Frame Extractor Modal
    if (activeModal == ActiveToolModal.FRAME && selectedFrameUri != null) {
        val maxMs = (inspectedInfo?.durationMs ?: 10_000L).coerceAtLeast(1000L)
        AlertDialog(
            onDismissRequest = { activeModal = null },
            containerColor = colors.surface,
            title = { Text("Extract Video Frame", color = colors.onBackground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Timestamp: ${TextTools.formatDurationMs(frameTimestampMs)} / ${TextTools.formatDurationMs(maxMs)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackground
                    )
                    Slider(
                        value = frameTimestampMs.coerceIn(0L, maxMs).toFloat(),
                        onValueChange = { frameTimestampMs = it.toLong() },
                        valueRange = 0f..maxMs.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = colors.tertiary, activeTrackColor = colors.primary)
                    )
                    LiquidGradientButton(
                        text = "Save PNG Frame",
                        icon = Icons.Rounded.BurstMode,
                        onClick = {
                            onExtractFrame(selectedFrameUri!!, frameTimestampMs, "vylo_frame_${System.currentTimeMillis()}")
                            activeModal = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { activeModal = null }) { Text("Cancel", color = colors.onSurfaceMuted) } }
        )
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalVyloColors.current
    GlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        padding = PaddingValues(15.dp),
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(23.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted, maxLines = 2)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalVyloColors.current
    Row {
        Text("$label: ", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.onBackground)
        Text(value, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
    }
}
