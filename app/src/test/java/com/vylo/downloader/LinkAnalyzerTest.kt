package com.vylo.downloader

import com.google.gson.Gson
import com.vylo.core.AnalysisError
import com.vylo.core.AnalysisResult
import com.vylo.core.UrlParser
import com.vylo.downloader.data.UserSettings
import com.vylo.downloader.parser.LinkAnalyzer
import com.vylo.downloader.provider.authorized.AuthorizedBackendClient
import com.vylo.downloader.provider.authorized.AuthorizedMediaProvider
import com.vylo.downloader.provider.authorized.BackendConnectionStatus
import com.vylo.downloader.provider.instagram.InstagramProvider
import com.vylo.downloader.provider.youtube.YouTubeMetadataProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkAnalyzerTest {

    private val client = OkHttpClient()
    private val gson = Gson()
    private val backend = AuthorizedBackendClient(client, gson)
    private val analyzer = LinkAnalyzer(
        instagramProvider = InstagramProvider(client, gson, backend),
        youTubeProvider = YouTubeMetadataProvider(client, gson, backend),
        authorizedMediaProvider = AuthorizedMediaProvider(client)
    )

    @Test
    fun emptyUrlReturnsEmptyError() = runTest {
        val res = analyzer.analyze("   ", UserSettings())
        assertTrue(res is AnalysisResult.Failure && res.error == AnalysisError.EmptyUrl)
    }

    @Test
    fun invalidUrlReturnsInvalidError() = runTest {
        val res = analyzer.analyze("hello world", UserSettings())
        assertTrue(res is AnalysisResult.Failure && res.error == AnalysisError.InvalidUrl)
    }

    @Test
    fun unsupportedHostReturnsUnsupportedError() = runTest {
        val res = analyzer.analyze("https://example.org/some/article", UserSettings())
        assertTrue(res is AnalysisResult.Failure && res.error == AnalysisError.UnsupportedPlatform)
    }

    @Test
    fun backendHealthRejectsHttpAndBlank() = runTest {
        assertTrue(backend.checkHealth("") is BackendConnectionStatus.NotConfigured)
        val httpRes = backend.checkHealth("http://example.com")
        assertTrue(httpRes is BackendConnectionStatus.Failed)
    }

    @Test
    fun httpDirectMediaRejectedByHttpsPolicy() = runTest {
        val parsed = UrlParser.parse("http://example.com/file.mp4")!!
        val res = AuthorizedMediaProvider(client).analyze(parsed)
        assertTrue(res is AnalysisResult.Failure && res.error == AnalysisError.InvalidUrl)
    }

    @Test
    fun mockWebServerDirectMediaProbeEnforcesHttpsPolicy() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", "1048576")
        )
        server.start()
        try {
            val httpUrl = server.url("/sample.mp4").toString().replace("localhost", "127.0.0.1")
            val parsed = UrlParser.parse(httpUrl)!!
            val res = AuthorizedMediaProvider(client).analyze(parsed)
            assertEquals(AnalysisResult.Failure(AnalysisError.InvalidUrl), res)
        } finally {
            server.shutdown()
        }
    }
}
