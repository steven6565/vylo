package com.vylo.downloader.provider.instagram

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
import com.vylo.downloader.provider.authorized.AuthorizedBackendClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.net.UnknownHostException

private data class InstagramOEmbedResponse(
    @SerializedName("title") val title: String?,
    @SerializedName("author_name") val authorName: String?,
    @SerializedName("author_url") val authorUrl: String?,
    @SerializedName("thumbnail_url") val thumbnailUrl: String?,
    @SerializedName("thumbnail_width") val thumbnailWidth: Int?,
    @SerializedName("thumbnail_height") val thumbnailHeight: Int?
)

class InstagramProvider(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val backendClient: AuthorizedBackendClient
) {

    suspend fun analyze(
        parsed: ParsedLink,
        accessToken: String,
        authorizedBackendUrl: String
    ): AnalysisResult = withContext(Dispatchers.IO) {
        val code = parsed.contentId
        if (code.isNullOrBlank()) {
            return@withContext AnalysisResult.Failure(AnalysisError.InvalidUrl)
        }

        val canonicalUrl = parsed.normalizedUrl

        // 1. Prefer user-configured authorized backend proxy if set
        if (authorizedBackendUrl.isNotBlank()) {
            val proxyResult = backendClient.resolveAuthorized(authorizedBackendUrl, canonicalUrl)
            if (proxyResult is AnalysisResult.Success) {
                return@withContext proxyResult
            }
        }

        // 2. Current Meta Graph v25.0 Instagram oEmbed (supports TOKENLESS public posts/Reels/videos!)
        // If user supplies an optional Meta access token, include it; otherwise call tokenlessly.
        val encodedUrl = URLEncoder.encode(canonicalUrl, "UTF-8")
        val oembedUrl = buildString {
            append("https://graph.facebook.com/v25.0/instagram_oembed?url=$encodedUrl")
            if (accessToken.isNotBlank()) {
                append("&access_token=${URLEncoder.encode(accessToken, "UTF-8")}")
            }
        }
        val isTokenless = accessToken.isBlank()
        val req = Request.Builder()
            .url(oembedUrl)
            .header("Accept", "application/json")
            .build()

        try {
            okHttpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val body = resp.body?.string()
                        val oembed = runCatching {
                            gson.fromJson(body, InstagramOEmbedResponse::class.java)
                        }.getOrNull()
                        if (oembed != null) {
                            val caption = oembed.title
                            val hashtags = TextTools.extractHashtags(caption)
                            val formats = mutableListOf<MediaFormatOption>()
                            oembed.thumbnailUrl?.takeIf { it.startsWith("https://") }?.let { thumbUrl ->
                                formats.add(
                                    MediaFormatOption(
                                        id = "ig_cover",
                                        label = if (parsed.mediaKind == MediaKind.REEL) "Reel Cover Photo" else "Media Thumbnail",
                                        extension = "jpg",
                                        mimeType = "image/jpeg",
                                        category = if (parsed.mediaKind == MediaKind.REEL) FormatCategory.COVER else FormatCategory.THUMBNAIL,
                                        url = thumbUrl,
                                        width = oembed.thumbnailWidth,
                                        height = oembed.thumbnailHeight,
                                        qualityTag = if (oembed.thumbnailWidth != null && oembed.thumbnailHeight != null)
                                            "${oembed.thumbnailWidth}×${oembed.thumbnailHeight}" else "Original"
                                    )
                                )
                            }
                            return@withContext AnalysisResult.Success(
                                MediaItemMetadata(
                                    sourceUrl = parsed.originalInput,
                                    canonicalUrl = canonicalUrl,
                                    platform = Platform.INSTAGRAM,
                                    kind = parsed.mediaKind,
                                    id = code,
                                    title = caption?.lineSequence()?.firstOrNull()?.take(80)
                                        ?: "Instagram ${parsed.mediaKind.displayName}",
                                    creatorName = oembed.authorName,
                                    creatorHandle = oembed.authorName?.let { "@${it.trimStart('@')}" },
                                    caption = caption,
                                    description = caption,
                                    hashtags = hashtags,
                                    durationSeconds = null,
                                    thumbnailUrl = oembed.thumbnailUrl,
                                    coverUrl = oembed.thumbnailUrl,
                                    officialPlaybackUrl = canonicalUrl,
                                    formats = formats,
                                    providerNotice = if (isTokenless) {
                                        "Fetched via Meta's official v25.0 tokenless Instagram oEmbed API. Direct video downloads require an authorized backend source."
                                    } else {
                                        "Fetched via official Meta oEmbed API. Direct video downloads require an authorized backend source."
                                    },
                                    requiresAuthorization = false,
                                    supportsAudioExtraction = false
                                )
                            )
                        }
                    }
                    400 -> {
                        val raw = resp.body?.string().orEmpty()
                        if (raw.contains("2207045") || raw.contains("does not exist", ignoreCase = true)) {
                            return@withContext AnalysisResult.Failure(AnalysisError.UnavailableContent)
                        }
                        return@withContext AnalysisResult.Failure(AnalysisError.PrivateContent)
                    }
                    401, 403 -> return@withContext AnalysisResult.Failure(
                        AnalysisError.ServerError(
                            resp.code,
                            if (isTokenless) "This Instagram media is private or embedding is disabled."
                            else "Your Instagram Meta Access Token was rejected or lacks oEmbed permissions."
                        )
                    )
                    404 -> return@withContext AnalysisResult.Failure(AnalysisError.UnavailableContent)
                    429 -> return@withContext AnalysisResult.Failure(AnalysisError.RateLimited)
                    else -> return@withContext AnalysisResult.Failure(AnalysisError.ServerError(resp.code))
                }
            }
        } catch (_: UnknownHostException) {
            return@withContext AnalysisResult.Failure(AnalysisError.NoInternet)
        } catch (e: IOException) {
            return@withContext AnalysisResult.Failure(
                AnalysisError.NetworkError(e.localizedMessage ?: "Failed to connect to Meta Graph API.")
            )
        }

        // 3. Fallback canonical response if response body was empty
        AnalysisResult.Success(
            MediaItemMetadata(
                sourceUrl = parsed.originalInput,
                canonicalUrl = canonicalUrl,
                platform = Platform.INSTAGRAM,
                kind = parsed.mediaKind,
                id = code,
                title = "Instagram ${parsed.mediaKind.displayName} ($code)",
                creatorName = null,
                creatorHandle = null,
                caption = null,
                description = null,
                hashtags = emptyList(),
                durationSeconds = null,
                thumbnailUrl = null,
                coverUrl = null,
                officialPlaybackUrl = canonicalUrl,
                formats = emptyList(),
                providerNotice = "Unable to retrieve public oEmbed metadata for this Instagram link. It may be private, deleted, or embedding may be disabled.",
                requiresAuthorization = true,
                supportsAudioExtraction = false
            )
        )
    }
}
