package com.vylo.downloader.ui.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vylo.core.DownloadStatus
import com.vylo.core.TextTools
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.storage.StorageManager
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.ui.components.AnimatedCircularProgress
import com.vylo.downloader.ui.components.GlassCard

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    storageManager: StorageManager,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (DownloadEntity, Boolean) -> Unit,
    onPlayMedia: (DownloadEntity) -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current
    var filter by remember { mutableStateOf(DownloadFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<DownloadEntity?>(null) }

    val filtered = remember(downloads, filter) {
        when (filter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter {
                it.status == DownloadStatus.QUEUED.name ||
                    it.status == DownloadStatus.DOWNLOADING.name ||
                    it.status == DownloadStatus.PAUSED.name
            }
            DownloadFilter.COMPLETED -> downloads.filter { it.status == DownloadStatus.COMPLETED.name }
            DownloadFilter.FAILED -> downloads.filter {
                it.status == DownloadStatus.FAILED.name || it.status == DownloadStatus.CANCELLED.name
            }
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
                Text("Downloads", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Text(
                    "${downloads.count { it.status == DownloadStatus.DOWNLOADING.name }} active · Free storage: ${TextTools.formatBytes(storageManager.getAvailableBytes())}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DownloadFilter.entries) { f ->
                    val selected = f == filter
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) colors.primary else colors.surfaceVariant.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, if (selected) colors.primary else colors.glassBorder.copy(alpha = 0.2f)),
                        modifier = Modifier.clickable { filter = f }
                    ) {
                        Text(
                            text = f.label,
                            color = if (selected) Color.White else colors.onBackground,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    cornerRadius = 24.dp,
                    padding = PaddingValues(32.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = colors.primary, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("No downloads here yet", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Real authorized downloads and local conversions will appear here with live progress, speed, and pause/resume controls.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceMuted
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                DownloadRowCard(
                    item = item,
                    onPause = { onPause(item.id) },
                    onResume = { onResume(item.id) },
                    onRetry = { onRetry(item.id) },
                    onCancel = { onCancel(item.id) },
                    onDelete = { pendingDelete = item },
                    onPlay = { onPlayMedia(item) },
                    onShare = {
                        item.contentUri?.let { uri ->
                            runCatching {
                                context.startActivity(
                                    android.content.Intent.createChooser(
                                        storageManager.createShareIntent(uri, item.mimeType, item.title),
                                        "Share file"
                                    )
                                )
                            }
                        }
                    }
                )
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = colors.surface,
            title = { Text("Remove Download", color = colors.onBackground) },
            text = { Text("Remove \"${target.fileName}\" from VYLO or also delete the saved file from storage?", color = colors.onSurfaceMuted) },
            confirmButton = {
                TextButton(onClick = { onDelete(target, true); pendingDelete = null }) {
                    Text("Delete File", color = colors.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onDelete(target, false); pendingDelete = null }) {
                        Text("List Only", color = colors.tertiary)
                    }
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("Cancel", color = colors.onSurfaceMuted)
                    }
                }
            }
        )
    }
}

@Composable
private fun DownloadRowCard(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit
) {
    val colors = LocalVyloColors.current
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.QUEUED)
    val progress = if (item.totalBytes > 0L) (item.downloadedBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
    val remainingBytes = if (item.totalBytes > 0L) (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L) else 0L

    GlassCard(
        cornerRadius = 20.dp,
        padding = PaddingValues(14.dp),
        onClick = if (status == DownloadStatus.COMPLETED) onPlay else null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (status) {
                    DownloadStatus.DOWNLOADING -> AnimatedCircularProgress(progress = progress, size = 48.dp)
                    DownloadStatus.COMPLETED -> Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!item.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(26.dp))
                        }
                    }
                    else -> Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (status) {
                                DownloadStatus.PAUSED -> Icons.Rounded.Pause
                                DownloadStatus.QUEUED -> Icons.Rounded.Downloading
                                else -> Icons.Rounded.Cancel
                            },
                            contentDescription = null,
                            tint = if (status == DownloadStatus.FAILED) colors.error else colors.primary
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaText = when (status) {
                        DownloadStatus.DOWNLOADING -> buildString {
                            append(TextTools.formatBytes(item.downloadedBytes))
                            if (item.totalBytes > 0L) append(" / ${TextTools.formatBytes(item.totalBytes)}")
                            if (item.speedBytesPerSec > 0L) append(" · ${TextTools.formatSpeed(item.speedBytesPerSec)}")
                        }
                        DownloadStatus.COMPLETED -> "${item.extension.uppercase()} · ${TextTools.formatBytes(item.totalBytes.takeIf { it > 0 } ?: item.downloadedBytes)} · ${item.relativePath}"
                        DownloadStatus.PAUSED -> item.errorMessage ?: "Paused · ${TextTools.formatBytes(item.downloadedBytes)} saved"
                        DownloadStatus.QUEUED -> "Waiting in queue…"
                        DownloadStatus.FAILED -> item.errorMessage ?: "Download failed"
                        DownloadStatus.CANCELLED -> "Cancelled"
                    }
                    Text(
                        metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == DownloadStatus.FAILED) colors.error else colors.onSurfaceMuted,
                        maxLines = 2
                    )
                }
            }

            if (status == DownloadStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                    color = colors.primary,
                    trackColor = colors.onSurfaceMuted.copy(alpha = 0.16f)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Remaining: ${if (item.totalBytes > 0L) TextTools.formatBytes(remainingBytes) else "Unknown"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceMuted
                    )
                    Text(
                        TextTools.formatEta(remainingBytes, item.speedBytesPerSec),
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.tertiary, fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            // Action row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                when (status) {
                    DownloadStatus.DOWNLOADING -> {
                        IconButton(onClick = onPause) { Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = colors.tertiary) }
                        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", tint = colors.error) }
                    }
                    DownloadStatus.PAUSED, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onResume) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = colors.primary) }
                        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", tint = colors.error) }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = colors.tertiary) }
                        IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = colors.error) }
                    }
                    DownloadStatus.COMPLETED -> {
                        IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = colors.primary) }
                        IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, contentDescription = "Share", tint = colors.tertiary) }
                        IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.error) }
                    }
                }
            }
        }
    }
}
