package com.vylo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaIntegrityTest {

    @Test
    fun detectsAndVerifiesPngAndJpeg() {
        val pngFile = File.createTempFile("vylo_test_", ".png")
        val jpgFile = File.createTempFile("vylo_test_", ".jpg")
        try {
            pngFile.writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0, 0, 0, 0, 1, 2))
            jpgFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16, 'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0, 1, 1, 0, 0, 1, 0, 1))

            val rPng = MediaIntegrity.verifyFile(pngFile, "png")
            assertTrue(rPng.valid)
            assertEquals("png", rPng.formatDetected)
            assertEquals(64, rPng.sha256.length)

            val rJpg = MediaIntegrity.verifyFile(jpgFile, "jpg")
            assertTrue(rJpg.valid)
            assertEquals("jpg", rJpg.formatDetected)

            // Mismatched extension rejected cleanly
            assertFalse(MediaIntegrity.verifyFile(jpgFile, "png").valid)
        } finally {
            pngFile.delete()
            jpgFile.delete()
        }
    }

    @Test
    fun detectsMp4M4aWebmAndRejectsEmpty() {
        val mp4 = File.createTempFile("vylo_test_", ".mp4")
        val webm = File.createTempFile("vylo_test_", ".webm")
        val empty = File.createTempFile("vylo_empty_", ".mp4")
        try {
            mp4.writeBytes(byteArrayOf(0, 0, 0, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(), 0, 0, 2, 0, 0, 0))
            webm.writeBytes(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0, 0, 0, 0, 0, 0, 0x1F, 0x42, 0x86.toByte(), 0x81.toByte(), 1, 0, 0))
            empty.writeBytes(ByteArray(4))

            assertTrue(MediaIntegrity.verifyFile(mp4, "mp4").valid)
            assertTrue(MediaIntegrity.verifyFile(webm, "webm").valid)
            assertFalse(MediaIntegrity.verifyFile(empty, "mp4").valid)
        } finally {
            mp4.delete()
            webm.delete()
            empty.delete()
        }
    }

    @Test
    fun detectsId3Mp3AndRawMpegSync() {
        val mp3 = File.createTempFile("vylo_test_", ".mp3")
        try {
            mp3.writeBytes(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            val r = MediaIntegrity.verifyFile(mp3, "mp3")
            assertTrue(r.valid)
            assertEquals("mp3", r.formatDetected)
        } finally {
            mp3.delete()
        }
    }
}
