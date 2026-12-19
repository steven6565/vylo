package com.vylo.downloader.engine

import android.content.Context
import android.util.Log
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.AudioQuality
import com.vylo.core.CarouselItem
import com.vylo.core.FormatCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.MediaKind
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.core.UrlParser
import com.vylo.core.VideoQuality
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

sealed class SealEngineState {
    data object Idle : SealEngineState()
    data object Initializing : SealEngineState()
    data class Ready(
        val ytDlpVersion: String,
        val ffmpegReady: Boolean,
        val initLog: String
    ) : SealEngineState()
    data class Error(val message: String) : SealEngineState()
}

data class EngineProgressUpdate(
    val percent: Float,
    val etaSeconds: Long,
    val rawLine: String,
    val speedBytesPerSec: Long = 0L,
    val totalBytesEstimate: Long = -1L
)

/**
 * Actual Seal-architecture native media engine integrating:
 * - io.github.junkfood02.youtubedl-android:library:0.18.1 (Python + yt-dlp)
 * - io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1 (native ARM64 FFmpeg)
 *
 * Uses official YoutubeDL APIs:
 *   init(), version(), getInfo()/execute(--dump-single-json), execute(),
 *   destroyProcessById(), and updateYoutubeDL().
 *
 * Respects platform access controls: never bypasses DRM, logins, or private accounts.
 */
class SealEngine(private val context: Context) {

    companion object {
        private const val TAG = "VYLO-SealEngine"

        private val SIZE_SPEED_REGEX = Regex(
            """of\s+~?\s*([\d.]+)\s*([KMG]?i?B)(?:\s+at\s+([\d.]+)\s*([KMG]?i?B)/s)?""",
            RegexOption.IGNORE_CASE
        )

        fun parseProgressLine(line: String): Pair<Long, Long> {
            val m = SIZE_SPEED_REGEX.find(line) ?: return -1L to 0L
            val total = toBytes(m.groupValues[1], m.groupValues[2])
            val speed = if (m.groupValues[3].isNotBlank()) toBytes(m.groupValues[3], m.groupValues[4]) else 0L
            return total to speed
        }

        private fun toBytes(numStr: String, unit: String): Long {
            val value = numStr.toDoubleOrNull() ?: return -1L
            val mult = when (unit.uppercase(Locale.US)) {
                "B" -> 1.0
                "KB", "KIB" -> 1024.0
                "MB", "MIB" -> 1024.0 * 1024.0
                "GB", "GIB" -> 1024.0 * 1024.0 * 1024.0
                else -> 1.0
            }
            return (value * mult).toLong()
        }
    }

    private val initMutex = Mutex()
    private val _state = MutableStateFlow<SealEngineState>(SealEngineState.Idle)
    val state: StateFlow<SealEngineState> = _state.asStateFlow()

    val isReady: Boolean get() = _state.value is SealEngineState.Ready

    suspend fun ensureInitialized(): Result<SealEngineState.Ready> = initMutex.withLock {
        val current = _state.value
        if (current is SealEngineState.Ready) return@withLock Result.success(current)

        _state.value = SealEngineState.Initializing
        withContext(Dispatchers.IO) {
            try {
                val t0 = System.currentTimeMillis()
                YoutubeDL.getInstance().init(context.applicationContext)
                var ffmpegOk = false
                val logBuf = StringBuilder()
                val ytVer = runCatching { YoutubeDL.getInstance().version(context.applicationContext) }
                    .getOrNull()?.ifBlank { "bundled-0.18.1" } ?: "bundled-0.18.1"
                logBuf.append("YoutubeDL init OK (yt-dlp=$ytVer)")

                try {
                    FFmpeg.getInstance().init(context.applicationContext)
                    ffmpegOk = true
                    logBuf.append(" · FFmpeg init OK")
                } catch (fe: Exception) {
                    logBuf.append(" · FFmpeg init WARN: ${fe.localizedMessage}")
                    Log.w(TAG, "FFmpeg init failed", fe)
                }

                val elapsed = System.currentTimeMillis() - t0
                logBuf.append(" (${elapsed}ms)")
                val ready = SealEngineState.Ready(ytVer, ffmpegOk, logBuf.toString())
                _state.value = ready
                Log.i(TAG, ready.initLog)
                Result.success(ready)
            } catch (th: Throwable) {
                val msg = th.localizedMessage ?: th.javaClass.simpleName
                Log.e(TAG, "YoutubeDL init FAILED: $msg", th)
                _state.value = SealEngineState.Error(msg)
                Result.failure(th)
            }
        }
    }

