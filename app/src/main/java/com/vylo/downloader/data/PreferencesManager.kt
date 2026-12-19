package com.vylo.downloader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vylo.core.AudioQuality
import com.vylo.core.VideoQuality
import com.vylo.downloader.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vyloDataStore: DataStore<Preferences> by preferencesDataStore(name = "vylo_settings")

enum class AppThemePalette(val label: String, val isLightDefault: Boolean = false) {
    MIDNIGHT_PURPLE("Midnight Purple"),
    OCEAN_BLUE("Ocean Blue"),
    NEON_PINK("Neon Pink"),
    EMERALD_GREEN("Emerald Green"),
    SUNSET_ORANGE("Sunset Orange"),
    AURORA_GRADIENT("Aurora Gradient"),
    AMOLED_BLACK("AMOLED Black"),
    PURE_LIGHT("Pure Light", isLightDefault = true)
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class AnimationIntensity(val label: String, val factor: Float) {
    SUBTLE("Subtle", 0.5f),
    BALANCED("Balanced", 1.0f),
    DYNAMIC("Dynamic", 1.35f)
}

data class UserSettings(
    val themePalette: AppThemePalette = AppThemePalette.MIDNIGHT_PURPLE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val bubblesEnabled: Boolean = true,
    val glassEffectsEnabled: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val defaultVideoQuality: VideoQuality = VideoQuality.P1080,
    val defaultAudioQuality: AudioQuality = AudioQuality.KBPS_192,
    val downloadDirectoryLabel: String = "Download/VYLO",
    val concurrentDownloads: Int = 2,
    val wifiOnly: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val githubUpdateRepo: String = BuildConfig.GITHUB_UPDATE_REPO,
    val youtubeApiKey: String = "",
    val instagramAccessToken: String = "",
    val authorizedBackendUrl: String = BuildConfig.DEFAULT_BACKEND_URL
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BUBBLES_ENABLED = booleanPreferencesKey("bubbles_enabled")
        val GLASS_EFFECTS = booleanPreferencesKey("glass_effects")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val DEFAULT_AUDIO_QUALITY = intPreferencesKey("default_audio_quality")
        val DOWNLOAD_DIR = stringPreferencesKey("download_dir")
        val CONCURRENT_DOWNLOADS = intPreferencesKey("concurrent_downloads")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val INSTAGRAM_TOKEN = stringPreferencesKey("instagram_token")
        val AUTHORIZED_BACKEND = stringPreferencesKey("authorized_backend")
    }

    val settings: Flow<UserSettings> = context.vyloDataStore.data.map { prefs ->
        UserSettings(
            themePalette = prefs[Keys.THEME_PALETTE]?.let { runCatching { AppThemePalette.valueOf(it) }.getOrNull() }
                ?: AppThemePalette.MIDNIGHT_PURPLE,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            bubblesEnabled = prefs[Keys.BUBBLES_ENABLED] ?: true,
            glassEffectsEnabled = prefs[Keys.GLASS_EFFECTS] ?: true,
            animationIntensity = prefs[Keys.ANIMATION_INTENSITY]?.let { runCatching { AnimationIntensity.valueOf(it) }.getOrNull() }
                ?: AnimationIntensity.BALANCED,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            defaultVideoQuality = prefs[Keys.DEFAULT_VIDEO_QUALITY]?.let { runCatching { VideoQuality.valueOf(it) }.getOrNull() }
                ?: VideoQuality.P1080,
            defaultAudioQuality = prefs[Keys.DEFAULT_AUDIO_QUALITY]?.let { AudioQuality.fromKbps(it) }
                ?: AudioQuality.KBPS_192,
            downloadDirectoryLabel = prefs[Keys.DOWNLOAD_DIR] ?: "Download/VYLO",
            concurrentDownloads = (prefs[Keys.CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 5),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            githubUpdateRepo = prefs[Keys.GITHUB_REPO]?.ifBlank { BuildConfig.GITHUB_UPDATE_REPO }
                ?: BuildConfig.GITHUB_UPDATE_REPO,
            youtubeApiKey = prefs[Keys.YOUTUBE_API_KEY] ?: "",
            instagramAccessToken = prefs[Keys.INSTAGRAM_TOKEN] ?: "",
            authorizedBackendUrl = prefs[Keys.AUTHORIZED_BACKEND]?.ifBlank { BuildConfig.DEFAULT_BACKEND_URL }
                ?: BuildConfig.DEFAULT_BACKEND_URL
        )
    }

    suspend fun setThemePalette(palette: AppThemePalette) = context.vyloDataStore.edit { it[Keys.THEME_PALETTE] = palette.name }
    suspend fun setThemeMode(mode: ThemeMode) = context.vyloDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setBubblesEnabled(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.BUBBLES_ENABLED] = enabled }
    suspend fun setGlassEffectsEnabled(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.GLASS_EFFECTS] = enabled }
    suspend fun setAnimationIntensity(intensity: AnimationIntensity) = context.vyloDataStore.edit { it[Keys.ANIMATION_INTENSITY] = intensity.name }
    suspend fun setReducedMotion(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    suspend fun setHapticsEnabled(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setDefaultVideoQuality(q: VideoQuality) = context.vyloDataStore.edit { it[Keys.DEFAULT_VIDEO_QUALITY] = q.name }
    suspend fun setDefaultAudioQuality(q: AudioQuality) = context.vyloDataStore.edit { it[Keys.DEFAULT_AUDIO_QUALITY] = q.kbps }
    suspend fun setDownloadDirectory(dir: String) = context.vyloDataStore.edit { it[Keys.DOWNLOAD_DIR] = dir.ifBlank { "Download/VYLO" } }
    suspend fun setConcurrentDownloads(limit: Int) = context.vyloDataStore.edit { it[Keys.CONCURRENT_DOWNLOADS] = limit.coerceIn(1, 5) }
    suspend fun setWifiOnly(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.vyloDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setGithubUpdateRepo(repo: String) = context.vyloDataStore.edit { it[Keys.GITHUB_REPO] = repo.trim() }
    suspend fun setYoutubeApiKey(key: String) = context.vyloDataStore.edit { it[Keys.YOUTUBE_API_KEY] = key.trim() }
    suspend fun setInstagramAccessToken(token: String) = context.vyloDataStore.edit { it[Keys.INSTAGRAM_TOKEN] = token.trim() }
    suspend fun setAuthorizedBackendUrl(url: String) = context.vyloDataStore.edit { it[Keys.AUTHORIZED_BACKEND] = url.trim().trimEnd('/') }
}
