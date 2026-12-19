package com.vylo.downloader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.AudioQuality
import com.vylo.core.DownloadStatus
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.ParsedLink
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.core.VideoQuality
import com.vylo.downloader.BuildConfig
import com.vylo.downloader.converter.AudioExportFormat
import com.vylo.downloader.converter.ConversionResult
import com.vylo.downloader.converter.MediaConverter
import com.vylo.downloader.converter.MediaTechnicalInfo
import com.vylo.downloader.data.AnalysisHistoryDao
import com.vylo.downloader.data.AnalysisHistoryEntity
import com.vylo.downloader.data.AnimationIntensity
import com.vylo.downloader.data.AppThemePalette
import com.vylo.downloader.data.DownloadDao
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.data.PreferencesManager
import com.vylo.downloader.data.ThemeMode
import com.vylo.downloader.data.UserSettings
import com.vylo.downloader.download.DownloadEngine
import com.vylo.downloader.download.EnqueueResult
import com.vylo.downloader.engine.EngineStatusInfo
import com.vylo.downloader.engine.EngineVersionManager
import com.vylo.downloader.parser.LinkAnalyzer
import com.vylo.downloader.player.MediaPlayerController
import com.vylo.downloader.player.PlaybackUiState
import com.vylo.downloader.provider.authorized.AuthorizedBackendClient
import com.vylo.downloader.provider.authorized.BackendConnectionStatus
import com.vylo.downloader.storage.StorageManager
import com.vylo.downloader.update.ApkDownloadState
import com.vylo.downloader.update.UpdateCheckResult
import com.vylo.downloader.update.UpdateManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed class ConverterUiState {
    data object Idle : ConverterUiState()
    data class Working(val label: String, val progress: Float) : ConverterUiState()
    data class Done(val fileName: String, val sizeBytes: Long) : ConverterUiState()
    data class Error(val message: String) : ConverterUiState()
}

data class HomeUiState(
    val urlInput: String = "",
    val detectedLink: ParsedLink? = null,
    val isAnalyzing: Boolean = false,
    val analysisError: AnalysisError? = null,
    val previewMetadata: MediaItemMetadata? = null,
    val duplicateCandidate: Pair<MediaItemMetadata, MediaFormatOption>? = null
)