    suspend fun fetchMetadata(rawUrl: String, processId: String): AnalysisResult {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            val err = initRes.exceptionOrNull()?.localizedMessage ?: "Engine initialization failed."
            return AnalysisResult.Failure(AnalysisError.ServerError(0, "Native media engine init failed: $err"))
        }

        val parsed = UrlParser.parse(rawUrl)
            ?: return AnalysisResult.Failure(AnalysisError.InvalidUrl)
        val url = parsed.normalizedUrl

        return withContext(Dispatchers.IO) {
            try {
                val request = YoutubeDLRequest(url).apply {
                    addOption("--dump-single-json")
                    addOption("--no-playlist")
                    addOption("--no-warnings")
                    addOption("--skip-download")
                    addOption("-R", "1")
                    addOption("--socket-timeout", "15")
                }
                val response = YoutubeDL.getInstance().execute(request, processId, null)
                val out = response.out?.trim().orEmpty()
                if (out.isBlank()) {
                    return@withContext AnalysisResult.Failure(
                        AnalysisError.UnavailableContent
                    )
                }

                val jsonLine = out.lineSequence().lastOrNull { it.trimStart().startsWith("{") } ?: out
                val root = JsonParser.parseString(jsonLine).asJsonObject
                AnalysisResult.Success(mapJsonToMetadata(root, rawUrl, url, parsed.platform, parsed.mediaKind))
            } catch (e: YoutubeDLException) {
                val msg = e.localizedMessage ?: "Extraction failed."
                Log.w(TAG, "fetchMetadata error for $url: $msg")
                AnalysisResult.Failure(classifyError(msg))
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Unable to extract media info."
                Log.w(TAG, "fetchMetadata unexpected error: $msg", e)
                AnalysisResult.Failure(classifyError(msg))
            }
        }
    }

    /**
     * Executes a real yt-dlp + FFmpeg download/merge/audio-extraction task directly into [outputDir].
     * Returns the resolved output file path on success.
     */
    suspend fun executeDownload(
        url: String,
        processId: String,
        outputDir: File,
        tempDir: File,
        formatSelector: String?,
        mergeOutputFormat: String?,
        extractAudioFormat: String?,
        audioQualityKbps: Int?,
        onProgress: (EngineProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext Result.failure(initRes.exceptionOrNull() ?: IllegalStateException("Engine not ready"))
        }

        outputDir.mkdirs()
        tempDir.mkdirs()
        // Clear stale files inside this task's isolated folder
        outputDir.listFiles()?.forEach { runCatching { it.delete() } }

        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--newline")
            addOption("--concurrent-fragments", "4")
            addOption("--socket-timeout", "20")
            addOption("-R", "2")
            addOption("-P", outputDir.absolutePath)
            addOption("-P", "temp:${tempDir.absolutePath}")
            addOption("-o", "%(title).100B [%(id)s].%(ext)s")

            if (!extractAudioFormat.isNullOrBlank()) {
                addOption("-x")
                addOption("--audio-format", extractAudioFormat.lowercase(Locale.US))
                val qArg = when (audioQualityKbps ?: 192) {
                    in 0..140 -> "128K"
                    in 141..210 -> "192K"
                    in 211..280 -> "256K"
                    else -> "320K"
                }
                addOption("--audio-quality", qArg)
                addOption("--embed-metadata")
            } else {
                val selector = formatSelector?.takeIf { it.isNotBlank() }
                    ?: "bestvideo+bestaudio/best"
                addOption("-f", selector)
                if (!mergeOutputFormat.isNullOrBlank()) {
                    addOption("--merge-output-format", mergeOutputFormat.lowercase(Locale.US))
                } else {
                    addOption("--merge-output-format", "mp4")
                }
                addOption("--add-metadata")
            }
        }

        try {
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val (totalBytes, speed) = parseProgressLine(line.orEmpty())
                onProgress(
                    EngineProgressUpdate(
                        percent = progress.coerceIn(0f, 100f),
                        etaSeconds = etaInSeconds.coerceAtLeast(0L),
                        rawLine = line.orEmpty(),
                        speedBytesPerSec = speed,
                        totalBytesEstimate = totalBytes
                    )
                )
            }

            // Pick the primary completed media file inside outputDir
            val produced = outputDir.walkTopDown()
                .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                .maxByOrNull { it.length() }
                ?: return@withContext Result.failure(IllegalStateException("Engine finished but no output file was found."))

            Result.success(produced)
        } catch (e: Exception) {
            Log.e(TAG, "executeDownload failed for $processId: ${e.localizedMessage}", e)
            Result.failure(e)
        }
    }

    fun cancel(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }

    suspend fun updateEngine(activeDownloads: Int): Result<String> = withContext(Dispatchers.IO) {
        if (activeDownloads > 0) {
            return@withContext Result.failure(
                IllegalStateException("Cannot update engine while $activeDownloads download(s) are active.")
            )
        }
        val initRes = ensureInitialized()
        if (initRes.isFailure) return@withContext Result.failure(initRes.exceptionOrNull()!!)
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
            val newVer = runCatching { YoutubeDL.getInstance().version(context.applicationContext) }
                .getOrNull().orEmpty()
            val cur = _state.value
            if (cur is SealEngineState.Ready && newVer.isNotBlank()) {
                _state.value = cur.copy(ytDlpVersion = newVer)
            }
            Result.success("Engine update status: $status ${if (newVer.isNotBlank()) "(yt-dlp $newVer)" else ""}".trim())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapJsonToMetadata(
        root: JsonObject,
        rawUrl: String,
        canonicalUrl: String,
        detectedPlatform: Platform,
        detectedKind: MediaKind
    ): MediaItemMetadata {
        val id = root.str("id")
        val title = root.str("title") ?: "Media"
        val creator = root.str("uploader") ?: root.str("channel") ?: root.str("creator")
        val handle = root.str("uploader_id")?.let { if (it.startsWith("@")) it else "@$it" }
        val description = root.str("description")
        val duration = root.num("duration")?.toLong()
        val thumb = root.str("thumbnail")?.takeIf { it.startsWith("https://") }
        val webpage = root.str("webpage_url")?.takeIf { it.startsWith("https://") } ?: canonicalUrl
        val isLive = root.bool("is_live") == true
        val extractorKey = root.str("extractor_key").orEmpty().lowercase(Locale.US)

        val platform = when {
            extractorKey.contains("youtube") -> Platform.YOUTUBE
            extractorKey.contains("instagram") -> Platform.INSTAGRAM
            detectedPlatform != Platform.UNKNOWN -> detectedPlatform
            else -> Platform.DIRECT_MEDIA
        }

        val hashtags = TextTools.extractHashtags(listOfNotNull(title, description).joinToString(" "))
        val formats = mutableListOf<MediaFormatOption>()

        // 1. Parse real video formats grouped cleanly by container + resolution (highest bitrate per tier)
        val rawFormats = root.arr("formats")
        val videoBestByKey = LinkedHashMap<String, MediaFormatOption>()
        val audioBestByBitrate = LinkedHashMap<Int, MediaFormatOption>()

        if (rawFormats != null) {
            for (el in rawFormats) {
                if (!el.isJsonObject) continue
                val f = el.asJsonObject
                val fid = f.str("format_id") ?: continue
                val ext = (f.str("ext") ?: "").lowercase(Locale.US)
                val vcodec = f.str("vcodec") ?: "none"
                val acodec = f.str("acodec") ?: "none"
                val proto = f.str("protocol").orEmpty().lowercase(Locale.US)
                val height = f.num("height")?.toInt()
                val width = f.num("width")?.toInt()
                val fps = f.num("fps")?.toInt()
                val abr = f.num("abr")?.toInt()
                val tbr = f.num("tbr")?.toInt()
                val size = (f.num("filesize") ?: f.num("filesize_approx"))?.toLong()?.takeIf { it > 0L }
                val fUrl = f.str("url")?.takeIf { it.startsWith("https://") } ?: webpage

                // Skip DRM/storyboard/mhtml entries honestly
                if (ext == "mhtml" || proto.contains("drm") || f.bool("has_drm") == true) continue

                val hasVideo = vcodec != "none" && vcodec.isNotBlank()
                val hasAudio = acodec != "none" && acodec.isNotBlank()

                if (hasVideo && height != null && height >= 144) {
                    val container = if (ext == "webm") "webm" else "mp4"
                    val key = "${container}_${height}"
                    val existing = videoBestByKey[key]
                    val selector = if (hasAudio) fid else "$fid+bestaudio[ext=m4a]/$fid+bestaudio/best"
                    val label = buildString {
                        append(VideoQuality.fromHeight(height)?.label ?: "${height}p")
                        if (fps != null && fps >= 50) append(" ${fps}fps")
                    }
                    val opt = MediaFormatOption(
                        id = "v_${fid}_$key",
                        label = label,
                        extension = container,
                        mimeType = if (container == "webm") "video/webm" else "video/mp4",
                        category = FormatCategory.VIDEO,
                        url = webpage,
                        width = width,
                        height = height,
                        bitrateKbps = tbr,
                        fileSizeBytes = size,
                        qualityTag = "${height}p",
                        formatSelector = selector,
                        isEngineTask = true,
                        mergeOutputFormat = container
                    )
                    val isBetter = existing == null ||
                        ((opt.fileSizeBytes ?: 0L) > (existing.fileSizeBytes ?: 0L)) ||
                        ((opt.bitrateKbps ?: 0) > (existing.bitrateKbps ?: 0))
                    if (isBetter) videoBestByKey[key] = opt
                } else if (!hasVideo && hasAudio) {
                    val tier = when {
                        abr == null -> 192
                        abr >= 260 -> 320
                        abr >= 200 -> 256
                        abr >= 140 -> 192
                        else -> 128
                    }
                    if (!audioBestByBitrate.containsKey(tier) || (size ?: 0L) > (audioBestByBitrate[tier]?.fileSizeBytes ?: 0L)) {
                        audioBestByBitrate[tier] = MediaFormatOption(
                            id = "a_src_${tier}_$fid",
                            label = "Source ${if (ext == "webm" || ext == "opus") "OPUS" else ext.uppercase(Locale.US)} ($tier kbps)",
                            extension = if (ext == "m4a" || ext == "aac" || ext == "mp3") ext else "m4a",
                            mimeType = UrlParser.extensionToMimeType(if (ext == "m4a" || ext == "aac" || ext == "mp3") ext else "m4a"),
                            category = FormatCategory.AUDIO,
                            url = fUrl,
                            bitrateKbps = abr ?: tier,
                            fileSizeBytes = size,
                            qualityTag = "$tier kbps",
                            formatSelector = fid,
                            isEngineTask = true
                        )
                    }
                }
            }
        }

        // Sort videos highest resolution first
        val sortedVideos = videoBestByKey.values.sortedWith(
            compareByDescending<MediaFormatOption> { it.height ?: 0 }.thenBy { it.extension }
        )
        formats.addAll(sortedVideos)

        // Add FFmpeg-backed Audio export options (MP3 / M4A / AAC) whenever an audio/video source exists
        if (sortedVideos.isNotEmpty() || audioBestByBitrate.isNotEmpty()) {
            val baseBestAudio = audioBestByBitrate.values.maxByOrNull { it.bitrateKbps ?: 0 }
            for (q in listOf(AudioQuality.KBPS_320, AudioQuality.KBPS_256, AudioQuality.KBPS_192, AudioQuality.KBPS_128)) {
                val estSize = duration?.let { (it * q.kbps * 1000L) / 8L }
                formats.add(
                    MediaFormatOption(
                        id = "mp3_${q.kbps}",
                        label = "MP3 · ${q.label}",
                        extension = "mp3",
                        mimeType = "audio/mpeg",
                        category = FormatCategory.AUDIO,
                        url = webpage,
                        bitrateKbps = q.kbps,
                        fileSizeBytes = estSize ?: baseBestAudio?.fileSizeBytes,
                        qualityTag = q.label,
                        isEngineTask = true,
                        extractAudioFormat = "mp3"
                    )
                )
            }
            formats.add(
                MediaFormatOption(
                    id = "m4a_192",
                    label = "M4A · 192 kbps",
                    extension = "m4a",
                    mimeType = "audio/mp4",
                    category = FormatCategory.AUDIO,
                    url = webpage,
                    bitrateKbps = 192,
                    fileSizeBytes = duration?.let { (it * 192_000L) / 8L },
                    qualityTag = "192 kbps",
                    isEngineTask = true,
                    extractAudioFormat = "m4a"
                )
            )
            formats.add(
                MediaFormatOption(
                    id = "aac_192",
                    label = "AAC · 192 kbps",
                    extension = "aac",
                    mimeType = "audio/aac",
                    category = FormatCategory.AUDIO,
                    url = webpage,
                    bitrateKbps = 192,
                    fileSizeBytes = duration?.let { (it * 192_000L) / 8L },
                    qualityTag = "192 kbps",
                    isEngineTask = true,
                    extractAudioFormat = "aac"
                )
            )
        }

        // 2. Parse real thumbnails (deduped by URL, highest resolution first)
        val thumbMap = LinkedHashMap<String, MediaFormatOption>()
        val rawThumbs = root.arr("thumbnails")
        if (rawThumbs != null) {
            for (el in rawThumbs) {
                if (!el.isJsonObject) continue
                val t = el.asJsonObject
                val tUrl = t.str("url")?.takeIf { it.startsWith("https://") } ?: continue
                val tw = t.num("width")?.toInt()
                val th = t.num("height")?.toInt()
                val ext = UrlParser.extractExtension(tUrl)?.takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
                val label = if (tw != null && th != null) "Thumbnail (${tw}×${th})" else "Original Thumbnail"
                thumbMap[tUrl] = MediaFormatOption(
                    id = "th_${thumbMap.size}",
                    label = label,
                    extension = if (ext == "jpeg") "jpg" else ext,
                    mimeType = UrlParser.extensionToMimeType(ext),
                    category = if (platform == Platform.INSTAGRAM && detectedKind == MediaKind.REEL) FormatCategory.COVER else FormatCategory.THUMBNAIL,
                    url = tUrl,
                    width = tw,
                    height = th
                )
            }
        }
        if (thumb != null && !thumbMap.containsKey(thumb)) {
            thumbMap[thumb] = MediaFormatOption(
                id = "th_primary",
                label = "Original Cover",
                extension = "jpg",
                mimeType = "image/jpeg",
                category = FormatCategory.COVER,
                url = thumb
            )
        }
        formats.addAll(
            thumbMap.values.sortedByDescending { (it.width ?: 0) * (it.height ?: 0) }.take(6)
        )

        // 3. Parse Instagram/playlist carousel entries if present
        val carousel = mutableListOf<CarouselItem>()
        val entries = root.arr("entries")
        if (entries != null && entries.size() > 1) {
            entries.forEachIndexed { idx, entryEl ->
                if (!entryEl.isJsonObject) return@forEachIndexed
                val e = entryEl.asJsonObject
                val eUrl = e.str("url") ?: e.str("webpage_url")
                val eThumb = e.str("thumbnail")
                val eExt = (e.str("ext") ?: "mp4").lowercase(Locale.US)
                carousel.add(
                    CarouselItem(
                        index = idx,
                        kind = if (eExt in setOf("jpg", "jpeg", "png", "webp")) MediaKind.PHOTO else MediaKind.VIDEO,
                        thumbnailUrl = eThumb,
                        downloadUrl = eUrl?.takeIf { it.startsWith("https://") },
                        mimeType = UrlParser.extensionToMimeType(eExt),
                        width = e.num("width")?.toInt(),
                        height = e.num("height")?.toInt()
                    )
                )
            }
        }

        val effectiveKind = when {
            carousel.isNotEmpty() -> MediaKind.CAROUSEL
            detectedKind != MediaKind.VIDEO -> detectedKind
            else -> MediaKind.VIDEO
        }

        return MediaItemMetadata(
            sourceUrl = rawUrl,
            canonicalUrl = webpage,
            platform = platform,
            kind = effectiveKind,
            id = id,
            title = title,
            creatorName = creator,
            creatorHandle = handle,
            caption = if (platform == Platform.INSTAGRAM) description else null,
            description = description,
            hashtags = hashtags,
            durationSeconds = duration,
            thumbnailUrl = thumb ?: thumbMap.keys.firstOrNull(),
            coverUrl = thumb ?: thumbMap.keys.firstOrNull(),
            officialPlaybackUrl = webpage,
            formats = formats,
            carouselItems = carousel,
            providerNotice = "Resolved via native VYLO Seal Engine (${formats.count { it.category == FormatCategory.VIDEO }} video · ${formats.count { it.category == FormatCategory.AUDIO }} audio · ${formats.count { it.category == FormatCategory.THUMBNAIL || it.category == FormatCategory.COVER }} image).",
            requiresAuthorization = false,
            supportsAudioExtraction = sortedVideos.isNotEmpty(),
            isLiveOrProtected = isLive
        )
    }

    private fun classifyError(msg: String): AnalysisError {
        val low = msg.lowercase(Locale.US)
        return when {
            low.contains("private") || low.contains("sign in") || low.contains("login") || low.contains("cookies") ->
                AnalysisError.PrivateContent
            low.contains("drm") || low.contains("protected") ->
                AnalysisError.RestrictedDownload
            low.contains("not found") || low.contains("unavailable") || low.contains("removed") || low.contains("404") ->
                AnalysisError.UnavailableContent
            low.contains("rate limit") || low.contains("429") ->
                AnalysisError.RateLimited
            low.contains("unable to resolve") || low.contains("network is unreachable") || low.contains("timed out") ->
                AnalysisError.NoInternet
            else -> AnalysisError.ServerError(0, msg.take(240))
        }
    }

    private fun JsonObject.str(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private fun JsonObject.num(key: String): Double? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.runCatching { asDouble }?.getOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.runCatching { asBoolean }?.getOrNull()

    private fun JsonObject.arr(key: String) =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray
}
