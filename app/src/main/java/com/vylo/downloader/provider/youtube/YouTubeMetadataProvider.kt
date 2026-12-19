package com.vylo.downloader.provider.youtube

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.FormatCategory
import com.vylo.core.MediaFormatOption
import com.vylo.core.MediaItemMetadata
import com.vylo.core.MediaKind
import com.vylo.core.ParsedLink
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.core.UrlParser
import com.vylo.downloader.provider.authorized.AuthorizedBackendClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.net.UnknownHostException

private data class YouTubeOEmbedResponse(
    @SerializedName("title") val title: String?,
    @SerializedName("author_name") val authorName: String?,
    @SerializedName("author_url") val authorUrl: String?,
    @SerializedName("thumbnail_url") val thumbnailUrl: String?
)

private data class YouTubeVideosResponse(
    @SerializedName("items") val items: List<YouTubeVideoItem>?
)

private data class YouTubeVideoItem(
    @SerializedName("snippet") val snippet: YouTubeSnippet?,
    @SerializedName("contentDetails") val contentDetails: YouTubeContentDetails?
)

private data class YouTubeSnippet(
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("channelTitle") val channelTitle: String?,
    @SerializedName("tags") val tags: List<String>?,
    @SerializedName("thumbnails") val thumbnails: Map<String, YouTubeThumb>?
)

private data class YouTubeThumb(
    @SerializedName("url") val url: String?,
    @SerializedName("width") val width: Int?,
    @SerializedName("height") val height: Int?
)

private data class YouTubeContentDetails(
    @SerializedName("duration") val duration: String?
)

