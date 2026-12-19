package com.vylo.downloader.parser

import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.ParsedLink
import com.vylo.core.Platform
import com.vylo.core.UrlParser
import com.vylo.downloader.data.UserSettings
import com.vylo.downloader.provider.authorized.AuthorizedMediaProvider
import com.vylo.downloader.provider.instagram.InstagramProvider
import com.vylo.downloader.provider.youtube.YouTubeMetadataProvider

class LinkAnalyzer(
    private val instagramProvider: InstagramProvider,
    private val youTubeProvider: YouTubeMetadataProvider,
    private val authorizedMediaProvider: AuthorizedMediaProvider
) {
    fun detect(rawInput: String?): ParsedLink? = UrlParser.parse(rawInput)

    suspend fun analyze(rawInput: String, settings: UserSettings): AnalysisResult {
        if (rawInput.isBlank()) {
            return AnalysisResult.Failure(AnalysisError.EmptyUrl)
        }
        val parsed = UrlParser.parse(rawInput)
            ?: return AnalysisResult.Failure(AnalysisError.InvalidUrl)

        return when (parsed.platform) {
            Platform.YOUTUBE -> youTubeProvider.analyze(
                parsed = parsed,
                youtubeApiKey = settings.youtubeApiKey,
                authorizedBackendUrl = settings.authorizedBackendUrl
            )
            Platform.INSTAGRAM -> instagramProvider.analyze(
                parsed = parsed,
                accessToken = settings.instagramAccessToken,
                authorizedBackendUrl = settings.authorizedBackendUrl
            )
            Platform.DIRECT_MEDIA -> authorizedMediaProvider.analyze(parsed)
            Platform.UNKNOWN -> AnalysisResult.Failure(AnalysisError.UnsupportedPlatform)
        }
    }
}
