package com.vylo.downloader.parser

import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.ParsedLink
import com.vylo.core.Platform
import com.vylo.core.UrlParser
import com.vylo.downloader.data.UserSettings
import com.vylo.downloader.engine.SealEngine
import com.vylo.downloader.provider.authorized.AuthorizedMediaProvider
import com.vylo.downloader.provider.instagram.InstagramProvider
import com.vylo.downloader.provider.youtube.YouTubeMetadataProvider
import java.util.UUID

class LinkAnalyzer(
    private val instagramProvider: InstagramProvider,
    private val youTubeProvider: YouTubeMetadataProvider,
    private val authorizedMediaProvider: AuthorizedMediaProvider,
    private val sealEngine: SealEngine? = null
) {
    fun detect(rawInput: String?): ParsedLink? = UrlParser.parse(rawInput)

    suspend fun analyze(rawInput: String, settings: UserSettings): AnalysisResult {
        if (rawInput.isBlank()) {
            return AnalysisResult.Failure(AnalysisError.EmptyUrl)
        }
        val parsed = UrlParser.parse(rawInput)
            ?: return AnalysisResult.Failure(AnalysisError.InvalidUrl)

        return when (parsed.platform) {
            Platform.YOUTUBE -> {
                // Primary: actual Seal native engine (YoutubeDL + FFmpeg) — returns REAL video/audio/thumbnail formats!
                if (sealEngine != null) {
                    val engineRes = sealEngine.fetchMetadata(parsed.normalizedUrl, "meta_${UUID.randomUUID()}")
                    if (engineRes is AnalysisResult.Success) return engineRes
                    // Preserve genuine private / unavailable / rate-limit errors directly
                    if (engineRes is AnalysisResult.Failure &&
                        (engineRes.error == AnalysisError.PrivateContent ||
                            engineRes.error == AnalysisError.UnavailableContent)
                    ) {
                        return engineRes
                    }
                    // Fallback: official YouTube oEmbed / Data API v3 metadata + probed thumbnails
                    val fallback = youTubeProvider.analyze(
                        parsed = parsed,
                        youtubeApiKey = settings.youtubeApiKey,
                        authorizedBackendUrl = settings.authorizedBackendUrl
                    )
                    if (fallback is AnalysisResult.Success && engineRes is AnalysisResult.Failure) {
                        return AnalysisResult.Success(
                            fallback.metadata.copy(
                                providerNotice = "Engine note: ${engineRes.error.message} — showing official metadata & thumbnails."
                            )
                        )
                    }
                    return fallback
                }
                youTubeProvider.analyze(parsed, settings.youtubeApiKey, settings.authorizedBackendUrl)
            }
            Platform.INSTAGRAM -> {
                if (sealEngine != null) {
                    val engineRes = sealEngine.fetchMetadata(parsed.normalizedUrl, "meta_${UUID.randomUUID()}")
                    if (engineRes is AnalysisResult.Success) return engineRes
                    if (engineRes is AnalysisResult.Failure &&
                        (engineRes.error == AnalysisError.PrivateContent ||
                            engineRes.error == AnalysisError.UnavailableContent)
                    ) {
                        return engineRes
                    }
                    val fallback = instagramProvider.analyze(
                        parsed = parsed,
                        accessToken = settings.instagramAccessToken,
                        authorizedBackendUrl = settings.authorizedBackendUrl
                    )
                    if (fallback is AnalysisResult.Success && engineRes is AnalysisResult.Failure) {
                        return AnalysisResult.Success(
                            fallback.metadata.copy(
                                providerNotice = "Engine note: ${engineRes.error.message} — showing public Meta oEmbed info."
                            )
                        )
                    }
                    return fallback
                }
                instagramProvider.analyze(parsed, settings.instagramAccessToken, settings.authorizedBackendUrl)
            }
            Platform.DIRECT_MEDIA -> authorizedMediaProvider.analyze(parsed)
            Platform.UNKNOWN -> AnalysisResult.Failure(AnalysisError.UnsupportedPlatform)
        }
    }
}
