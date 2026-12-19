package com.vylo.downloader.engine

import com.vylo.downloader.BuildConfig
import com.vylo.downloader.update.UpdateCheckResult
import com.vylo.downloader.update.UpdateManager
import kotlinx.coroutines.delay

data class EngineStatusInfo(
    val engineName: String = "VYLO Seal Engine (youtubedl-android + FFmpeg)",
    val engineVersion: String = BuildConfig.VERSION_NAME,
    val media3Version: String = "1.4.0",
    val mp3EncoderName: String = "FFmpeg 0.18.1 + jump3r LAME 1.0.5",
    val ytDlpVersion: String = "initializing",
    val ffmpegReady: Boolean = false,
    val primaryAbi: String,
    val isArm64: Boolean,
    val encoderCount: Int,
    val updateBlockedByActiveDownloads: Boolean,
    val diagnosticMessage: String
)

sealed class EngineUpdateCheckResult {
    data class UpToDate(val version: String) : EngineUpdateCheckResult()
    data class UpdateAvailable(val newVersion: String, val notes: String, val htmlUrl: String) : EngineUpdateCheckResult()
    data class BlockedActiveDownloads(val activeCount: Int) : EngineUpdateCheckResult()
    data class Failed(val message: String) : EngineUpdateCheckResult()
}

class EngineVersionManager(
    private val mediaEngine: NativeMediaEngine,
    private val updateManager: UpdateManager,
    private val sealEngine: SealEngine
) {
    fun currentStatus(activeDownloadCount: Int): EngineStatusInfo {
        val abis = mediaEngine.supportedAbis()
        val arm64 = mediaEngine.isArm64Device()
        val encoders = mediaEngine.listAvailableEncoders()
        val sealState = sealEngine.state.value
        val (ytVer, ffOk, sealMsg) = when (sealState) {
            is SealEngineState.Ready -> Triple(sealState.ytDlpVersion, sealState.ffmpegReady, sealState.initLog)
            is SealEngineState.Initializing -> Triple("initializing…", false, "Extracting Python/yt-dlp/FFmpeg…")
            is SealEngineState.Error -> Triple("error", false, "Init failed: ${sealState.message}")
            SealEngineState.Idle -> Triple("pending", false, "Waiting for first use")
        }
        val diag = buildString {
            append(sealMsg)
            append(" · ")
            append(if (arm64) "ARM64" else abis.firstOrNull() ?: "universal")
            append(" · ${encoders.size} codecs")
            if (activeDownloadCount > 0) append(" · Locked during $activeDownloadCount transfer(s)")
        }
        return EngineStatusInfo(
            ytDlpVersion = ytVer,
            ffmpegReady = ffOk,
            primaryAbi = abis.firstOrNull() ?: "unknown",
            isArm64 = arm64,
            encoderCount = encoders.size,
            updateBlockedByActiveDownloads = activeDownloadCount > 0,
            diagnosticMessage = diag
        )
    }

    suspend fun updateNativeEngine(activeDownloadCount: Int): Result<String> =
        sealEngine.updateEngine(activeDownloadCount)

    suspend fun checkUpstreamEngineUpdate(activeDownloadCount: Int): EngineUpdateCheckResult {
        if (activeDownloadCount > 0) {
            return EngineUpdateCheckResult.BlockedActiveDownloads(activeDownloadCount)
        }
        var lastError = "Unable to verify upstream release."
        repeat(3) { attempt ->
            when (val res = updateManager.checkForUpdates(BuildConfig.VERSION_NAME, BuildConfig.GITHUB_UPDATE_REPO)) {
                is UpdateCheckResult.UpToDate -> return EngineUpdateCheckResult.UpToDate(res.currentVersion)
                is UpdateCheckResult.UpdateAvailable -> {
                    return EngineUpdateCheckResult.UpdateAvailable(res.version, res.releaseNotes, res.htmlUrl)
                }
                is UpdateCheckResult.Error -> {
                    lastError = res.message
                    if (attempt < 2) delay(400L * (attempt + 1))
                }
            }
        }
        return EngineUpdateCheckResult.Failed(lastError)
    }
}
