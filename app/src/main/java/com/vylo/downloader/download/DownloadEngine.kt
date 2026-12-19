package com.vylo.downloader.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vylo.downloader.R
import com.vylo.downloader.converter.AudioExportFormat
import com.vylo.downloader.converter.ConversionResult
import com.vylo.downloader.converter.MediaConverter
import com.vylo.downloader.data.DownloadDao
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.data.PreferencesManager
import com.vylo.downloader.engine.SealEngine
import com.vylo.core.AudioQuality
import com.vylo.core.DownloadStatus
import com.vylo.core.FormatCategory
import com.vylo.core.MediaCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaIntegrity
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.downloader.storage.StorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileOutputStream
import java.io.IOException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import androidx.core.app.NotificationCompat
import android.content.pm.ServiceInfo
import android.os.Build

sealed class EnqueueResult {
    data class Enqueued(val entity: DownloadEntity) : EnqueueResult()
    data class Duplicate(val existing: DownloadEntity) : EnqueueResult()
    data class Error(val message: String) : EnqueueResult()
}

/**
 * Production download engine supporting:
 * - Concurrent queue limits
 * - Real HTTP Range pause & resume with ETag validation
 * - Duplicate URL detection
 * - Filename sanitization
 * - Low-storage & Wi-Fi-only checks
 * - Live speed, progress, ETA persisted in Room
 * - Atomic MediaStore publishing
 * - Real Android notifications
 * - Interrupted-download recovery
 */
