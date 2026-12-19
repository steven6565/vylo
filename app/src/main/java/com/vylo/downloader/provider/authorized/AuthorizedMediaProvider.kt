package com.vylo.downloader.provider.authorized

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.CarouselItem
import com.vylo.core.FormatCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.MediaKind
import com.vylo.core.ParsedLink
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.core.UrlParser
import com.vylo.core.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale

data class BackendHealthDto(
    @SerializedName("status") val status: String?,
    @SerializedName("service") val service: String?,
    @SerializedName("version") val version: String?,
    @SerializedName("uptimeSeconds") val uptimeSeconds: Long?,
    @SerializedName("providers") val providers: BackendProvidersDto?
)

data class BackendProvidersDto(
    @SerializedName("instagram") val instagram: BackendProviderInfoDto?,
    @SerializedName("youtube") val youtube: BackendProviderInfoDto?,
    @SerializedName("directMedia") val directMedia: BackendProviderInfoDto?
)

data class BackendProviderInfoDto(
    @SerializedName("available") val available: Boolean?,
    @SerializedName("mode") val mode: String?,
    @SerializedName("apiKeyConfigured") val apiKeyConfigured: Boolean?,
    @SerializedName("graphVersion") val graphVersion: String?
)

sealed class BackendConnectionStatus {
    data object NotConfigured : BackendConnectionStatus()
    data object Testing : BackendConnectionStatus()
    data class Connected(
        val version: String,
        val latencyMs: Long,
        val instagramMode: String,
        val youtubeMode: String,
        val youtubeKeyConfigured: Boolean,
        val directMediaAvailable: Boolean
    ) : BackendConnectionStatus()
    data class Failed(val message: String) : BackendConnectionStatus()
}

data class BackendResolveResponse(
    @SerializedName("platform") val platform: String?,
    @SerializedName("kind") val kind: String?,
    @SerializedName("id") val id: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("creatorName") val creatorName: String?,
    @SerializedName("creatorHandle") val creatorHandle: String?,
    @SerializedName("caption") val caption: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("durationSeconds") val durationSeconds: Long?,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String?,
    @SerializedName("coverUrl") val coverUrl: String?,
    @SerializedName("officialPlaybackUrl") val officialPlaybackUrl: String?,
    @SerializedName("formats") val formats: List<BackendFormatDto>?,
    @SerializedName("carouselItems") val carouselItems: List<BackendCarouselDto>?,
    @SerializedName("notice") val notice: String?
)

data class BackendFormatDto(
    @SerializedName("id") val id: String?,
    @SerializedName("label") val label: String?,
    @SerializedName("extension") val extension: String?,
    @SerializedName("mimeType") val mimeType: String?,
    @SerializedName("category") val category: String?,
    @SerializedName("url") val url: String?,
    @SerializedName("width") val width: Int?,
    @SerializedName("height") val height: Int?,
    @SerializedName("bitrateKbps") val bitrateKbps: Int?,
    @SerializedName("fileSizeBytes") val fileSizeBytes: Long?
)

data class BackendCarouselDto(
    @SerializedName("index") val index: Int?,
    @SerializedName("kind") val kind: String?,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String?,
    @SerializedName("downloadUrl") val downloadUrl: String?,
    @SerializedName("mimeType") val mimeType: String?,
    @SerializedName("fileSizeBytes") val fileSizeBytes: Long?,
    @SerializedName("width") val width: Int?,
    @SerializedName("height") val height: Int?
)

/**
 * Optional client for a user-operated authorized backend resolver endpoint.
 * Contract documented in docs/API_CONFIGURATION.md.
 */
