package com.vylo.downloader

import com.vylo.downloader.engine.SealEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SealEngineParserTest {

    @Test
    fun parsesDownloadProgressLineWithSizeAndSpeed() {
        val (total, speed) = SealEngine.parseProgressLine(
            "[download]  42.3% of   15.20MiB at    2.50MiB/s ETA 00:04"
        )
        assertTrue("Expected ~15.2 MiB, got $total", total in 15_000_000L..16_500_000L)
        assertTrue("Expected ~2.5 MiB/s, got $speed", speed in 2_400_000L..2_700_000L)
    }

    @Test
    fun parsesEstimatedSizeWithoutSpeed() {
        val (total, speed) = SealEngine.parseProgressLine(
            "[download]  10.0% of ~  8.00MiB"
        )
        assertTrue("Expected ~8 MiB, got $total", total in 8_000_000L..8_600_000L)
        assertEquals(0L, speed)
    }

    @Test
    fun handlesNonProgressLinesGracefully() {
        val (total, speed) = SealEngine.parseProgressLine("[Merger] Merging formats into output.mp4")
        assertEquals(-1L, total)
        assertEquals(0L, speed)
    }
}
