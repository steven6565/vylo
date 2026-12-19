package com.vylo.downloader.ui.sheet

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vylo.core.FormatCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.MediaKind
import com.vylo.core.TextTools
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.ui.components.GlassCard
import com.vylo.downloader.ui.components.LiquidGradientButton
import com.vylo.downloader.ui.components.PlatformPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPreviewSheet(
    metadata: MediaItemMetadata,
    onDismiss: () -> Unit,
    onDownloadFormat: (MediaFormatOption) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedFormat by remember(metadata) { mutableStateOf(metadata.formats.firstOrNull()) }
    var expandText by remember(metadata) { mutableStateOf(false) }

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
            // Header row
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

            Spacer(Modifier.height(10.dp))

            // Large Media Thumbnail Preview
            val previewUrl = metadata.thumbnailUrl ?: metadata.coverUrl
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(20.dp))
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
                            tint = colors.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }
                // Gradient bottom scrim
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(54.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                )
                metadata.durationSeconds?.let { dur ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = TextTools.formatDuration(dur),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Title & Creator
            Text(
                text = metadata.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (!metadata.creatorName.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append(metadata.creatorName)
                        if (!metadata.creatorHandle.isNullOrBlank() && metadata.creatorHandle != metadata.creatorName) {
                            append(" · ${metadata.creatorHandle}")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            }

            // Provider policy / authorization notice
            if (!metadata.providerNotice.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                GlassCard(
                    cornerRadius = 16.dp,
                    padding = PaddingValues(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.tertiary,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = metadata.providerNotice!!,
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceMuted)
                        )
                    }
                }
            }

            // Carousel preview (when authorized provider supplies carousel items)
            if (metadata.carouselItems.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Carousel Items (${metadata.carouselItems.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(metadata.carouselItems) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .size(92.dp)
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
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${item.index + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Format / Resolution selector (ONLY real available formats)
            if (metadata.formats.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Available Formats & Qualities",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    metadata.formats.forEach { fmt ->
                        val isSelected = selectedFormat?.id == fmt.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.22f) else colors.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.primary else colors.glassBorder.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.clickable { selectedFormat = fmt }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Column {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onBackground
                                    )
                                    val sub = buildString {
                                        append(fmt.extension.uppercase())
                                        fmt.fileSizeBytes?.let { append(" · ${TextTools.formatBytes(it)}") }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Primary context-aware Download Button
                val btnLabel = when (selectedFormat?.category) {
                    FormatCategory.VIDEO -> "Download Video"
                    FormatCategory.AUDIO -> "Download Audio"
                    FormatCategory.COVER -> "Download Cover"
                    FormatCategory.THUMBNAIL -> "Download Thumbnail"
                    FormatCategory.PHOTO -> "Download Photo"
                    null -> "Download"
                }
                selectedFormat?.let { fmt ->
                    LiquidGradientButton(
                        text = "$btnLabel (${fmt.extension.uppercase()})",
                        icon = Icons.Rounded.Download,
                        onClick = { onDownloadFormat(fmt) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Expandable Caption / Description preview
            val bodyText = metadata.caption ?: metadata.description
            if (!bodyText.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                GlassCard(
                    cornerRadius = 16.dp,
                    padding = PaddingValues(12.dp),
                    onClick = { expandText = !expandText }
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (metadata.caption != null) "Caption" else "Description",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                            Text(
                                text = if (expandText) "Collapse" else "Expand",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        AnimatedVisibility(
                            visible = expandText,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Text(
                                text = bodyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceMuted
                            )
                        }
                        if (!expandText) {
                            Text(
                                text = bodyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Action chips (only supported actions shown!)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionChipBtn("Copy Title", Icons.Rounded.ContentCopy) {
                    copyToClipboard(context, "Title", metadata.title, onToast)
                }
                ActionChipBtn("Copy Link", Icons.Rounded.ContentCopy) {
                    copyToClipboard(context, "Link", metadata.canonicalUrl, onToast)
                }
                if (!metadata.caption.isNullOrBlank()) {
                    ActionChipBtn("Copy Caption", Icons.Rounded.ContentCopy) {
                        copyToClipboard(context, "Caption", metadata.caption!!, onToast)
                    }
                }
                if (!metadata.description.isNullOrBlank() && metadata.description != metadata.caption) {
                    ActionChipBtn("Copy Description", Icons.Rounded.ContentCopy) {
                        copyToClipboard(context, "Description", metadata.description!!, onToast)
                    }
                }
                if (metadata.hashtags.isNotEmpty()) {
                    ActionChipBtn("Copy Hashtags (${metadata.hashtags.size})", Icons.Rounded.Tag) {
                        copyToClipboard(context, "Hashtags", metadata.hashtags.joinToString(" "), onToast)
                    }
                }
                if (!metadata.officialPlaybackUrl.isNullOrBlank()) {
                    ActionChipBtn("Open Official", Icons.AutoMirrored.Rounded.OpenInNew) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(metadata.officialPlaybackUrl))
                            )
                        }.onFailure { onToast("No app available to open link.") }
                    }
                }
                ActionChipBtn("Share", Icons.Rounded.Share) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, metadata.title)
                        putExtra(Intent.EXTRA_TEXT, "${metadata.title}\n${metadata.canonicalUrl}")
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Share via"))
                    }
                }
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
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = colors.surfaceVariant,
            labelColor = colors.onBackground,
            leadingIconContentColor = colors.tertiary
        ),
        border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(12.dp)
    )
}

internal fun copyToClipboard(context: Context, label: String, text: String, onToast: (String) -> Unit) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    onToast("Copied $label to clipboard")
}
