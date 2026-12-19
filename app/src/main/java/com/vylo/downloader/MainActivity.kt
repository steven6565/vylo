package com.vylo.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vylo.downloader.theme.LocalVyloColors
import com.vylo.downloader.theme.LocalVyloVisualPrefs
import com.vylo.downloader.theme.VyloTheme
import com.vylo.downloader.ui.MainViewModel
import com.vylo.downloader.ui.components.AnimatedMeshBackground
import com.vylo.downloader.ui.components.FloatingBottomNavBar
import com.vylo.downloader.ui.components.VyloTab
import com.vylo.downloader.ui.downloads.DownloadsScreen
import com.vylo.downloader.ui.home.HomeScreen
import com.vylo.downloader.ui.library.LibraryScreen
import com.vylo.downloader.ui.settings.SettingsScreen
import com.vylo.downloader.ui.sheet.MediaPreviewSheet
import com.vylo.downloader.ui.splash.VyloSplashScreen
import com.vylo.downloader.ui.tools.ToolsScreen
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModel()

    private val notificationPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* graceful noop */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            VyloTheme(settings = settings) {
                VyloAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!shared.isNullOrBlank()) viewModel.handleIncomingSharedText(shared)
                }
            }
            Intent.ACTION_VIEW -> {
                val data = intent.dataString
                if (!data.isNullOrBlank()) viewModel.handleIncomingSharedText(data)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun VyloAppRoot(viewModel: MainViewModel) {
    val colors = LocalVyloColors.current
    val visuals = LocalVyloVisualPrefs.current

    val settings by viewModel.settings.collectAsState()
    val homeState by viewModel.homeState.collectAsState()
    val allDownloads by viewModel.allDownloads.collectAsState()
    val completedMedia by viewModel.completedMedia.collectAsState()
    val activeCount by viewModel.activeDownloadCount.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val converterState by viewModel.converterState.collectAsState()
    val inspectedInfo by viewModel.inspectedInfo.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val checkingUpdate by viewModel.checkingUpdate.collectAsState()
    val updateResult by viewModel.updateResult.collectAsState()
    val backendStatus by viewModel.backendStatus.collectAsState()

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var selectedTab by rememberSaveable { mutableStateOf(VyloTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (showSplash) {
        VyloSplashScreen(onFinished = { showSplash = false })
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedMeshBackground()

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 90.dp)
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding() * 0f)) {
                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(if (visuals.reducedMotion) 0 else 240),
                    label = "tabFade"
                ) { tab ->
                when (tab) {
                    VyloTab.HOME -> HomeScreen(
                        state = homeState,
                        recentDownloads = allDownloads,
                        onUrlChanged = viewModel::onUrlChanged,
                        onClearUrl = viewModel::clearUrl,
                        onAnalyze = viewModel::analyzeCurrentUrl,
                        onDismissError = viewModel::dismissError,
                        onNavigateTab = { selectedTab = it },
                        onToast = viewModel::emitToast
                    )
                    VyloTab.DOWNLOADS -> DownloadsScreen(
                        downloads = allDownloads,
                        storageManager = viewModel.storageManager,
                        onPause = viewModel::pauseDownload,
                        onResume = viewModel::resumeDownload,
                        onRetry = viewModel::retryDownload,
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteDownload,
                        onPlayMedia = { dl ->
                            dl.contentUri?.let { uri ->
                                viewModel.playerController.play(uri, dl.title, dl.mimeType.startsWith("video/"))
                                selectedTab = VyloTab.LIBRARY
                            }
                        }
                    )
                    VyloTab.LIBRARY -> LibraryScreen(
                        media = completedMedia,
                        storageManager = viewModel.storageManager,
                        playerController = viewModel.playerController,
                        playbackState = playbackState,
                        onRename = viewModel::renameMedia,
                        onDelete = viewModel::deleteDownload,
                        onToast = viewModel::emitToast
                    )
                    VyloTab.TOOLS -> ToolsScreen(
                        defaultAudioQuality = settings.defaultAudioQuality,
                        converterState = converterState,
                        inspectedInfo = inspectedInfo,
                        onConvert = viewModel::convertLocalMedia,
                        onExtractFrame = viewModel::extractVideoFrame,
                        onInspectMedia = viewModel::inspectLocalMedia,
                        onResetConverter = viewModel::resetConverterState,
                        onNavigateTab = { selectedTab = it },
                        onToast = viewModel::emitToast
                    )
                    VyloTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        cacheSizeBytes = cacheSizeBytes,
                        checkingUpdate = checkingUpdate,
                        updateResult = updateResult,
                        onPalette = viewModel::setThemePalette,
                        onThemeMode = viewModel::setThemeMode,
                        onBubbles = viewModel::setBubblesEnabled,
                        onGlass = viewModel::setGlassEffectsEnabled,
                        onIntensity = viewModel::setAnimationIntensity,
                        onReducedMotion = viewModel::setReducedMotion,
                        onHaptics = viewModel::setHapticsEnabled,
                        onVideoQuality = viewModel::setDefaultVideoQuality,
                        onAudioQuality = viewModel::setDefaultAudioQuality,
                        onDownloadDir = viewModel::setDownloadDir,
                        onConcurrent = viewModel::setConcurrentDownloads,
                        onWifiOnly = viewModel::setWifiOnly,
                        onNotifications = viewModel::setNotificationsEnabled,
                        onGithubRepo = viewModel::setGithubRepo,
                        onYoutubeKey = viewModel::setYoutubeApiKey,
                        onInstagramToken = viewModel::setInstagramToken,
                        onBackendUrl = viewModel::setAuthorizedBackendUrl,
                        backendStatus = backendStatus,
                        onTestBackend = { viewModel.testBackendConnection() },
                        onClearCache = viewModel::clearCache,
                        onClearHistory = viewModel::clearHistory,
                        onCheckUpdates = viewModel::checkForUpdates,
                        onDismissUpdate = viewModel::dismissUpdateDialog
                    )
                }
            }
            }
        }

        FloatingBottomNavBar(
            selectedTab = selectedTab,
            activeDownloadCount = activeCount,
            onSelect = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Media Preview & Download Sheet
        homeState.previewMetadata?.let { meta ->
            MediaPreviewSheet(
                metadata = meta,
                onDismiss = viewModel::dismissPreviewSheet,
                onDownloadFormat = { fmt ->
                    viewModel.downloadFormat(meta, fmt)
                    viewModel.dismissPreviewSheet()
                    selectedTab = VyloTab.DOWNLOADS
                },
                onToast = viewModel::emitToast
            )
        }

        // Duplicate File Confirmation Dialog
        homeState.duplicateCandidate?.let { (meta, fmt) ->
            AlertDialog(
                onDismissRequest = viewModel::dismissDuplicateDialog,
                containerColor = colors.surface,
                title = { Text("Already Downloaded", color = colors.onBackground) },
                text = { Text("This exact media link is already in your queue or library. Download a duplicate copy anyway?", color = colors.onSurfaceMuted) },
                confirmButton = {
                    TextButton(onClick = { viewModel.downloadFormat(meta, fmt, allowDuplicate = true) }) {
                        Text("Download Again", color = colors.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissDuplicateDialog) {
                        Text("Cancel", color = colors.onSurfaceMuted)
                    }
                }
            )
        }
    }
}