class AuthorizedBackendClient(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson
) {
    /**
     * Tests connectivity & detects live provider availability on the configured FastAPI backend.
     */
    suspend fun checkHealth(backendBaseUrl: String): BackendConnectionStatus =
        withContext(Dispatchers.IO) {
            val base = backendBaseUrl.trim().trimEnd('/')
            if (base.isBlank()) return@withContext BackendConnectionStatus.NotConfigured
            if (!base.startsWith("https://")) {
                return@withContext BackendConnectionStatus.Failed("Backend URL must use HTTPS.")
            }

            val req = Request.Builder()
                .url("$base/api/v1/health")
                .header("Accept", "application/json")
                .build()

            val start = System.currentTimeMillis()
            try {
                okHttpClient.newCall(req).execute().use { resp ->
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    if (!resp.isSuccessful) {
                        return@withContext BackendConnectionStatus.Failed("Backend returned HTTP ${resp.code}.")
                    }
                    val body = resp.body?.string() ?: return@withContext BackendConnectionStatus.Failed("Empty health response.")
                    val dto = runCatching { gson.fromJson(body, BackendHealthDto::class.java) }.getOrNull()
                        ?: return@withContext BackendConnectionStatus.Failed("Invalid health JSON format.")
                    if (dto.status != "ok") {
                        return@withContext BackendConnectionStatus.Failed("Backend status: ${dto.status ?: "unknown"}")
                    }
                    BackendConnectionStatus.Connected(
                        version = dto.version ?: "unknown",
                        latencyMs = latency,
                        instagramMode = dto.providers?.instagram?.mode ?: "unavailable",
                        youtubeMode = dto.providers?.youtube?.mode ?: "unavailable",
                        youtubeKeyConfigured = dto.providers?.youtube?.apiKeyConfigured == true,
                        directMediaAvailable = dto.providers?.directMedia?.available == true
                    )
                }
            } catch (_: UnknownHostException) {
                BackendConnectionStatus.Failed("Host unreachable. Check the Render URL or internet connection.")
            } catch (e: IOException) {
                BackendConnectionStatus.Failed(e.localizedMessage ?: "Connection failed (free Render instances may be waking up).")
            }
        }

    suspend fun resolveAuthorized(backendBaseUrl: String, targetUrl: String): AnalysisResult? =
        withContext(Dispatchers.IO) {
            val base = backendBaseUrl.trim().trimEnd('/')
            if (!base.startsWith("https://")) return@withContext null

            val endpoint = "$base/api/v1/resolve?url=${URLEncoder.encode(targetUrl, "UTF-8")}"
            val req = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .build()

            try {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string() ?: return@withContext null
                    val dto = gson.fromJson(body, BackendResolveResponse::class.java)
                        ?: return@withContext null

                    val platform = dto.platform?.let {
                        runCatching { Platform.valueOf(it.uppercase(Locale.US)) }.getOrNull()
                    } ?: Platform.DIRECT_MEDIA
                    val kind = dto.kind?.let {
                        runCatching { MediaKind.valueOf(it.uppercase(Locale.US)) }.getOrNull()
                    } ?: MediaKind.VIDEO

                    val formats = dto.formats.orEmpty().mapNotNull { f ->
                        val url = f.url?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                        val ext = f.extension?.lowercase(Locale.US) ?: UrlParser.extractExtension(url) ?: "mp4"
                        val cat = f.category?.let {
                            runCatching { FormatCategory.valueOf(it.uppercase(Locale.US)) }.getOrNull()
                        } ?: FormatCategory.VIDEO
                        MediaFormatOption(
                            id = f.id ?: "${cat.name}_${f.height ?: f.bitrateKbps ?: ext}",
                            label = f.label ?: VideoQuality.fromHeight(f.height)?.label ?: ext.uppercase(Locale.US),
                            extension = ext,
                            mimeType = f.mimeType ?: UrlParser.extensionToMimeType(ext),
                            category = cat,
                            url = url,
                            width = f.width,
                            height = f.height,
                            bitrateKbps = f.bitrateKbps,
                            fileSizeBytes = f.fileSizeBytes,
                            qualityTag = VideoQuality.fromHeight(f.height)?.label
                                ?: f.bitrateKbps?.let { "$it kbps" }
                        )
                    }

                    val carousel = dto.carouselItems.orEmpty().mapIndexed { idx, c ->
                        CarouselItem(
                            index = c.index ?: idx,
                            kind = c.kind?.let { runCatching { MediaKind.valueOf(it.uppercase(Locale.US)) }.getOrNull() }
                                ?: MediaKind.PHOTO,
                            thumbnailUrl = c.thumbnailUrl,
                            downloadUrl = c.downloadUrl?.takeIf { it.startsWith("https://") },
                            mimeType = c.mimeType ?: "image/jpeg",
                            fileSizeBytes = c.fileSizeBytes,
                            width = c.width,
                            height = c.height
                        )
                    }

                    val textForTags = listOfNotNull(dto.caption, dto.description).joinToString(" ")
                    AnalysisResult.Success(
                        MediaItemMetadata(
                            sourceUrl = targetUrl,
                            canonicalUrl = targetUrl,
                            platform = platform,
                            kind = kind,
                            id = dto.id,
                            title = dto.title ?: "Authorized Media",
                            creatorName = dto.creatorName,
                            creatorHandle = dto.creatorHandle,
                            caption = dto.caption,
                            description = dto.description,
                            hashtags = TextTools.extractHashtags(textForTags),
                            durationSeconds = dto.durationSeconds,
                            thumbnailUrl = dto.thumbnailUrl,
                            coverUrl = dto.coverUrl ?: dto.thumbnailUrl,
                            officialPlaybackUrl = dto.officialPlaybackUrl ?: targetUrl,
                            formats = formats,
                            carouselItems = carousel,
                            providerNotice = dto.notice ?: "Resolved via your configured authorized backend.",
                            requiresAuthorization = false,
                            supportsAudioExtraction = formats.any { it.category == FormatCategory.VIDEO }
                        )
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
}

/**
 * Probes and prepares direct HTTPS authorized media URLs (MP4, WebM, MP3, M4A, JPG, PNG, etc.).
 */
class AuthorizedMediaProvider(
    private val okHttpClient: OkHttpClient
) {
    suspend fun analyze(parsed: ParsedLink): AnalysisResult = withContext(Dispatchers.IO) {
        val url = parsed.normalizedUrl
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext AnalysisResult.Failure(AnalysisError.InvalidUrl)
        }

        try {
            val headReq = Request.Builder().url(url).head().build()
            val probe = okHttpClient.newCall(headReq).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext AnalysisResult.Failure(AnalysisError.PrivateContent)
                }
                if (resp.code == 404 || resp.code == 410) {
                    return@withContext AnalysisResult.Failure(AnalysisError.UnavailableContent)
                }
                if (resp.code == 429) {
                    return@withContext AnalysisResult.Failure(AnalysisError.RateLimited)
                }
                if (resp.code >= 500) {
                    return@withContext AnalysisResult.Failure(AnalysisError.ServerError(resp.code))
                }
                Triple(
                    resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US),
                    resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L },
                    resp.header("Content-Disposition")
                )
            }

            val detectedMime = probe.first
            val contentLength = probe.second
            val dispositionName = extractDispositionFilename(probe.third)
            val rawFileName = dispositionName ?: extractPathFilename(url) ?: "vylo_media"
            val ext = (parsed.fileExtension ?: UrlParser.extractExtension(rawFileName) ?: mimeToExt(detectedMime))
                .lowercase(Locale.US)
            val effectiveMime = if (!detectedMime.isNullOrBlank() && detectedMime != "application/octet-stream") {
                detectedMime
            } else {
                UrlParser.extensionToMimeType(ext)
            }

            val category = when {
                effectiveMime.startsWith("video/") -> FormatCategory.VIDEO
                effectiveMime.startsWith("audio/") -> FormatCategory.AUDIO
                effectiveMime.startsWith("image/") -> FormatCategory.PHOTO
                else -> return@withContext AnalysisResult.Failure(AnalysisError.UnsupportedFormat)
            }

            val kind = when (category) {
                FormatCategory.VIDEO -> MediaKind.VIDEO
                FormatCategory.AUDIO -> MediaKind.AUDIO
                else -> MediaKind.PHOTO
            }

            val format = MediaFormatOption(
                id = "direct_$ext",
                label = "Original ${ext.uppercase(Locale.US)}",
                extension = ext,
                mimeType = effectiveMime,
                category = category,
                url = url,
                fileSizeBytes = contentLength,
                qualityTag = "Original"
            )

            val hostLabel = runCatching { URI(url).host }.getOrNull()
            val cleanTitle = rawFileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
                .ifBlank { "Authorized ${kind.displayName}" }

            AnalysisResult.Success(
                MediaItemMetadata(
                    sourceUrl = parsed.originalInput,
                    canonicalUrl = url,
                    platform = Platform.DIRECT_MEDIA,
                    kind = kind,
                    id = null,
                    title = cleanTitle,
                    creatorName = hostLabel,
                    creatorHandle = null,
                    caption = null,
                    description = "Direct HTTPS ${kind.displayName.lowercase(Locale.US)} link from ${hostLabel ?: "source"}.",
                    hashtags = emptyList(),
                    durationSeconds = null,
                    thumbnailUrl = if (category == FormatCategory.PHOTO) url else null,
                    coverUrl = if (category == FormatCategory.PHOTO) url else null,
                    officialPlaybackUrl = url,
                    formats = listOf(format),
                    providerNotice = "Direct authorized HTTPS media verified and ready to download.",
                    requiresAuthorization = false,
                    supportsAudioExtraction = category == FormatCategory.VIDEO
                )
            )
        } catch (_: UnknownHostException) {
            AnalysisResult.Failure(AnalysisError.NoInternet)
        } catch (e: IOException) {
            AnalysisResult.Failure(AnalysisError.NetworkError(e.localizedMessage ?: "Failed to inspect media URL."))
        }
    }

    private fun extractPathFilename(url: String): String? = runCatching {
        val seg = URI(url).path?.substringAfterLast('/')
        seg?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun extractDispositionFilename(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    private fun mimeToExt(mime: String?): String = when (mime) {
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        "audio/aac" -> "aac"
        "audio/wav" -> "wav"
        "audio/flac" -> "flac"
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "bin"
    }
}