class YouTubeMetadataProvider(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val backendClient: AuthorizedBackendClient
) {

    suspend fun analyze(
        parsed: ParsedLink,
        youtubeApiKey: String,
        authorizedBackendUrl: String
    ): AnalysisResult = withContext(Dispatchers.IO) {
        val videoId = parsed.contentId
            ?: return@withContext AnalysisResult.Failure(AnalysisError.InvalidUrl)

        val canonicalUrl = UrlParser.canonicalYouTubeUrl(videoId, parsed.mediaKind)

        // Optional: Check user-configured authorized backend proxy if provided
        val backendResult = if (authorizedBackendUrl.isNotBlank()) {
            backendClient.resolveAuthorized(authorizedBackendUrl, canonicalUrl)
        } else null

        if (backendResult is AnalysisResult.Success) {
            return@withContext backendResult
        }

        // 1. Fetch official YouTube oEmbed metadata (no API key required)
        var title: String? = null
        var creatorName: String? = null
        var primaryThumb: String? = null
        var description: String? = null
        var durationSeconds: Long? = null
        var hashtags: List<String> = emptyList()
        var lastError: AnalysisError? = null

        val encodedUrl = URLEncoder.encode(canonicalUrl, "UTF-8")
        val oembedReq = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$encodedUrl&format=json")
            .header("Accept", "application/json")
            .build()

        try {
            okHttpClient.newCall(oembedReq).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val body = resp.body?.string()
                        if (!body.isNullOrBlank()) {
                            val parsedOEmbed = runCatching {
                                gson.fromJson(body, YouTubeOEmbedResponse::class.java)
                            }.getOrNull()
                            title = parsedOEmbed?.title
                            creatorName = parsedOEmbed?.authorName
                            primaryThumb = parsedOEmbed?.thumbnailUrl
                        }
                    }
                    401, 403 -> lastError = AnalysisError.PrivateContent
                    404 -> lastError = AnalysisError.UnavailableContent
                    429 -> lastError = AnalysisError.RateLimited
                    else -> lastError = AnalysisError.ServerError(resp.code)
                }
            }
        } catch (_: UnknownHostException) {
            return@withContext AnalysisResult.Failure(AnalysisError.NoInternet)
        } catch (e: IOException) {
            return@withContext AnalysisResult.Failure(
                AnalysisError.NetworkError(e.localizedMessage ?: "Unable to reach YouTube oEmbed.")
            )
        }

        // 2. If user supplied an official YouTube Data API v3 key, fetch full description/duration/tags
        if (youtubeApiKey.isNotBlank()) {
            val apiReq = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails&id=$videoId&key=${URLEncoder.encode(youtubeApiKey, "UTF-8")}")
                .header("Accept", "application/json")
                .build()
            runCatching {
                okHttpClient.newCall(apiReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string()
                        val videoResp = gson.fromJson(body, YouTubeVideosResponse::class.java)
                        val item = videoResp?.items?.firstOrNull()
                        if (item != null) {
                            title = item.snippet?.title ?: title
                            creatorName = item.snippet?.channelTitle ?: creatorName
                            description = item.snippet?.description
                            durationSeconds = TextTools.parseIsoDurationSeconds(item.contentDetails?.duration)
                            val descTags = TextTools.extractHashtags(description)
                            val apiTags = item.snippet?.tags
                                ?.map { if (it.startsWith("#")) it else "#${it.replace(" ", "")}" }
                                .orEmpty()
                            hashtags = (descTags + apiTags).distinct()
                            val bestThumb = item.snippet?.thumbnails?.let { map ->
                                map["maxres"]?.url ?: map["standard"]?.url ?: map["high"]?.url ?: map["medium"]?.url
                            }
                            if (!bestThumb.isNullOrBlank()) primaryThumb = bestThumb
                        }
                    }
                }
            }
        }

        if (title == null && lastError != null) {
            return@withContext AnalysisResult.Failure(lastError!!)
        }

        // 3. Probe real available YouTube thumbnails so we never display unavailable sizes
        val thumbFormats = mutableListOf<MediaFormatOption>()
        for ((label, thumbUrl) in UrlParser.youTubeThumbnailUrls(videoId)) {
            val headInfo = probeThumbnail(thumbUrl)
            if (headInfo.first) {
                val (w, h) = parseDimensions(label)
                thumbFormats.add(
                    MediaFormatOption(
                        id = "yt_thumb_${w}x${h}",
                        label = label,
                        extension = "jpg",
                        mimeType = "image/jpeg",
                        category = FormatCategory.THUMBNAIL,
                        url = thumbUrl,
                        width = w,
                        height = h,
                        fileSizeBytes = headInfo.second,
                        qualityTag = "${w}×${h}"
                    )
                )
            }
        }

        val effectiveThumb = thumbFormats.firstOrNull()?.url
            ?: primaryThumb
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        val notice = buildString {
            append("YouTube API policy: direct offline video/audio ripping is disabled without an authorized downloadable source.")
            if (youtubeApiKey.isBlank()) {
                append(" Add your optional YouTube Data API v3 key in Settings for full descriptions, durations, and hashtags.")
            }
            if (authorizedBackendUrl.isBlank()) {
                append(" You can save thumbnails, copy metadata, open the official player, or import user-owned videos in Tools.")
            }
        }

        AnalysisResult.Success(
            MediaItemMetadata(
                sourceUrl = parsed.originalInput,
                canonicalUrl = canonicalUrl,
                platform = Platform.YOUTUBE,
                kind = parsed.mediaKind,
                id = videoId,
                title = title ?: "YouTube Video ($videoId)",
                creatorName = creatorName,
                creatorHandle = null,
                caption = null,
                description = description,
                hashtags = hashtags,
                durationSeconds = durationSeconds,
                thumbnailUrl = effectiveThumb,
                coverUrl = effectiveThumb,
                officialPlaybackUrl = canonicalUrl,
                formats = thumbFormats,
                providerNotice = notice,
                requiresAuthorization = true,
                supportsAudioExtraction = false
            )
        )
    }

    private fun probeThumbnail(url: String): Pair<Boolean, Long?> {
        return try {
            val req = Request.Builder().url(url).head().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false to null
                val size = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
                true to size
            }
        } catch (_: Exception) {
            false to null
        }
    }

    private fun parseDimensions(label: String): Pair<Int, Int> {
        val m = Regex("""(\d+)×(\d+)""").find(label) ?: return 480 to 360
        return (m.groupValues[1].toIntOrNull() ?: 480) to (m.groupValues[2].toIntOrNull() ?: 360)
    }
}
