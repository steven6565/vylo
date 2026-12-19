package com.vylo.downloader.ui.sheet

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vylo.core.AudioQuality
import com.vylo.core.FormatCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.MediaKind
import com.vylo.core.TextTools
import com.vylo.downloader.converter.AudioExportFormat
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.theme.LocalVyloVisualPrefs
import com.vylo.downloader.ui.components.GlassCard
import com.vylo.downloader.ui.components.LiquidGradientButton
import com.vylo.downloader.ui.components.PlatformPill

private enum class PreviewTab(val label: String, val icon: ImageVector) {
    VIDEO("VIDEO", Icons.Rounded.Videocam),
    AUDIO("AUDIO", Icons.Rounded.AudioFile),
    THUMBNAIL("THUMBNAIL", Icons.Rounded.Image)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPreviewSheet(
    metadata: MediaItemMetadata,
    onDismiss: () -> Unit,
    onDownloadFormat: (MediaFormatOption) -> Unit,
    onAutoExtractAudio: (MediaFormatOption, AudioExportFormat, AudioQuality) -> Unit,
    onConvertImportedMedia: (Uri, AudioExportFormat, AudioQuality, String) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val videoFormats = remember(metadata) { metadata.formats.filter { it.category == FormatCategory.VIDEO } }
    val audioFormats = remember(metadata) { metadata.formats.filter { it.category == FormatCategory.AUDIO } }
    val thumbFormats = remember(metadata) {
        metadata.formats.filter {
            it.category == FormatCategory.THUMBNAIL ||
                it.category == FormatCategory.COVER ||
                it.category == FormatCategory.PHOTO
        }
    }

    // Default to the richest available tab automatically
    var activeTab by remember(metadata) {
        mutableStateOf(
            when {
                videoFormats.isNotEmpty() -> PreviewTab.VIDEO
                audioFormats.isNotEmpty() -> PreviewTab.AUDIO
                thumbFormats.isNotEmpty() -> PreviewTab.THUMBNAIL
                else -> PreviewTab.VIDEO
            }
        )
    }

    var selectedVideo by remember(metadata) { mutableStateOf(videoFormats.firstOrNull()) }
    var selectedAudio by remember(metadata) { mutableStateOf(audioFormats.firstOrNull()) }
    var selectedThumb by remember(metadata) { mutableStateOf(thumbFormats.firstOrNull()) }
    var selectedThumbExt by remember(metadata) { mutableStateOf("jpg") }
    var localConvertFmt by remember { mutableStateOf(AudioExportFormat.MP3) }
    var localConvertQuality by remember { mutableStateOf(AudioQuality.KBPS_192) }
    var expandText by remember(metadata) { mutableStateOf(false) }

    val importVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val baseName = TextTools.sanitizeFilename(metadata.title, maxLength = 40).substringBeforeLast('.')
            onConvertImportedMedia(uri, localConvertFmt, localConvertQuality, baseName.ifBlank { "vylo_audio" })
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface.copy(alpha = 0.97f),
        contentColor = colors.onBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Compact header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformPill(platform = metadata.platform)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = metadata.kind.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.onSurfaceMuted)
                }
            }

            // Compact Media Preview Card (thumbnail + title + creator + duration)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previewUrl = metadata.thumbnailUrl ?: metadata.coverUrl
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant)
                ) {
                    if (!previewUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = previewUrl,
                            contentDescription = metadata.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (metadata.kind) {
                                    MediaKind.AUDIO -> Icons.Rounded.AudioFile
                                    MediaKind.PHOTO -> Icons.Rounded.Image
                                    else -> Icons.Rounded.Videocam
                                },
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    metadata.durationSeconds?.let { dur ->
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = TextTools.formatDuration(dur),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = metadata.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!metadata.creatorName.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = metadata.creatorName!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!metadata.creatorHandle.isNullOrBlank() && metadata.creatorHandle != metadata.creatorName) {
                        Text(
                            text = metadata.creatorHandle!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.tertiary,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Animated 3-Tab Switcher: VIDEO | AUDIO | THUMBNAIL
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.85f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PreviewTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val count = when (tab) {
                        PreviewTab.VIDEO -> videoFormats.size
                        PreviewTab.AUDIO -> audioFormats.size
                        PreviewTab.THUMBNAIL -> thumbFormats.size
                    }
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color.White else colors.onSurfaceMuted,
                        label = "tabText"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) colors.accentBrush
                                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                            )
                            .clickable {
                                if (visuals.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeTab = tab
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(tab.icon, contentDescription = null, tint = textColor, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (count > 0) "${tab.label} ($count)" else tab.label,
                                color = textColor,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tab Content with smooth animated transition
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "previewTabContent"
            ) { tab ->
                when (tab) {
                    PreviewTab.VIDEO -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (videoFormats.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    videoFormats.forEach { fmt ->
                                        FormatOptionChip(
                                            format = fmt,
                                            selected = selectedVideo?.id == fmt.id,
                                            onClick = { selectedVideo = fmt }
                                        )
                                    }
                                }
                                selectedVideo?.let { fmt ->
                                    LiquidGradientButton(
                                        text = "Download Video (${fmt.label})",
                                        icon = Icons.Rounded.Download,
                                        onClick = { onDownloadFormat(fmt) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                CompactAvailabilityBanner(
                                    message = "No direct authorized video stream for this link. Watch officially or import your own copy."
                                )
                                // Full-width stacked buttons so labels NEVER truncate ("Watch O...") on any screen size!
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!metadata.officialPlaybackUrl.isNullOrBlank()) {
                                        LiquidGradientButton(
                                            text = "Watch on ${metadata.platform.displayName}",
                                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(metadata.officialPlaybackUrl)))
                                                }.onFailure { onToast("No app available to open link.") }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            height = 50.dp
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.surfaceVariant,
                                        border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.28f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clickable { importVideoLauncher.launch(arrayOf("video/*")) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Import Owned Video",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.onBackground,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PreviewTab.AUDIO -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (audioFormats.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    audioFormats.forEach { fmt ->
                                        FormatOptionChip(
                                            format = fmt,
                                            selected = selectedAudio?.id == fmt.id,
                                            onClick = { selectedAudio = fmt }
                                        )
                                    }
                                }
                                selectedAudio?.let { fmt ->
                                    LiquidGradientButton(
                                        text = "Download Audio (${fmt.extension.uppercase()})",
                                        icon = Icons.Rounded.Download,
                                        onClick = { onDownloadFormat(fmt) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                val sourceVideo = videoFormats.firstOrNull()
                                CompactAvailabilityBanner(
                                    message = if (sourceVideo != null) {
                                        "Extract ${localConvertFmt.label} automatically from this video, or pick a local file."
                                    } else {
                                        "Convert a video or audio file from your device into MP3, M4A, or AAC."
                                    }
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AudioExportFormat.entries.forEach { fmt ->
                                        val sel = localConvertFmt == fmt
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sel) colors.primary else colors.surfaceVariant,
                                            modifier = Modifier.clickable { localConvertFmt = fmt }
                                        ) {
                                            Text(
                                                fmt.label,
                                                color = if (sel) Color.White else colors.onBackground,
                                                style = MaterialTheme.typography.labelLarge,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AudioQuality.entries.forEach { q ->
                                        val sel = localConvertQuality == q
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sel) colors.secondary else colors.surfaceVariant,
                                            modifier = Modifier.clickable { localConvertQuality = q }
                                        ) {
                                            Text(
                                                q.label,
                                                color = if (sel) Color.White else colors.onBackground,
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                if (sourceVideo != null) {
                                    LiquidGradientButton(
                                        text = "Extract ${localConvertFmt.label} (${localConvertQuality.kbps} kbps)",
                                        icon = Icons.Rounded.Download,
                                        onClick = { onAutoExtractAudio(sourceVideo, localConvertFmt, localConvertQuality) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceVariant,
                                        border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .clickable { importVideoLauncher.launch(arrayOf("video/*", "audio/*")) }
                                    ) {
                                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Or Pick Local File", style = MaterialTheme.typography.labelLarge, color = colors.onBackground, maxLines = 1)
                                        }
                                    }
                                } else {
                                    LiquidGradientButton(
                                        text = "Pick File & Convert to ${localConvertFmt.label}",
                                        icon = Icons.Rounded.FileUpload,
                                        onClick = { importVideoLauncher.launch(arrayOf("video/*", "audio/*")) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    PreviewTab.THUMBNAIL -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (thumbFormats.isNotEmpty()) {
                                // Image format chips (JPG / PNG)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("jpg", "png").forEach { ext ->
                                        val sel = selectedThumbExt == ext
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) colors.tertiary.copy(alpha = 0.25f) else colors.surfaceVariant,
                                            border = BorderStroke(1.dp, if (sel) colors.tertiary else Color.Transparent),
                                            modifier = Modifier.clickable { selectedThumbExt = ext }
                                        ) {
                                            Text(
                                                ext.uppercase(),
                                                color = if (sel) colors.tertiary else colors.onSurfaceMuted,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    thumbFormats.forEach { fmt ->
                                        FormatOptionChip(
                                            format = fmt,
                                            selected = selectedThumb?.id == fmt.id,
                                            onClick = { selectedThumb = fmt }
                                        )
                                    }
                                }
                                selectedThumb?.let { fmt ->
                                    val chosen = if (selectedThumbExt == "png") {
                                        fmt.copy(
                                            id = "${fmt.id}_png",
                                            extension = "png",
                                            mimeType = "image/png"
                                        )
                                    } else fmt
                                    LiquidGradientButton(
                                        text = "Download ${if (fmt.category == FormatCategory.COVER) "Cover" else "Thumbnail"} (${selectedThumbExt.uppercase()})",
                                        icon = Icons.Rounded.Download,
                                        onClick = { onDownloadFormat(chosen) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                CompactAvailabilityBanner(
                                    message = "No downloadable thumbnail or cover image was returned by this source."
                                )
                            }
                        }
                    }
                }
            }

            // Carousel selector (when authorized provider returns carousel slides)
            if (metadata.carouselItems.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Carousel Slides (${metadata.carouselItems.size})", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(metadata.carouselItems) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceVariant,
                            modifier = Modifier
                                .size(86.dp)
                                .clickable(enabled = !item.downloadUrl.isNullOrBlank()) {
                                    item.downloadUrl?.let { dl ->
                                        onDownloadFormat(
                                            MediaFormatOption(
                                                id = "carousel_${item.index}",
                                                label = "Slide ${item.index + 1}",
                                                extension = if (item.mimeType.startsWith("video/")) "mp4" else "jpg",
                                                mimeType = item.mimeType,
                                                category = if (item.mimeType.startsWith("video/")) FormatCategory.VIDEO else FormatCategory.PHOTO,
                                                url = dl,
                                                fileSizeBytes = item.fileSizeBytes,
                                                width = item.width,
                                                height = item.height
                                            )
                                        )
                                    }
                                }
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = item.thumbnailUrl ?: item.downloadUrl,
                                    contentDescription = "Slide ${item.index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${item.index + 1}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // Expandable Caption / Description preview
            val bodyText = metadata.caption ?: metadata.description
            if (!bodyText.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                GlassCard(cornerRadius = 16.dp, padding = PaddingValues(12.dp), onClick = { expandText = !expandText }) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (metadata.caption != null) "Caption" else "Description",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                            Text(
                                text = if (expandText) "Hide" else "More",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedVisibility(visible = expandText, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                            Text(bodyText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
                        }
                        if (!expandText) {
                            Text(bodyText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Action chips
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChipBtn("Copy Title", Icons.Rounded.ContentCopy) { copyToClipboard(context, "Title", metadata.title, onToast) }
                ActionChipBtn("Copy Link", Icons.Rounded.ContentCopy) { copyToClipboard(context, "Link", metadata.canonicalUrl, onToast) }
                if (!metadata.caption.isNullOrBlank()) {
                    ActionChipBtn("Copy Caption", Icons.Rounded.ContentCopy) { copyToClipboard(context, "Caption", metadata.caption!!, onToast) }
                }
                if (!metadata.description.isNullOrBlank() && metadata.description != metadata.caption) {
                    ActionChipBtn("Copy Description", Icons.Rounded.ContentCopy) { copyToClipboard(context, "Description", metadata.description!!, onToast) }
                }
                if (metadata.hashtags.isNotEmpty()) {
                    ActionChipBtn("Copy Hashtags (${metadata.hashtags.size})", Icons.Rounded.Tag) {
                        copyToClipboard(context, "Hashtags", metadata.hashtags.joinToString(" "), onToast)
                    }
                }
                ActionChipBtn("Share", Icons.Rounded.Share) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, metadata.title)
                        putExtra(Intent.EXTRA_TEXT, "${metadata.title}\n${metadata.canonicalUrl}")
                    }
                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share via")) }
                }
            }
        }
    }
}

@Composable
private fun CompactAvailabilityBanner(message: String) {
    val colors = LocalVyloColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
    }
}

@Composable
private fun FormatOptionChip(format: MediaFormatOption, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalVyloColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary.copy(alpha = 0.22f) else colors.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else colors.glassBorder.copy(alpha = 0.2f)
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
            }
            Column {
                Text(format.label, style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                val sub = buildString {
                    append(format.extension.uppercase())
                    format.fileSizeBytes?.let { append(" · ${TextTools.formatBytes(it)}") }
                }
                Text(sub, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
            }
        }
    }
}

@Composable
private fun ActionChipBtn(label: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = LocalVyloColors.current
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = colors.surfaceVariant,
            labelColor = colors.onBackground,
            leadingIconContentColor = colors.tertiary
        ),
        border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp)
    )
}

internal fun copyToClipboard(context: Context, label: String, text: String, onToast: (String) -> Unit) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    onToast("Copied $label to clipboard")
}