class DownloadEngine(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val preferencesManager: PreferencesManager,
    private val storageManager: StorageManager,
    private val okHttpClient: OkHttpClient,
    private val notificationHelper: DownloadNotificationHelper,
    private val mediaConverter: MediaConverter? = null,
    private val sealEngine: SealEngine? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val queueMutex = Mutex()
    private val pendingAudioExtractions = ConcurrentHashMap<String, Pair<AudioExportFormat, AudioQuality>>()

    fun activeTransferCount(): Int = activeJobs.entries.count { it.value.isActive }

    /**
     * Seamlessly downloads an authorized video source and automatically extracts/converts
     * it to MP3, M4A, or AAC in Download/VYLO/Music with zero manual file-selection steps.
     */
    suspend fun enqueueAutoAudioExtraction(
        sourceUrl: String,
        title: String,
        platform: Platform,
        creatorName: String?,
        thumbnailUrl: String?,
        durationSeconds: Long?,
        videoFormat: MediaFormatOption,
        targetFormat: AudioExportFormat,
        quality: AudioQuality
    ): EnqueueResult {
        val result = enqueueFormat(
            sourceUrl = sourceUrl,
            title = title,
            platform = platform,
            creatorName = creatorName,
            thumbnailUrl = thumbnailUrl,
            durationSeconds = durationSeconds,
            format = videoFormat,
            allowDuplicate = true
        )
        if (result is EnqueueResult.Enqueued) {
            pendingAudioExtractions[result.entity.id] = targetFormat to quality
        }
        return result
    }

    init {
        // Recover interrupted downloads from previous process kill cleanly
        scope.launch {
            downloadDao.pauseAllInterrupted()
        }
    }

    suspend fun enqueueFormat(
        sourceUrl: String,
        title: String,
        platform: Platform,
        creatorName: String?,
        thumbnailUrl: String?,
        durationSeconds: Long?,
        format: MediaFormatOption,
        allowDuplicate: Boolean = false
    ): EnqueueResult {
        if (!format.url.startsWith("https://", ignoreCase = true)) {
            return EnqueueResult.Error("Only HTTPS authorized download sources are supported.")
        }

        if (!allowDuplicate) {
            val existing = downloadDao.findByDownloadUrl(format.url)
            val isSameFormat = existing != null && (
                !format.isEngineTask || (
                    existing.engineFormatSelector == format.formatSelector &&
                        existing.engineExtractAudio == format.extractAudioFormat &&
                        existing.engineAudioKbps == format.bitrateKbps
                    )
                )
            if (isSameFormat && existing != null) {
                return EnqueueResult.Duplicate(existing)
            }
        }

        val settings = preferencesManager.settings.first()
        val expectedBytes = format.fileSizeBytes ?: -1L
        if (!storageManager.hasEnoughStorage(expectedBytes)) {
            return EnqueueResult.Error("Not enough free storage space to safely save this file.")
        }

        val category = when (format.category) {
            FormatCategory.VIDEO -> MediaCategory.VIDEOS
            FormatCategory.AUDIO -> MediaCategory.MUSIC
            FormatCategory.COVER -> MediaCategory.COVERS
            FormatCategory.THUMBNAIL -> MediaCategory.THUMBNAILS
            FormatCategory.PHOTO -> MediaCategory.IMAGES
        }

        val safeName = TextTools.sanitizeFilename(
            rawName = title,
            defaultExtension = format.extension
        )
        val relPath = storageManager.relativePathForCategory(category, settings.downloadDirectoryLabel)

        val entity = DownloadEntity(
            id = UUID.randomUUID().toString(),
            sourceUrl = sourceUrl,
            downloadUrl = format.url,
            title = title.ifBlank { safeName.substringBeforeLast('.') },
            fileName = safeName,
            relativePath = relPath,
            contentUri = null,
            mimeType = format.mimeType,
            extension = format.extension,
            platform = platform.name,
            category = category.name,
            creatorName = creatorName,
            thumbnailUrl = thumbnailUrl,
            totalBytes = expectedBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            status = DownloadStatus.QUEUED.name,
            qualityLabel = format.qualityTag ?: format.label,
            durationSeconds = durationSeconds,
            isEngineTask = format.isEngineTask,
            engineFormatSelector = format.formatSelector,
            engineMergeFormat = format.mergeOutputFormat,
            engineExtractAudio = format.extractAudioFormat,
            engineAudioKbps = format.bitrateKbps
        )

        downloadDao.insert(entity)
        triggerQueueProcessing()
        return EnqueueResult.Enqueued(entity)
    }

    fun triggerQueueProcessing() {
        scope.launch {
            queueMutex.withLock {
                val settings = preferencesManager.settings.first()
                val maxConcurrent = settings.concurrentDownloads.coerceIn(1, 5)
                val currentlyRunning = activeJobs.entries.count { it.value.isActive }
                val availableSlots = maxConcurrent - currentlyRunning
                if (availableSlots <= 0) return@withLock

                val queued = downloadDao.getQueued().take(availableSlots)
                for (item in queued) {
                    if (activeJobs[item.id]?.isActive == true) continue
                    val job = scope.launch { executeDownload(item.id) }
                    activeJobs[item.id] = job
                    job.invokeOnCompletion {
                        activeJobs.remove(item.id)
                        triggerQueueProcessing()
                    }
                }
            }
        }
        // Schedule WorkManager keep-alive if there is pending work
        runCatching {
            val req = OneTimeWorkRequestBuilder<DownloadWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "vylo_download_queue",
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }

    suspend fun pause(downloadId: String) {
        sealEngine?.cancel(downloadId)
        activeJobs[downloadId]?.cancel()
        activeJobs.remove(downloadId)
        downloadDao.updateStatus(downloadId, DownloadStatus.PAUSED.name)
        notificationHelper.cancel(downloadId)
        triggerQueueProcessing()
    }

    suspend fun resume(downloadId: String) {
        val entity = downloadDao.getById(downloadId) ?: return
        if (entity.status == DownloadStatus.COMPLETED.name) return
        downloadDao.updateStatus(downloadId, DownloadStatus.QUEUED.name, errorMessage = null)
        triggerQueueProcessing()
    }

    suspend fun retry(downloadId: String) {
        val entity = downloadDao.getById(downloadId) ?: return
        if (entity.status == DownloadStatus.FAILED.name || entity.status == DownloadStatus.CANCELLED.name) {
            storageManager.deleteTempPart(downloadId)
            downloadDao.updateProgress(downloadId, 0L, entity.totalBytes, 0L, entity.supportsResume, null)
            downloadDao.updateStatus(downloadId, DownloadStatus.QUEUED.name, errorMessage = null)
            triggerQueueProcessing()
        }
    }

    suspend fun cancel(downloadId: String) {
        sealEngine?.cancel(downloadId)
        activeJobs[downloadId]?.cancel()
        activeJobs.remove(downloadId)
        storageManager.deleteTempPart(downloadId)
        downloadDao.updateStatus(downloadId, DownloadStatus.CANCELLED.name)
        notificationHelper.cancel(downloadId)
        triggerQueueProcessing()
    }

    suspend fun deleteEntry(entity: DownloadEntity, deleteFileFromStorage: Boolean) {
        sealEngine?.cancel(entity.id)
        activeJobs[entity.id]?.cancel()
        activeJobs.remove(entity.id)
        storageManager.deleteTempPart(entity.id)
        notificationHelper.cancel(entity.id)
        if (deleteFileFromStorage) {
            storageManager.deleteMediaEntry(entity.contentUri)
        }
        downloadDao.delete(entity)
    }

    internal suspend fun executeDownload(downloadId: String) {
        val item = downloadDao.getById(downloadId) ?: return
        val settings = preferencesManager.settings.first()

        // Network checks
        if (!storageManager.isNetworkConnected()) {
            fail(item, "No internet connection. Tap Retry once online.", settings.notificationsEnabled)
            return
        }
        if (settings.wifiOnly && !storageManager.isWifiConnected()) {
            downloadDao.updateStatus(
                downloadId,
                DownloadStatus.PAUSED.name,
                errorMessage = "Waiting for Wi-Fi (Wi-Fi-only mode enabled)."
            )
            return
        }

        // Route native SealEngine (yt-dlp + FFmpeg) tasks through YoutubeDL.execute()
        if (item.isEngineTask && sealEngine != null) {
            executeSealEngineTask(item, settings)
            return
        }

        val partFile = storageManager.getTempPartFile(downloadId)
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        var currentETag = item.eTag

        downloadDao.updateStatus(downloadId, DownloadStatus.DOWNLOADING.name, errorMessage = null)

        val reqBuilder = Request.Builder().url(item.downloadUrl)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
            if (!currentETag.isNullOrBlank()) {
                reqBuilder.header("If-Range", currentETag)
            }
        }

        try {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                when {
                    resp.code == 401 || resp.code == 403 -> {
                        fail(item, "Access denied or download link expired.", settings.notificationsEnabled)
                        return
                    }
                    resp.code == 404 || resp.code == 410 -> {
                        fail(item, "Media unavailable or link expired (HTTP ${resp.code}).", settings.notificationsEnabled)
                        return
                    }
                    resp.code == 416 -> {
                        // Range not satisfiable -> restart cleanly
                        partFile.delete()
                        existingBytes = 0L
                        downloadDao.updateProgress(downloadId, 0L, item.totalBytes, 0L, false, null)
                        fail(item, "Server reset byte range. Tap Retry to restart cleanly.", settings.notificationsEnabled)
                        return
                    }
                    resp.code == 429 -> {
                        fail(item, "Rate-limited by server. Please retry shortly.", settings.notificationsEnabled)
                        return
                    }
                    !resp.isSuccessful -> {
                        fail(item, "Server returned HTTP ${resp.code}.", settings.notificationsEnabled)
                        return
                    }
                }

                val isPartial = resp.code == 206
                val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val supportsResume = isPartial || acceptRanges
                currentETag = resp.header("ETag") ?: currentETag

                // If server ignored Range header and sent full 200, restart file from 0
                if (existingBytes > 0L && !isPartial) {
                    existingBytes = 0L
                }

                val body = resp.body ?: run {
                    fail(item, "Empty response body from server.", settings.notificationsEnabled)
                    return
                }

                val bodyLen = body.contentLength()
                val totalBytes = when {
                    isPartial -> parseTotalFromContentRange(resp.header("Content-Range"))
                        ?: if (bodyLen > 0L) existingBytes + bodyLen else -1L
                    bodyLen > 0L -> bodyLen
                    else -> item.totalBytes
                }

                val remainingCheck = if (totalBytes > 0L) (totalBytes - existingBytes).coerceAtLeast(0L) else -1L
                if (!storageManager.hasEnoughStorage(remainingCheck)) {
                    fail(item, "Insufficient storage space on device.", settings.notificationsEnabled)
                    return
                }

                var downloaded = existingBytes
                var windowBytes = 0L
                var windowStart = System.currentTimeMillis()
                var lastPersist = 0L
                var speed = 0L

                val buffer = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial && existingBytes > 0L).use { out ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStart
                            if (elapsed >= 400L) {
                                speed = ((windowBytes * 1000L) / elapsed.coerceAtLeast(1L)).coerceAtLeast(0L)
                                windowBytes = 0L
                                windowStart = now
                            }
                            if (now - lastPersist >= 350L) {
                                downloadDao.updateProgress(
                                    id = downloadId,
                                    downloaded = downloaded,
                                    total = totalBytes,
                                    speed = speed,
                                    supportsResume = supportsResume,
                                    eTag = currentETag,
                                    updatedAt = now
                                )
                                notificationHelper.showProgress(
                                    downloadId = downloadId,
                                    title = item.title,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speed,
                                    enabled = settings.notificationsEnabled
                                )
                                lastPersist = now
                            }
                        }
                        out.flush()
                    }
                }

                // Real image format conversion when user asks for PNG on a JPEG/WebP thumbnail
                val category = runCatching { MediaCategory.valueOf(item.category) }.getOrDefault(MediaCategory.VIDEOS)
                var fileToSave = partFile
                var tempConvertedPng: java.io.File? = null
                if (item.extension.equals("png", ignoreCase = true) &&
                    category in setOf(MediaCategory.THUMBNAILS, MediaCategory.COVERS, MediaCategory.IMAGES)
                ) {
                    val serverMime = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (serverMime.contains("jpeg") || serverMime.contains("jpg") || serverMime.contains("webp")) {
                        val bmp = BitmapFactory.decodeFile(partFile.absolutePath)
                        if (bmp != null) {
                            val pngFile = java.io.File.createTempFile("vylo_png_", ".png", context.cacheDir)
                            FileOutputStream(pngFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                fos.flush()
                            }
                            bmp.recycle()
                            fileToSave = pngFile
                            tempConvertedPng = pngFile
                        }
                    }
                }

                // Verify container integrity (magic bytes + non-empty + SHA-256)
                val integrity = MediaIntegrity.verifyFile(fileToSave, item.extension)
                if (!integrity.valid && integrity.formatDetected != "unknown") {
                    tempConvertedPng?.delete()
                    fail(item, "File integrity check failed: ${integrity.detail}", settings.notificationsEnabled)
                    return
                }

                // Atomically commit into Android MediaStore
                val savedUri = storageManager.saveFileToMediaStore(
                    sourceFile = fileToSave,
                    displayName = item.fileName,
                    mimeType = item.mimeType,
                    category = category,
                    rootLabel = settings.downloadDirectoryLabel
                )
                val finalSize = fileToSave.length().takeIf { it > 0L } ?: downloaded.coerceAtLeast(0L)
                tempConvertedPng?.delete()
                partFile.delete()
                downloadDao.markCompleted(downloadId, savedUri.toString(), finalSize)
                notificationHelper.showCompleted(downloadId, item.title, finalSize, settings.notificationsEnabled)

                // If user requested automatic audio extraction from this authorized video, run conversion right away!
                val extractionRequest = pendingAudioExtractions.remove(downloadId)
                if (extractionRequest != null && mediaConverter != null) {
                    val (audioFmt, audioQual) = extractionRequest
                    notificationHelper.showProgress(
                        downloadId = "${downloadId}_audio",
                        title = "Extracting ${audioFmt.label} · ${item.title}",
                        downloadedBytes = 0L,
                        totalBytes = 100L,
                        speedBytesPerSec = 0L,
                        enabled = settings.notificationsEnabled
                    )
                    when (
                        val conv = mediaConverter.convertToAudio(
                            sourceUri = savedUri,
                            outputBaseName = item.title,
                            targetFormat = audioFmt,
                            quality = audioQual,
                            onProgress = { pct ->
                                notificationHelper.showProgress(
                                    downloadId = "${downloadId}_audio",
                                    title = "Extracting ${audioFmt.label} · ${item.title}",
                                    downloadedBytes = (pct * 100f).toLong(),
                                    totalBytes = 100L,
                                    speedBytesPerSec = 0L,
                                    enabled = settings.notificationsEnabled
                                )
                            }
                        )
                    ) {
                        is ConversionResult.Success -> {
                            notificationHelper.showCompleted("${downloadId}_audio", conv.fileName, conv.sizeBytes, settings.notificationsEnabled)
                        }
                        is ConversionResult.Failure -> {
                            notificationHelper.showFailed("${downloadId}_audio", item.title, conv.message, settings.notificationsEnabled)
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: UnknownHostException) {
            fail(item, "Internet connection lost. Tap Retry to continue.", settings.notificationsEnabled)
        } catch (io: IOException) {
            fail(item, io.localizedMessage ?: "Network transfer interrupted.", settings.notificationsEnabled)
        } catch (e: Exception) {
            fail(item, e.localizedMessage ?: "Unexpected error while saving file.", settings.notificationsEnabled)
        }
    }

    private suspend fun executeSealEngineTask(item: DownloadEntity, settings: com.vylo.downloader.data.UserSettings) {
        val downloadId = item.id
        val outDir = java.io.File(context.cacheDir, "vylo_engine/$downloadId/out")
        val tmpDir = java.io.File(context.cacheDir, "vylo_engine/$downloadId/tmp")
        downloadDao.updateStatus(downloadId, DownloadStatus.DOWNLOADING.name, errorMessage = null)

        var lastPersist = 0L
        val result = sealEngine!!.executeDownload(
            url = item.sourceUrl,
            processId = downloadId,
            outputDir = outDir,
            tempDir = tmpDir,
            formatSelector = item.engineFormatSelector,
            mergeOutputFormat = item.engineMergeFormat,
            extractAudioFormat = item.engineExtractAudio,
            audioQualityKbps = item.engineAudioKbps,
            onProgress = { upd ->
                val now = System.currentTimeMillis()
                if (now - lastPersist >= 350L) {
                    val estTotal = if (upd.totalBytesEstimate > 0L) upd.totalBytesEstimate else item.totalBytes
                    val doneBytes = if (estTotal > 0L) ((upd.percent / 100f) * estTotal).toLong() else (upd.percent.toLong() * 1024L)
                    scope.launch {
                        downloadDao.updateProgress(
                            id = downloadId,
                            downloaded = doneBytes,
                            total = if (estTotal > 0L) estTotal else 100L * 1024L,
                            speed = upd.speedBytesPerSec,
                            supportsResume = false,
                            eTag = null,
                            updatedAt = now
                        )
                    }
                    notificationHelper.showProgress(
                        downloadId = downloadId,
                        title = item.title,
                        downloadedBytes = doneBytes,
                        totalBytes = if (estTotal > 0L) estTotal else 100L * 1024L,
                        speedBytesPerSec = upd.speedBytesPerSec,
                        enabled = settings.notificationsEnabled
                    )
                    lastPersist = now
                }
            }
        )

        result.fold(
            onSuccess = { producedFile ->
                try {
                    val ext = producedFile.extension.lowercase().ifBlank { item.extension }
                    val mime = com.vylo.core.UrlParser.extensionToMimeType(ext)
                    val category = when {
                        mime.startsWith("audio/") -> MediaCategory.MUSIC
                        mime.startsWith("image/") -> MediaCategory.IMAGES
                        else -> MediaCategory.VIDEOS
                    }
                    val finalName = TextTools.sanitizeFilename(producedFile.nameWithoutExtension, ext)
                    val savedUri = storageManager.saveFileToMediaStore(
                        sourceFile = producedFile,
                        displayName = finalName,
                        mimeType = mime,
                        category = category,
                        rootLabel = settings.downloadDirectoryLabel
                    )
                    val finalSize = producedFile.length()
                    downloadDao.markCompleted(downloadId, savedUri.toString(), finalSize)
                    notificationHelper.showCompleted(downloadId, item.title, finalSize, settings.notificationsEnabled)
                } catch (e: Exception) {
                    fail(item, e.localizedMessage ?: "Failed to save output to MediaStore.", settings.notificationsEnabled)
                } finally {
                    runCatching { outDir.parentFile?.deleteRecursively() }
                }
            },
            onFailure = { th ->
                runCatching { outDir.parentFile?.deleteRecursively() }
                val msg = th.localizedMessage ?: "Engine download failed."
                if (msg.contains("cancelled", ignoreCase = true) || msg.contains("interrupted", ignoreCase = true)) {
                    downloadDao.updateStatus(downloadId, DownloadStatus.CANCELLED.name, errorMessage = "Cancelled")
                    notificationHelper.cancel(downloadId)
                } else {
                    fail(item, msg.take(220), settings.notificationsEnabled)
                }
            }
        )
    }

    private suspend fun fail(item: DownloadEntity, reason: String, notify: Boolean) {
        downloadDao.updateStatus(item.id, DownloadStatus.FAILED.name, errorMessage = reason)
        notificationHelper.showFailed(item.id, item.title, reason, notify)
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash == header.lastIndex) return null
        return header.substring(slash + 1).trim().toLongOrNull()
    }
}

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            setForeground(createForegroundInfo())
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val notification = NotificationCompat.Builder(
            applicationContext,
            DownloadNotificationHelper.CHANNEL_DOWNLOADS
        )
            .setSmallIcon(R.drawable.ic_stat_vylo)
            .setContentTitle("VYLO Downloads")
            .setContentText("Managing background transfer queue…")
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(9042, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(9042, notification)
        }
    }
}
