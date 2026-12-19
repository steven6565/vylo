package com.vylo.core

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

data class IntegrityReport(
    val valid: Boolean,
    val extension: String,
    val sizeBytes: Long,
    val sha256: String,
    val formatDetected: String,
    val detail: String
)

/**
 * Pure Kotlin media container header & SHA-256 integrity verifier.
 * Runs identically in JVM unit tests and on Android runtime.
 */
object MediaIntegrity {

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun detectFormat(header: ByteArray, length: Int): String? {
        if (length < 4) return null
        fun b(i: Int): Int = header[i].toInt() and 0xFF

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (length >= 8 && b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47 &&
            b(4) == 0x0D && b(5) == 0x0A && b(6) == 0x1A && b(7) == 0x0A
        ) return "png"

        // JPEG: FF D8 FF
        if (b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF) return "jpg"

        // GIF
        if (length >= 6 && b(0) == 'G'.code && b(1) == 'I'.code && b(2) == 'F'.code) return "gif"

        // RIFF containers (WAV / WEBP)
        if (length >= 12 && b(0) == 'R'.code && b(1) == 'I'.code && b(2) == 'F'.code && b(3) == 'F'.code) {
            if (b(8) == 'W'.code && b(9) == 'A'.code && b(10) == 'V'.code && b(11) == 'E'.code) return "wav"
            if (b(8) == 'W'.code && b(9) == 'E'.code && b(10) == 'B'.code && b(11) == 'P'.code) return "webp"
        }

        // ISO BMFF (MP4 / M4A / MOV / 3GP): "ftyp" at offset 4
        if (length >= 12 && b(4) == 'f'.code && b(5) == 't'.code && b(6) == 'y'.code && b(7) == 'p'.code) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            return when {
                brand.startsWith("m4a") || brand.startsWith("m4b") -> "m4a"
                brand.startsWith("qt") -> "mov"
                else -> "mp4"
            }
        }

        // EBML (WebM / MKV): 1A 45 DF A3
        if (b(0) == 0x1A && b(1) == 0x45 && b(2) == 0xDF && b(3) == 0xA3) return "webm"

        // FLAC
        if (b(0) == 'f'.code && b(1) == 'L'.code && b(2) == 'a'.code && b(3) == 'C'.code) return "flac"

        // OGG / OPUS
        if (b(0) == 'O'.code && b(1) == 'g'.code && b(2) == 'g'.code && b(3) == 'S'.code) return "ogg"

        // MP3 with ID3v2 header
        if (b(0) == 'I'.code && b(1) == 'D'.code && b(2) == '3'.code) return "mp3"

        // ADTS AAC or raw MPEG Layer III sync word
        if (b(0) == 0xFF) {
            val second = b(1)
            // MPEG frame sync (11 bits set) & Layer III (bits 2..1 == 01)
            if ((second and 0xE0) == 0xE0 && (second and 0x06) == 0x02) return "mp3"
            // ADTS AAC sync (12 bits set, layer == 00)
            if ((second and 0xF6) == 0xF0) return "aac"
        }

        return null
    }

    fun verifyFile(file: File, expectedExtension: String): IntegrityReport {
        val ext = expectedExtension.trimStart('.').lowercase(Locale.US)
        if (!file.exists() || !file.isFile) {
            return IntegrityReport(false, ext, 0L, "", "missing", "File does not exist.")
        }
        val size = file.length()
        if (size < 16L) {
            return IntegrityReport(false, ext, size, "", "empty", "File is empty or truncated ($size bytes).")
        }

        val header = ByteArray(16)
        val read = FileInputStream(file).use { it.read(header) }
        val detected = detectFormat(header, read) ?: "unknown"
        val hash = sha256Hex(file)

        val compatible = when (ext) {
            "mp4", "m4v" -> detected == "mp4" || detected == "m4a"
            "m4a" -> detected == "m4a" || detected == "mp4"
            "mov" -> detected == "mov" || detected == "mp4"
            "webm", "mkv" -> detected == "webm"
            "mp3" -> detected == "mp3"
            "aac" -> detected == "aac" || detected == "m4a" || detected == "mp4"
            "jpg", "jpeg" -> detected == "jpg"
            "png" -> detected == "png"
            "webp" -> detected == "webp"
            "gif" -> detected == "gif"
            "wav" -> detected == "wav"
            "flac" -> detected == "flac"
            "ogg", "opus" -> detected == "ogg"
            else -> detected != "unknown"
        }

        return if (compatible) {
            IntegrityReport(true, ext, size, hash, detected, "Verified $detected container ($size bytes).")
        } else {
            IntegrityReport(
                false,
                ext,
                size,
                hash,
                detected,
                "Expected .$ext but detected '$detected' header."
            )
        }
    }
}
