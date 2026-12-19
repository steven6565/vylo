package com.vylo.downloader.ui.library

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.vylo.core.MediaCategory
import com.vylo.core.TextTools
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.player.MediaPlayerController
import com.vylo.downloader.player.PlaybackUiState
import com.vylo.downloader.storage.StorageManager
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.ui.components.GlassCard

private enum class LibrarySort(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size")
}

@Composable
fun LibraryScreen(
    media: List<DownloadEntity>,
    storageManager: StorageManager,
    playerController: MediaPlayerController,
    playbackState: PlaybackUiState,
    onRename: (DownloadEntity, String) -> Unit,
    onDelete: (DownloadEntity, Boolean) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current

    var selectedCategory by remember { mutableStateOf(MediaCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(LibrarySort.NEWEST) }
    var multiSelectIds by remember { mutableStateOf(setOf<String>()) }
    var detailsTarget by remember { mutableStateOf<DownloadEntity?>(null) }
    var renameTarget by remember { mutableStateOf<DownloadEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<DownloadEntity?>(null) }

    val filtered = remember(media, selectedCategory, searchQuery, sortMode) {
        val byCat = if (selectedCategory == MediaCategory.ALL) media
        else media.filter { it.category == selectedCategory.name }
        val byQuery = if (searchQuery.isBlank()) byCat
        else byCat.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.fileName.contains(searchQuery, ignoreCase = true)
        }
        when (sortMode) {
            LibrarySort.NEWEST -> byQuery.sortedByDescending { it.completedAt ?: it.updatedAt }
            LibrarySort.NAME -> byQuery.sortedBy { it.title.lowercase() }
            LibrarySort.SIZE -> byQuery.sortedByDescending { it.totalBytes }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Media Library", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                    Text("${filtered.size} items saved locally", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceVariant,
                    modifier = Modifier.clickable {
                        val next = (sortMode.ordinal + 1) % LibrarySort.entries.size
                        sortMode = LibrarySort.entries[next]
                    }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(sortMode.label, style = MaterialTheme.typography.labelMedium, color = colors.onBackground)
                    }
                }
            }
        }

        // Multi-select bar
        item {
            AnimatedVisibility(visible = multiSelectIds.isNotEmpty()) {
                GlassCard(cornerRadius = 16.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), highlightBorder = true) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${multiSelectIds.size} selected", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                        Row {
                            IconButton(onClick = {
                                val targets = media.filter { it.id in multiSelectIds }
                                targets.forEach { onDelete(it, true) }
                                multiSelectIds = emptySet()
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete selected", tint = colors.error)
                            }
                            IconButton(onClick = { multiSelectIds = emptySet() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection", tint = colors.onSurfaceMuted)
                            }
                        }
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search saved media…", color = colors.onSurfaceMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.primary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = colors.onSurfaceMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.glassBorder.copy(alpha = 0.22f),
                    focusedContainerColor = colors.glassFill,
                    unfocusedContainerColor = colors.glassFill,
                    focusedTextColor = colors.onBackground,
                    unfocusedTextColor = colors.onBackground
                )
            )
        }

        // Animated Category Tabs
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MediaCategory.entries) { cat ->
                    val selected = cat == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) colors.primary else colors.surfaceVariant.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, if (selected) colors.primary else colors.glassBorder.copy(alpha = 0.2f)),
                        modifier = Modifier.clickable { selectedCategory = cat }
                    ) {
                        Text(
                            text = cat.label,
                            color = if (selected) Color.White else colors.onBackground,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                    cornerRadius = 24.dp,
                    padding = PaddingValues(30.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(colors.secondary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Your gallery is empty", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Downloaded videos, music, covers, thumbnails, and converted audio files saved under Download/VYLO appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceMuted
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val isSelected = item.id in multiSelectIds
                GlassCard(
                    cornerRadius = 18.dp,
                    highlightBorder = isSelected,
                    padding = PaddingValues(12.dp),
                    modifier = Modifier.combinedClickable(
                        onClick = {
                            if (multiSelectIds.isNotEmpty()) {
                                multiSelectIds = if (isSelected) multiSelectIds - item.id else multiSelectIds + item.id
                            } else {
                                item.contentUri?.let { uri ->
                                    if (item.mimeType.startsWith("image/")) {
                                        runCatching { context.startActivity(storageManager.createOpenWithIntent(uri, item.mimeType)) }
                                    } else {
                                        playerController.play(uri, item.title, item.mimeType.startsWith("video/"))
                                    }
                                } ?: onToast("File URI unavailable")
                            }
                        },
                        onLongClick = {
                            multiSelectIds = if (isSelected) multiSelectIds - item.id else multiSelectIds + item.id
                        }
                    )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            val thumbModel = item.thumbnailUrl ?: item.contentUri
                            if (thumbModel != null && !item.mimeType.startsWith("audio/")) {
                                AsyncImage(
                                    model = thumbModel,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = when {
                                        item.mimeType.startsWith("audio/") -> Icons.Rounded.AudioFile
                                        item.mimeType.startsWith("image/") -> Icons.Rounded.Image
                                        else -> Icons.Rounded.Videocam
                                    },
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White)
                                }
                            }
                        }

                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.extension.uppercase()} · ${TextTools.formatBytes(item.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceMuted
                            )
                            Text(
                                item.relativePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { detailsTarget = item }) {
                            Icon(Icons.Rounded.Info, contentDescription = "Details", tint = colors.onSurfaceMuted)
                        }
                    }
                }
            }
        }
    }

    // Built-in Media3 Local Video & Audio Player Sheet
    if (playbackState.uri != null) {
        ModalBottomSheet(
            onDismissRequest = { playerController.stop() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        playbackState.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { playerController.stop() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.onSurfaceMuted)
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (playbackState.isVideo) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = playerController.exoPlayer
                                useController = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(colors.accentBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(64.dp))
                    }
                }

                Spacer(Modifier.height(16.dp))

                val dur = playbackState.durationMs.coerceAtLeast(1L)
                Slider(
                    value = playbackState.currentPositionMs.coerceIn(0L, dur).toFloat(),
                    onValueChange = { playerController.seekTo(it.toLong()) },
                    valueRange = 0f..dur.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.tertiary,
                        activeTrackColor = colors.primary
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(TextTools.formatDurationMs(playbackState.currentPositionMs), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                    Text(TextTools.formatDurationMs(playbackState.durationMs), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                }

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    IconButton(onClick = { playerController.skipBy(-10_000L) }) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "Back 10s", tint = colors.onBackground, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(colors.accentBrush)
                            .clickable { playerController.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = { playerController.skipBy(10_000L) }) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "Forward 10s", tint = colors.onBackground, modifier = Modifier.size(30.dp))
                    }
                }
                playbackState.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    // Details & Actions dialog
    detailsTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            containerColor = colors.surface,
            title = { Text(item.title, color = colors.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailLine("File", item.fileName)
                    DetailLine("Format", "${item.extension.uppercase()} (${item.mimeType})")
                    DetailLine("Size", TextTools.formatBytes(item.totalBytes))
                    DetailLine("Folder", item.relativePath)
                    item.creatorName?.let { DetailLine("Source", it) }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = {
                            renameTarget = item
                            renameText = item.fileName.substringBeforeLast('.')
                            detailsTarget = null
                        }) { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename", tint = colors.primary) }
                        IconButton(onClick = {
                            item.contentUri?.let { uri ->
                                runCatching { context.startActivity(storageManager.createOpenWithIntent(uri, item.mimeType)) }
                            }
                        }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open with", tint = colors.tertiary) }
                        IconButton(onClick = {
                            item.contentUri?.let { uri ->
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(storageManager.createShareIntent(uri, item.mimeType, item.title), "Share")
                                    )
                                }
                            }
                        }) { Icon(Icons.Rounded.Share, contentDescription = "Share", tint = colors.secondary) }
                        IconButton(onClick = { deleteTarget = item; detailsTarget = null }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detailsTarget = null }) { Text("Close", color = colors.primary) } }
        )
    }

    // Rename dialog
    renameTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.surface,
            title = { Text("Rename File", color = colors.onBackground) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    suffix = { Text(".${item.extension}", color = colors.onSurfaceMuted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) onRename(item, renameText)
                    renameTarget = null
                }) { Text("Save", color = colors.primary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = colors.onSurfaceMuted) }
            }
        )
    }

    // Delete confirm dialog
    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.surface,
            title = { Text("Delete Media?", color = colors.onBackground) },
            text = { Text("Permanently delete \"${item.fileName}\" from your device?", color = colors.onSurfaceMuted) },
            confirmButton = {
                TextButton(onClick = { onDelete(item, true); deleteTarget = null }) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = colors.onSurfaceMuted) }
            }
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = LocalVyloColors.current
    Row {
        Text("$label: ", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.onBackground)
        Text(value, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
    }
}
