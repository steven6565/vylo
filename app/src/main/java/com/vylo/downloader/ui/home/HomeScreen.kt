package com.vylo.downloader.ui.home

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vylo.downloader.BuildConfig
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.downloader.R
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.ui.HomeUiState
import com.vylo.downloader.ui.components.GlassCard
import com.vylo.downloader.ui.components.LiquidGradientButton
import com.vylo.downloader.ui.components.PlatformPill
import com.vylo.downloader.ui.components.VyloTab

@Composable
fun HomeScreen(
    state: HomeUiState,
    recentDownloads: List<DownloadEntity>,
    onUrlChanged: (String) -> Unit,
    onClearUrl: () -> Unit,
    onAnalyze: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateTab: (VyloTab) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Animated VYLO Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_vylo_logo),
                        contentDescription = "VYLO Logo",
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "VYLO",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                brush = colors.accentBrush,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.5.sp
                            )
                        )
                        Text(
                            text = "Paste. Download. Enjoy.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceMuted
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.tertiary, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Welcome Message
        item {
            Column {
                Text(
                    text = "Save media beautifully",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste an authorized HTTPS media link, YouTube video or Short, or Instagram post/Reel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            }
        }

        // Large Glass URL Input Card + Analyze Button
        item {
            GlassCard(highlightBorder = state.detectedLink != null && state.detectedLink.platform != Platform.UNKNOWN) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Platform indicators row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MEDIA LINK",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.onSurfaceMuted,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        AnimatedVisibility(visible = state.detectedLink != null, enter = fadeIn(), exit = fadeOut()) {
                            state.detectedLink?.let { PlatformPill(platform = it.platform) }
                        }
                    }

                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = onUrlChanged,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "https://youtube.com/... or direct media URL",
                                color = colors.onSurfaceMuted.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = colors.primary)
                        },
                        trailingIcon = {
                            if (state.urlInput.isNotEmpty()) {
                                IconButton(onClick = onClearUrl) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear URL", tint = colors.onSurfaceMuted)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onAnalyze() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.glassBorder.copy(alpha = 0.25f),
                            focusedContainerColor = colors.surface.copy(alpha = 0.55f),
                            unfocusedContainerColor = colors.surface.copy(alpha = 0.35f),
                            focusedTextColor = colors.onBackground,
                            unfocusedTextColor = colors.onBackground,
                            cursorColor = colors.tertiary
                        )
                    )

                    // Paste Clipboard (only reads clipboard after explicit user click!) & Clear actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    if (clipText.isNullOrBlank()) {
                                        onToast("Clipboard is empty")
                                    } else {
                                        onUrlChanged(clipText.trim())
                                        onToast("Pasted from clipboard")
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceVariant.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.22f))
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Paste Link", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                            }
                        }

                        if (state.urlInput.isNotBlank()) {
                            Surface(
                                modifier = Modifier.clickable { onClearUrl() },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, colors.glassBorder.copy(alpha = 0.18f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.onSurfaceMuted, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Clear", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceMuted)
                                }
                            }
                        }
                    }

                    LiquidGradientButton(
                        text = if (state.isAnalyzing) "Analyzing Link…" else "Analyze Link",
                        icon = Icons.Rounded.AutoAwesome,
                        loading = state.isAnalyzing,
                        onClick = onAnalyze,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Animated Loading Skeleton while analyzing
        if (state.isAnalyzing) {
            item {
                GlassCard(cornerRadius = 20.dp, padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceVariant.copy(alpha = 0.7f))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth(0.85f).height(14.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceVariant.copy(alpha = 0.8f)))
                            Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceVariant.copy(alpha = 0.6f)))
                            Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(RoundedCornerShape(8.dp)).background(colors.primary.copy(alpha = 0.25f)))
                        }
                    }
                }
            }
        }

        // Inline Error Card (beautiful & understandable)
        if (state.analysisError != null) {
            item {
                val err = state.analysisError
                GlassCard(
                    cornerRadius = 18.dp,
                    padding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(err.title, style = MaterialTheme.typography.titleMedium, color = colors.error)
                            Spacer(Modifier.height(3.dp))
                            Text(err.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
                            Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (err.retryable) {
                                    TextButton(onClick = onAnalyze) { Text("Retry", color = colors.tertiary) }
                                }
                                TextButton(onClick = onDismissError) { Text("Dismiss", color = colors.onSurfaceMuted) }
                            }
                        }
                    }
                }
            }
        }

        // Quick-Access Media Tools
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quick Tools", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    Text(
                        "View all",
                        style = MaterialTheme.typography.labelLarge.copy(color = colors.tertiary),
                        modifier = Modifier.clickable { onNavigateTab(VyloTab.TOOLS) }
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { QuickToolTile("MP3 / M4A", "Convert video", Icons.Rounded.MusicNote, colors.primary) { onNavigateTab(VyloTab.TOOLS) } }
                    item { QuickToolTile("Hashtags", "Extract & copy", Icons.Rounded.Tag, colors.secondary) { onNavigateTab(VyloTab.TOOLS) } }
                    item { QuickToolTile("Thumbnails", "Save HD art", Icons.Rounded.Image, colors.tertiary) { onNavigateTab(VyloTab.TOOLS) } }
                    item { QuickToolTile("Library", "Play offline", Icons.Rounded.PlayCircle, colors.indigo) { onNavigateTab(VyloTab.LIBRARY) } }
                }
            }
        }

        // Supported Platforms Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Supported Platforms", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SupportedPlatformCard(
                        title = "YouTube",
                        subtitle = "Metadata, HD thumbnails, descriptions & Shorts",
                        accent = Color(0xFFEF4444),
                        icon = Icons.Rounded.PlayCircle,
                        modifier = Modifier.weight(1f)
                    )
                    SupportedPlatformCard(
                        title = "Instagram",
                        subtitle = "Reels, posts, covers & official Meta API",
                        accent = Color(0xFFEC4899),
                        icon = Icons.Rounded.AutoAwesome,
                        modifier = Modifier.weight(1f)
                    )
                }
                SupportedPlatformCard(
                    title = "Direct Authorized Media (HTTPS)",
                    subtitle = "MP4, WebM, MOV, MP3, M4A, AAC, WAV, JPG, PNG, WebP with pause/resume",
                    accent = Color(0xFF22D3EE),
                    icon = Icons.Rounded.Download,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Recent Downloads
        if (recentDownloads.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Downloads", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                        Text(
                            "Manage",
                            style = MaterialTheme.typography.labelLarge.copy(color = colors.tertiary),
                            modifier = Modifier.clickable { onNavigateTab(VyloTab.DOWNLOADS) }
                        )
                    }
                    recentDownloads.take(4).forEach { dl ->
                        GlassCard(
                            cornerRadius = 18.dp,
                            padding = PaddingValues(12.dp),
                            onClick = { onNavigateTab(VyloTab.DOWNLOADS) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!dl.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = dl.thumbnailUrl,
                                            contentDescription = dl.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.primary)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        dl.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${dl.extension.uppercase()} · ${TextTools.formatBytes(dl.totalBytes.takeIf { it > 0 } ?: dl.downloadedBytes)} · ${dl.status.lowercase().replaceFirstChar { it.uppercase() }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceMuted
                                    )
                                }
                                if (dl.status == "COMPLETED") {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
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
private fun QuickToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    val colors = LocalVyloColors.current
    GlassCard(
        modifier = Modifier.width(138.dp),
        cornerRadius = 20.dp,
        padding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted, maxLines = 1)
        }
    }
}

@Composable
private fun SupportedPlatformCard(
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = LocalVyloColors.current
    GlassCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        padding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted, maxLines = 2)
            }
        }
    }
}
