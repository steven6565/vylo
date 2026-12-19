package com.vylo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun parseYouTubeStandardWatchUrl() {
        val parsed = UrlParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertNotNull(parsed)
        assertEquals(Platform.YOUTUBE, parsed?.platform)
        assertEquals(MediaKind.VIDEO, parsed?.mediaKind)
        assertEquals("dQw4w9WgXcQ", parsed?.contentId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", parsed?.normalizedUrl)
    }

    @Test
    fun parseYouTubeShortAndShortenedUrl() {
        val short = UrlParser.parse("https://youtube.com/shorts/abcdefghijk?feature=share")
        assertEquals(Platform.YOUTUBE, short?.platform)
        assertEquals(MediaKind.SHORT, short?.mediaKind)
        assertEquals("abcdefghijk", short?.contentId)

        val youtuBe = UrlParser.parse("Watch this! https://youtu.be/dQw4w9WgXcQ?t=42.")
        assertEquals(Platform.YOUTUBE, youtuBe?.platform)
        assertEquals("dQw4w9WgXcQ", youtuBe?.contentId)
    }

    @Test
    fun parseInstagramReelAndPostUrls() {
        val reel = UrlParser.parse("https://www.instagram.com/reel/CxYz123AbCd/")
        assertEquals(Platform.INSTAGRAM, reel?.platform)
        assertEquals(MediaKind.REEL, reel?.mediaKind)
        assertEquals("CxYz123AbCd", reel?.contentId)

        val post = UrlParser.parse("https://instagram.com/p/B12345_abc/")
        assertEquals(Platform.INSTAGRAM, post?.platform)
        assertEquals(MediaKind.PHOTO, post?.mediaKind)
        assertEquals("B12345_abc", post?.contentId)

        val userReel = UrlParser.parse("https://www.instagram.com/creator_name/reel/AbCdEfGh123/")
        assertEquals(Platform.INSTAGRAM, userReel?.platform)
        assertEquals(MediaKind.REEL, userReel?.mediaKind)
        assertEquals("AbCdEfGh123", userReel?.contentId)
    }

    @Test
    fun parseDirectMediaAndUnknownUrls() {
        val mp4 = UrlParser.parse("https://cdn.example.com/videos/sample_clip.mp4")
        assertEquals(Platform.DIRECT_MEDIA, mp4?.platform)
        assertEquals(MediaKind.VIDEO, mp4?.mediaKind)
        assertEquals("mp4", mp4?.fileExtension)

        val mp3 = UrlParser.parse("https://cdn.example.com/audio/track.mp3")
        assertEquals(Platform.DIRECT_MEDIA, mp3?.platform)
        assertEquals(MediaKind.AUDIO, mp3?.mediaKind)

        val img = UrlParser.parse("https://cdn.example.com/images/cover.webp")
        assertEquals(Platform.DIRECT_MEDIA, img?.platform)
        assertEquals(MediaKind.PHOTO, img?.mediaKind)

        val unknown = UrlParser.parse("https://example.com/page")
        assertEquals(Platform.UNKNOWN, unknown?.platform)

        assertNull(UrlParser.parse("not a url at all"))
        assertNull(UrlParser.parse(""))
    }

    @Test
    fun extractMultilingualUnicodeHashtags() {
        val caption = "Sunset vibes 🌅 #Travel #Photography #سفر #फ़ोटोग्राफ़ी #여행 #travel_2026 #Travel"
        val tags = TextTools.extractHashtags(caption)
        assertTrue(tags.contains("#Travel"))
        assertTrue(tags.contains("#Photography"))
        assertTrue(tags.contains("#سفر"))
        assertTrue(tags.contains("#여행"))
        assertTrue(tags.contains("#travel_2026"))
        assertEquals(1, tags.count { it == "#Travel" })
    }

    @Test
    fun sanitizeFilenamesSafely() {
        val dirty = """My Video: 2026/01/01 <Best>*?"Clip"|?.mp4"""
        val clean = TextTools.sanitizeFilename(dirty, "mp4")
        assertFalse(clean.contains('/'))
        assertFalse(clean.contains(':'))
        assertFalse(clean.contains('*'))
        assertFalse(clean.contains('?'))
        assertFalse(clean.contains('<'))
        assertTrue(clean.endsWith(".mp4"))
    }

    @Test
    fun formatDurationsBytesAndIso() {
        assertEquals(3725L, TextTools.parseIsoDurationSeconds("PT1H2M5S"))
        assertEquals(90L, TextTools.parseIsoDurationSeconds("PT1M30S"))
        assertEquals("1:02:05", TextTools.formatDuration(3725L))
        assertEquals("1:30", TextTools.formatDuration(90L))
        assertEquals("1.00 MB", TextTools.formatBytes(1024L * 1024L))
        assertEquals("20s left", TextTools.formatEta(2000L, 100L))
    }

    @Test
    fun semverUpdateComparatorOnlyAcceptsNewerStable() {
        assertTrue(VersionComparator.isNewer("1.0.0", "v1.0.1"))
        assertTrue(VersionComparator.isNewer("1.0.0", "1.2.0"))
        assertTrue(VersionComparator.isNewer("1.0.0", "2.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "v1.0.0"))
        assertFalse(VersionComparator.isNewer("1.2.0", "1.1.9"))
        assertFalse(VersionComparator.isNewer("1.0.0", "v1.1.0-beta.1"))
        assertFalse(VersionComparator.isNewer("1.0.0", "invalid-tag"))
    }

    @Test
    fun youtubeThumbnailUrlsAllHttps() {
        val list = UrlParser.youTubeThumbnailUrls("dQw4w9WgXcQ")
        assertEquals(5, list.size)
        assertTrue(list.all { it.second.startsWith("https://i.ytimg.com/vi/dQw4w9WgXcQ/") })
    }
}
