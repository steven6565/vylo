package com.vylo.downloader.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vylo.core.AudioQuality
import com.vylo.core.TextTools
import com.vylo.core.VideoQuality
import com.vylo.downloader.BuildConfig
import com.vylo.downloader.data.AnimationIntensity
import com.vylo.downloader.data.AppThemePalette
import com.vylo.downloader.data.ThemeMode
import com.vylo.downloader.data.UserSettings
import com.vylo.downloader.provider.authorized.BackendConnectionStatus
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.theme.paletteColorsFor
import com.vylo.downloader.ui.components.GlassCard
import com.vylo.downloader.update.UpdateCheckResult

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    cacheSizeBytes: Long,
    checkingUpdate: Boolean,
    updateResult: UpdateCheckResult?,
    onPalette: (AppThemePalette) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onBubbles: (Boolean) -> Unit,
    onGlass: (Boolean) -> Unit,
    onIntensity: (AnimationIntensity) -> Unit,
    onReducedMotion: (Boolean) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onVideoQuality: (VideoQuality) -> Unit,
    onAudioQuality: (AudioQuality) -> Unit,
    onDownloadDir: (String) -> Unit,
    onConcurrent: (Int) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onNotifications: (Boolean) -> Unit,
    onGithubRepo: (String) -> Unit,
    onYoutubeKey: (String) -> Unit,
    onInstagramToken: (String) -> Unit,
    onBackendUrl: (String) -> Unit,
    backendStatus: BackendConnectionStatus,
    onTestBackend: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDismissUpdate: () -> Unit
) {
    val colors = LocalVyloColors.current
    val context = LocalContext.current

    var showApiDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showDirDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Text("Personalize VYLO, downloads & API integrations", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
        }

        // Theme Customization
        item {
            GlassCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader("Theme & Appearance", Icons.Rounded.Palette)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(AppThemePalette.entries) { palette ->
                            val pColors = paletteColorsFor(palette, dark = palette != AppThemePalette.PURE_LIGHT)
                            val selected = palette == settings.themePalette
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { onPalette(palette) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(pColors.primary, pColors.secondary, pColors.tertiary)))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) Color.White else colors.glassBorder.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    palette.label.substringBefore(' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) colors.onBackground else colors.onSurfaceMuted
                                )
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val sel = mode == settings.themeMode
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) colors.primary else colors.surfaceVariant,
                                modifier = Modifier.clickable { onThemeMode(mode) }
                            ) {
                                Text(
                                    mode.label,
                                    color = if (sel) Color.White else colors.onBackground,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    ToggleRow("Floating Background Bubbles", settings.bubblesEnabled, onBubbles)
                    ToggleRow("Frosted Glass Effects", settings.glassEffectsEnabled, onGlass)
                    ToggleRow("Reduced Motion", settings.reducedMotion, onReducedMotion)
                    ToggleRow("Haptic Feedback", settings.hapticsEnabled, onHaptics)

                    Text("Animation Intensity", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimationIntensity.entries.forEach { intensity ->
                            val sel = intensity == settings.animationIntensity
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) colors.tertiary.copy(alpha = 0.28f) else colors.surfaceVariant,
                                border = BorderStroke(1.dp, if (sel) colors.tertiary else Color.Transparent),
                                modifier = Modifier.clickable { onIntensity(intensity) }
                            ) {
                                Text(
                                    intensity.label,
                                    color = colors.onBackground,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Download Preferences
        item {
            GlassCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Download Preferences", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)

                    Text("Default Video Quality", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoQuality.entries.forEach { q ->
                            val sel = q == settings.defaultVideoQuality
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.primary else colors.surfaceVariant,
                                modifier = Modifier.clickable { onVideoQuality(q) }
                            ) {
                                Text(
                                    q.label,
                                    color = if (sel) Color.White else colors.onBackground,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Text("Default Audio Quality", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioQuality.entries.forEach { q ->
                            val sel = q == settings.defaultAudioQuality
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.secondary else colors.surfaceVariant,
                                modifier = Modifier.clickable { onAudioQuality(q) }
                            ) {
                                Text(
                                    q.label,
                                    color = if (sel) Color.White else colors.onBackground,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showDirDialog = true }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Download Directory", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                            Text("${settings.downloadDirectoryLabel}/{Videos,Music,Images}", style = MaterialTheme.typography.labelSmall, color = colors.tertiary)
                        }
                        Text("Edit", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    }

                    Text("Concurrent Downloads: ${settings.concurrentDownloads}", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                    Slider(
                        value = settings.concurrentDownloads.toFloat(),
                        onValueChange = { onConcurrent(it.toInt().coerceIn(1, 5)) },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(thumbColor = colors.tertiary, activeTrackColor = colors.primary)
                    )

                    ToggleRow("Wi-Fi Only Downloads", settings.wifiOnly, onWifiOnly)
                    ToggleRow("Download Notifications", settings.notificationsEnabled, onNotifications)
                }
            }
        }

        // Optional API Configuration & Live Backend Status (zero hardcoded secrets!)
        item {
            GlassCard(cornerRadius = 20.dp, padding = PaddingValues(16.dp), onClick = { showApiDialog = true }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.tertiary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("API & FastAPI Backend", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                Text("Optional Render URL, YouTube key & Meta token", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            }
                        }
                        Text("Configure", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    }
                    when (backendStatus) {
                        is BackendConnectionStatus.Connected -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Online v${backendStatus.version} (${backendStatus.latencyMs}ms) · IG: ${backendStatus.instagramMode} · YT: ${backendStatus.youtubeMode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onTestBackend) { Text("Re-test", color = colors.tertiary) }
                            }
                        }
                        is BackendConnectionStatus.Testing -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.tertiary)
                                Spacer(Modifier.width(8.dp))
                                Text("Testing backend connection…", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            }
                        }
                        is BackendConnectionStatus.Failed -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Offline: ${backendStatus.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.error,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onTestBackend) { Text("Retry", color = colors.tertiary) }
                            }
                        }
                        BackendConnectionStatus.NotConfigured -> {
                            Text(
                                "Direct mode active · Meta v25.0 tokenless oEmbed & YouTube oEmbed enabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceMuted
                            )
                        }
                    }
                }
            }
        }

        // Storage & Data
        item {
            GlassCard(cornerRadius = 20.dp, padding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Storage & Data", Icons.Rounded.DeleteSweep)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onClearCache() }.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Clear Cache", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                        Text(TextTools.formatBytes(cacheSizeBytes), style = MaterialTheme.typography.labelLarge, color = colors.tertiary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onClearHistory() }.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Clear Download & Link History", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                        Text("Clear", style = MaterialTheme.typography.labelLarge, color = colors.error)
                    }
                }
            }
        }

        // Updates & About
        item {
            GlassCard(cornerRadius = 20.dp, padding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Updates & Info", Icons.Rounded.Info)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !checkingUpdate) { onCheckUpdates() }.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Check for Updates", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                        }
                        if (checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.tertiary)
                        } else {
                            Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelLarge, color = colors.tertiary)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().clickable { showPrivacyDialog = true }.padding(vertical = 6.dp)) {
                        Icon(Icons.Rounded.Policy, contentDescription = null, tint = colors.onSurfaceMuted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Privacy Policy", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                    }
                    Row(modifier = Modifier.fillMaxWidth().clickable { showLicensesDialog = true }.padding(vertical = 6.dp)) {
                        Text("Open-Source Licenses", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showAboutDialog = true }.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("About VYLO", style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                        Text("By ${BuildConfig.APP_DEVELOPER}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                    }
                }
            }
        }
    }

    // Download Directory Dialog
    if (showDirDialog) {
        var dir by remember { mutableStateOf(settings.downloadDirectoryLabel) }
        AlertDialog(
            onDismissRequest = { showDirDialog = false },
            containerColor = colors.surface,
            title = { Text("Download Directory", color = colors.onBackground) },
            text = {
                OutlinedTextField(
                    value = dir,
                    onValueChange = { dir = it },
                    label = { Text("Relative folder under storage") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary)
                )
            },
            confirmButton = {
                TextButton(onClick = { onDownloadDir(dir); showDirDialog = false }) { Text("Save", color = colors.primary) }
            },
            dismissButton = { TextButton(onClick = { showDirDialog = false }) { Text("Cancel", color = colors.onSurfaceMuted) } }
        )
    }

    // Optional API & Backend Config Dialog
    if (showApiDialog) {
        var ytKey by remember { mutableStateOf(settings.youtubeApiKey) }
        var igToken by remember { mutableStateOf(settings.instagramAccessToken) }
        var backend by remember { mutableStateOf(settings.authorizedBackendUrl) }
        var repo by remember { mutableStateOf(settings.githubUpdateRepo) }
        AlertDialog(
            onDismissRequest = { showApiDialog = false },
            containerColor = colors.surface,
            title = { Text("API & Update Configuration", color = colors.onBackground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Stored locally on-device only. Never hardcoded inside the APK. Leave blank to use standard public oEmbed & direct HTTPS links.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceMuted
                    )
                    OutlinedTextField(value = ytKey, onValueChange = { ytKey = it }, label = { Text("YouTube Data API v3 Key") }, singleLine = true)
                    OutlinedTextField(value = igToken, onValueChange = { igToken = it }, label = { Text("Meta oEmbed Access Token") }, singleLine = true)
                    OutlinedTextField(value = backend, onValueChange = { backend = it }, label = { Text("Authorized Backend HTTPS URL") }, singleLine = true)
                    OutlinedTextField(value = repo, onValueChange = { repo = it }, label = { Text("GitHub Update Repo (owner/repo)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onYoutubeKey(ytKey)
                    onInstagramToken(igToken)
                    onBackendUrl(backend)
                    onGithubRepo(repo)
                    showApiDialog = false
                }) { Text("Save", color = colors.primary) }
            },
            dismissButton = { TextButton(onClick = { showApiDialog = false }) { Text("Cancel", color = colors.onSurfaceMuted) } }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = colors.surface,
            title = { Text("Privacy Policy", color = colors.onBackground) },
            text = {
                Text(
                    "VYLO collects zero personal data, includes no trackers, no analytics SDKs, and no advertisements. " +
                        "Clipboard content is read strictly after you tap Paste Link. All optional API keys and download history stay locally on your device. " +
                        "VYLO uses HTTPS exclusively and never bypasses authentication, DRM, or platform restrictions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close", color = colors.primary) } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = colors.surface,
            title = { Text("Open-Source Licenses", color = colors.onBackground) },
            text = {
                Text(
                    "• Jetpack Compose, Material 3, Room, DataStore, WorkManager, Media3 — Apache 2.0\n" +
                        "• Kotlin Coroutines & Koin DI — Apache 2.0\n" +
                        "• OkHttp, Retrofit, Gson, Coil — Apache 2.0\n" +
                        "• jump3r (pure-Java LAME MP3 encoder) — LGPL v2.1+\n\n" +
                        "Full license notices are available in the project repository.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close", color = colors.primary) } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = colors.surface,
            title = { Text("VYLO – Media Downloader", color = colors.onBackground) },
            text = {
                Text(
                    "Version: ${BuildConfig.VERSION_NAME}\n" +
                        "Package: ${BuildConfig.APPLICATION_ID}\n" +
                        "Developer: ${BuildConfig.APP_DEVELOPER}\n" +
                        "Tagline: ${BuildConfig.APP_TAGLINE}\n\n" +
                        "Built natively with Kotlin, Jetpack Compose, Material 3, Media3, Room, WorkManager, and OkHttp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Done", color = colors.primary) } }
        )
    }

    // Verified Update Check Dialog
    updateResult?.let { result ->
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            containerColor = colors.surface,
            title = {
                Text(
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable -> "Update Available: v${result.version}"
                        is UpdateCheckResult.UpToDate -> "You're Up to Date"
                        is UpdateCheckResult.Error -> "Update Check"
                    },
                    color = colors.onBackground
                )
            },
            text = {
                Text(
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable -> result.releaseNotes
                        is UpdateCheckResult.UpToDate -> "VYLO v${result.currentVersion} is the latest verified stable release."
                        is UpdateCheckResult.Error -> result.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            },
            confirmButton = {
                if (result is UpdateCheckResult.UpdateAvailable) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.htmlUrl)))
                        }
                        onDismissUpdate()
                    }) { Text("Open Release", color = colors.primary) }
                } else {
                    TextButton(onClick = onDismissUpdate) { Text("OK", color = colors.primary) }
                }
            },
            dismissButton = {
                if (result is UpdateCheckResult.UpdateAvailable) {
                    TextButton(onClick = onDismissUpdate) { Text("Later", color = colors.onSurfaceMuted) }
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val colors = LocalVyloColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalVyloColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.primary,
                uncheckedTrackColor = colors.surfaceVariant
            )
        )
    }
}