class MainViewModel(
    private val preferencesManager: PreferencesManager,
    private val downloadDao: DownloadDao,
    private val historyDao: AnalysisHistoryDao,
    private val linkAnalyzer: LinkAnalyzer,
    private val downloadEngine: DownloadEngine,
    val storageManager: StorageManager,
    private val mediaConverter: MediaConverter,
    private val updateManager: UpdateManager,
    val playerController: MediaPlayerController,
    private val backendClient: AuthorizedBackendClient,
    private val engineVersionManager: EngineVersionManager
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferencesManager.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val allDownloads: StateFlow<List<DownloadEntity>> = downloadDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedMedia: StateFlow<List<DownloadEntity>> = downloadDao.observeCompleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDownloadCount: StateFlow<Int> = allDownloads
        .map { list -> list.count { it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentHistory: StateFlow<List<AnalysisHistoryEntity>> = historyDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _converterState = MutableStateFlow<ConverterUiState>(ConverterUiState.Idle)
    val converterState: StateFlow<ConverterUiState> = _converterState.asStateFlow()

    private val _inspectedInfo = MutableStateFlow<MediaTechnicalInfo?>(null)
    val inspectedInfo: StateFlow<MediaTechnicalInfo?> = _inspectedInfo.asStateFlow()

    private val _updateResult = MutableStateFlow<UpdateCheckResult?>(null)
    val updateResult: StateFlow<UpdateCheckResult?> = _updateResult.asStateFlow()

    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    private val _backendStatus = MutableStateFlow<BackendConnectionStatus>(BackendConnectionStatus.NotConfigured)
    val backendStatus: StateFlow<BackendConnectionStatus> = _backendStatus.asStateFlow()

    private val _apkDownloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val apkDownloadState: StateFlow<ApkDownloadState> = _apkDownloadState.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    init {
        refreshCacheSize()
        // Resume queued items if any survived app restart
        downloadEngine.triggerQueueProcessing()
        // Auto-initialize configured backend health & silent GitHub Release check
        viewModelScope.launch {
            val url = preferencesManager.settings.first().authorizedBackendUrl
            if (url.isNotBlank()) testBackendConnection(url, silent = true)
        }
        viewModelScope.launch {
            val res = updateManager.checkForUpdates(BuildConfig.VERSION_NAME, BuildConfig.GITHUB_UPDATE_REPO)
            if (res is UpdateCheckResult.UpdateAvailable) {
                _updateResult.value = res
            }
        }
    }

    fun onUrlChanged(input: String) {
        val detected = if (input.isNotBlank()) linkAnalyzer.detect(input) else null
        _homeState.value = _homeState.value.copy(
            urlInput = input,
            detectedLink = detected,
            analysisError = null
        )
    }

    fun clearUrl() {
        _homeState.value = _homeState.value.copy(
            urlInput = "",
            detectedLink = null,
            analysisError = null
        )
    }

    fun handleIncomingSharedText(text: String) {
        if (text.isBlank()) return
        val detected = linkAnalyzer.detect(text)
        val display = detected?.normalizedUrl ?: text.trim()
        _homeState.value = _homeState.value.copy(
            urlInput = display,
            detectedLink = detected,
            analysisError = null
        )
        if (detected != null && detected.platform != Platform.UNKNOWN) {
            analyzeCurrentUrl()
        }
    }

    fun analyzeCurrentUrl() {
        val url = _homeState.value.urlInput.trim()
        if (url.isBlank()) {
            _homeState.value = _homeState.value.copy(analysisError = AnalysisError.EmptyUrl)
            return
        }
        viewModelScope.launch {
            _homeState.value = _homeState.value.copy(isAnalyzing = true, analysisError = null)
            val currentSettings = settings.first()
            when (val result = linkAnalyzer.analyze(url, currentSettings)) {
                is AnalysisResult.Success -> {
                    val meta = result.metadata
                    _homeState.value = _homeState.value.copy(
                        isAnalyzing = false,
                        previewMetadata = meta,
                        analysisError = null
                    )
                    historyDao.upsert(
                        AnalysisHistoryEntity(
                            id = UUID.randomUUID().toString(),
                            sourceUrl = meta.canonicalUrl,
                            title = meta.title,
                            platform = meta.platform.name,
                            creatorName = meta.creatorName,
                            thumbnailUrl = meta.thumbnailUrl,
                            caption = meta.caption ?: meta.description,
                            hashtagsJoined = meta.hashtags.joinToString(" ")
                        )
                    )
                }
                is AnalysisResult.Failure -> {
                    _homeState.value = _homeState.value.copy(
                        isAnalyzing = false,
                        analysisError = result.error
                    )
                }
            }
        }
    }

    fun dismissPreviewSheet() {
        _homeState.value = _homeState.value.copy(previewMetadata = null)
    }

    fun dismissError() {
        _homeState.value = _homeState.value.copy(analysisError = null)
    }

    fun dismissDuplicateDialog() {
        _homeState.value = _homeState.value.copy(duplicateCandidate = null)
    }

    fun downloadFormat(meta: MediaItemMetadata, format: MediaFormatOption, allowDuplicate: Boolean = false) {
        viewModelScope.launch {
            when (
                val res = downloadEngine.enqueueFormat(
                    sourceUrl = meta.canonicalUrl,
                    title = meta.title,
                    platform = meta.platform,
                    creatorName = meta.creatorName,
                    thumbnailUrl = meta.thumbnailUrl ?: meta.coverUrl,
                    durationSeconds = meta.durationSeconds,
                    format = format,
                    allowDuplicate = allowDuplicate
                )
            ) {
                is EnqueueResult.Enqueued -> {
                    _homeState.value = _homeState.value.copy(duplicateCandidate = null)
                    emitToast("Added to queue: ${res.entity.fileName}")
                }
                is EnqueueResult.Duplicate -> {
                    _homeState.value = _homeState.value.copy(duplicateCandidate = meta to format)
                }
                is EnqueueResult.Error -> emitToast(res.message)
            }
        }
    }

    fun currentEngineStatus(): EngineStatusInfo =
        engineVersionManager.currentStatus(downloadEngine.activeTransferCount())

    fun extractAudioFromAuthorizedVideo(
        meta: MediaItemMetadata,
        videoFormat: MediaFormatOption,
        audioFormat: AudioExportFormat,
        quality: AudioQuality
    ) {
        viewModelScope.launch {
            when (
                val res = downloadEngine.enqueueAutoAudioExtraction(
                    sourceUrl = meta.canonicalUrl,
                    title = meta.title,
                    platform = meta.platform,
                    creatorName = meta.creatorName,
                    thumbnailUrl = meta.thumbnailUrl ?: meta.coverUrl,
                    durationSeconds = meta.durationSeconds,
                    videoFormat = videoFormat,
                    targetFormat = audioFormat,
                    quality = quality
                )
            ) {
                is EnqueueResult.Enqueued -> {
                    emitToast("Downloading & converting to ${audioFormat.label} (${quality.kbps} kbps)…")
                }
                is EnqueueResult.Error -> emitToast(res.message)
                is EnqueueResult.Duplicate -> Unit
            }
        }
    }

    fun pauseDownload(id: String) = viewModelScope.launch { downloadEngine.pause(id) }
    fun resumeDownload(id: String) = viewModelScope.launch { downloadEngine.resume(id) }
    fun retryDownload(id: String) = viewModelScope.launch { downloadEngine.retry(id) }
    fun cancelDownload(id: String) = viewModelScope.launch { downloadEngine.cancel(id) }

    fun deleteDownload(entity: DownloadEntity, deleteFile: Boolean) = viewModelScope.launch {
        downloadEngine.deleteEntry(entity, deleteFile)
        emitToast(if (deleteFile) "Deleted file & entry" else "Removed from list")
    }

    fun renameMedia(entity: DownloadEntity, newBaseName: String) = viewModelScope.launch {
        val safe = TextTools.sanitizeFilename(newBaseName, entity.extension)
        val ok = if (entity.contentUri != null) {
            storageManager.renameMediaEntry(entity.contentUri, safe)
        } else true
        downloadDao.rename(entity.id, safe, safe.substringBeforeLast('.'))
        emitToast(if (ok) "Renamed to $safe" else "Updated title (storage rename restricted by OS)")
    }

    fun convertLocalMedia(uri: Uri, targetFormat: AudioExportFormat, quality: AudioQuality, baseName: String) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Working("Converting to ${targetFormat.label} (${quality.kbps} kbps)…", 0f)
            when (
                val result = mediaConverter.convertToAudio(
                    sourceUri = uri,
                    outputBaseName = baseName,
                    targetFormat = targetFormat,
                    quality = quality,
                    onProgress = { p ->
                        _converterState.value = ConverterUiState.Working(
                            "Converting to ${targetFormat.label} (${quality.kbps} kbps)…",
                            p
                        )
                    }
                )
            ) {
                is ConversionResult.Success -> {
                    _converterState.value = ConverterUiState.Done(result.fileName, result.sizeBytes)
                    emitToast("Saved ${result.fileName} to Download/VYLO/Music")
                }
                is ConversionResult.Failure -> {
                    _converterState.value = ConverterUiState.Error(result.message)
                }
            }
        }
    }

    fun extractVideoFrame(uri: Uri, timestampMs: Long, baseName: String) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Working("Extracting video frame…", 0.5f)
            when (val result = mediaConverter.extractFrame(uri, timestampMs, baseName, asPng = true)) {
                is ConversionResult.Success -> {
                    _converterState.value = ConverterUiState.Done(result.fileName, result.sizeBytes)
                    emitToast("Saved frame ${result.fileName} to Download/VYLO/Images")
                }
                is ConversionResult.Failure -> {
                    _converterState.value = ConverterUiState.Error(result.message)
                }
            }
        }
    }

    fun inspectLocalMedia(uri: Uri) {
        viewModelScope.launch {
            _inspectedInfo.value = mediaConverter.inspectMedia(uri)
        }
    }

    fun resetConverterState() {
        _converterState.value = ConverterUiState.Idle
    }

    // Settings updates
    fun setThemePalette(p: AppThemePalette) = viewModelScope.launch { preferencesManager.setThemePalette(p) }
    fun setThemeMode(m: ThemeMode) = viewModelScope.launch { preferencesManager.setThemeMode(m) }
    fun setBubblesEnabled(v: Boolean) = viewModelScope.launch { preferencesManager.setBubblesEnabled(v) }
    fun setGlassEffectsEnabled(v: Boolean) = viewModelScope.launch { preferencesManager.setGlassEffectsEnabled(v) }
    fun setAnimationIntensity(v: AnimationIntensity) = viewModelScope.launch { preferencesManager.setAnimationIntensity(v) }
    fun setReducedMotion(v: Boolean) = viewModelScope.launch { preferencesManager.setReducedMotion(v) }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch { preferencesManager.setHapticsEnabled(v) }
    fun setDefaultVideoQuality(q: VideoQuality) = viewModelScope.launch { preferencesManager.setDefaultVideoQuality(q) }
    fun setDefaultAudioQuality(q: AudioQuality) = viewModelScope.launch { preferencesManager.setDefaultAudioQuality(q) }
    fun setDownloadDir(dir: String) = viewModelScope.launch { preferencesManager.setDownloadDirectory(dir) }
    fun setConcurrentDownloads(n: Int) = viewModelScope.launch { preferencesManager.setConcurrentDownloads(n) }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { preferencesManager.setWifiOnly(v) }
    fun setNotificationsEnabled(v: Boolean) = viewModelScope.launch { preferencesManager.setNotificationsEnabled(v) }
    fun setGithubRepo(repo: String) = viewModelScope.launch { preferencesManager.setGithubUpdateRepo(repo) }
    fun setYoutubeApiKey(key: String) = viewModelScope.launch { preferencesManager.setYoutubeApiKey(key) }
    fun setInstagramToken(token: String) = viewModelScope.launch { preferencesManager.setInstagramAccessToken(token) }
    fun setAuthorizedBackendUrl(url: String) = viewModelScope.launch {
        preferencesManager.setAuthorizedBackendUrl(url)
        if (url.isBlank()) {
            _backendStatus.value = BackendConnectionStatus.NotConfigured
        } else {
            testBackendConnection(url)
        }
    }

    fun testBackendConnection(urlOverride: String? = null, silent: Boolean = false) = viewModelScope.launch {
        val target = (urlOverride ?: settings.value.authorizedBackendUrl).trim()
        if (target.isBlank()) {
            _backendStatus.value = BackendConnectionStatus.NotConfigured
            return@launch
        }
        _backendStatus.value = BackendConnectionStatus.Testing
        val status = backendClient.checkHealth(target)
        _backendStatus.value = status
        if (!silent) {
            when (status) {
                is BackendConnectionStatus.Connected ->
                    emitToast("Smart engine connected (${status.latencyMs}ms)")
                is BackendConnectionStatus.Failed ->
                    emitToast("Engine offline — using direct official endpoints")
                else -> Unit
            }
        }
    }

    fun checkForUpdates() = viewModelScope.launch {
        _checkingUpdate.value = true
        _apkDownloadState.value = ApkDownloadState.Idle
        _updateResult.value = updateManager.checkForUpdates(BuildConfig.VERSION_NAME, BuildConfig.GITHUB_UPDATE_REPO)
        _checkingUpdate.value = false
    }

    fun downloadUpdateApk(context: android.content.Context, info: UpdateCheckResult.UpdateAvailable) {
        val url = info.apkDownloadUrl ?: return
        viewModelScope.launch {
            _apkDownloadState.value = ApkDownloadState.Downloading(0f, 0L, info.apkSizeBytes ?: -1L)
            val result = updateManager.downloadUpdateApk(
                context = context,
                downloadUrl = url,
                version = info.version,
                expectedSizeBytes = info.apkSizeBytes,
                onProgress = { pct, done, total ->
                    _apkDownloadState.value = ApkDownloadState.Downloading(pct, done, total)
                }
            )
            _apkDownloadState.value = result
        }
    }

    fun installDownloadedUpdate(context: android.content.Context, apkFile: java.io.File) {
        runCatching {
            context.startActivity(updateManager.createInstallIntent(context, apkFile))
        }.onFailure {
            emitToast("Enable 'Install unknown apps' permission for VYLO to update.")
        }
    }

    fun dismissUpdateDialog() {
        _updateResult.value = null
        _apkDownloadState.value = ApkDownloadState.Idle
    }

    fun refreshCacheSize() = viewModelScope.launch {
        _cacheSizeBytes.value = storageManager.getCacheSizeBytes()
    }

    fun clearCache() = viewModelScope.launch {
        val cleared = storageManager.clearCache()
        _cacheSizeBytes.value = storageManager.getCacheSizeBytes()
        emitToast("Cleared ${TextTools.formatBytes(cleared)} of cache")
    }

    fun clearHistory() = viewModelScope.launch {
        downloadDao.clearHistory()
        historyDao.clearAll()
        emitToast("Cleared download & link history")
    }

    fun emitToast(message: String) {
        _toast.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}
