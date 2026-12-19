package com.vylo.downloader.engine

import com.vylo.core.VersionComparator
import com.vylo.downloader.BuildConfig
import com.vylo.downloader.update.UpdateCheckResult
import com.vylo.downloader.update.UpdateManager
import kotlinx.coroutines.delay

data class EngineStatusInfo(
    val engineName: String = "VYLO Native Media Engine",
    val engineVersion: String = BuildConfig.VERSION_NAME,
    val media3Version: String = "1.4.0",
    val mp3EncoderName: String = "jump3r LAME 1.0.5 (LGPL v2.1+)",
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

/**
 * Independent engine version & maintenance manager:
 * - Tracks native engine version, Media3/jump3r components, and ARM64 ABI compatibility
 * - Retries transient network errors automatically
 * - Blocks engine replacement while active downloads are running
 */
class EngineVersionManager(
    private val mediaEngine: NativeMediaEngine,
    private val updateManager: UpdateManager
) {
    fun currentStatus(activeDownloadCount: Int): EngineStatusInfo {
        val abis = mediaEngine.supportedAbis()
        val arm64 = mediaEngine.isArm64Device()
        val encoders = mediaEngine.listAvailableEncoders()
        val diag = buildString {
            append(if (arm64) "ARM64 optimized" else "ABI: ${abis.firstOrNull() ?: "universal"}")
            append(" · ${encoders.size} hardware/OS codecs ready")
            if (activeDownloadCount > 0) append(" · Locked during $activeDownloadCount active transfer(s)")
        }
        return EngineStatusInfo(
            primaryAbi = abis.firstOrNull() ?: "unknown",
            isArm64 = arm64,
            encoderCount = encoders.size,
            updateBlockedByActiveDownloads = activeDownloadCount > 0,
            diagnosticMessage = diag
        )
    }

    suspend fun checkUpstreamEngineUpdate(activeDownloadCount: Int): EngineUpdateCheckResult {
        if (activeDownloadCount > 0) {
            return EngineUpdateCheckResult.BlockedActiveDownloads(activeDownloadCount)
        }
        // Retry transient network errors up to 2 times
        var lastError = "Unable to verify upstream engine release."
        repeat(3) { attempt ->
            when (val res = updateManager.checkForUpdates(BuildConfig.VERSION_NAME, BuildConfig.GITHUB_UPDATE_REPO)) {
                is UpdateCheckResult.UpToDate -> return EngineUpdateCheckResult.UpToDate(res.currentVersion)
                is UpdateCheckResult.UpdateAvailable -> {
                    return if (VersionComparator.isNewer(BuildConfig.VERSION_NAME, res.version)) {
                        EngineUpdateCheckResult.UpdateAvailable(res.version, res.releaseNotes, res.htmlUrl)
                    } else {
                        EngineUpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                    }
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
