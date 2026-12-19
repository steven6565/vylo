package com.vylo.core

import java.util.Locale
import kotlin.math.max

object TextTools {

    // Matches Unicode hashtags across Latin, Arabic/Urdu, Devanagari, Cyrillic, CJK, etc.
    private val HASHTAG_REGEX = Regex("""#([\p{L}\p{N}_][\p{L}\p{N}_\u200C\u200D]{0,99})""")
    private val MENTION_REGEX = Regex("""@([A-Za-z0-9._]{1,30})""")
    private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val ISO_DURATION_REGEX = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""")

    /**
     * Extracts unique hashtags in order of appearance (preserves # prefix and Unicode).
     */
    fun extractHashtags(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (match in HASHTAG_REGEX.findAll(text)) {
            val tag = "#${match.groupValues[1]}"
            seen.add(tag)
        }
        return seen.toList()
    }

    /**
     * Extracts unique @mentions in order of appearance.
     */
    fun extractMentions(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (match in MENTION_REGEX.findAll(text)) {
            seen.add("@${match.groupValues[1]}")
        }
        return seen.toList()
    }

    /**
     * Sanitizes any string into a safe Android/POSIX/Windows filename preserving optional extension.
     */
    fun sanitizeFilename(rawName: String, defaultExtension: String? = null, maxLength: Int = 96): String {
        val cleanedInput = rawName
            .replace(ILLEGAL_FILENAME_CHARS, "_")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .trim('.')

        val extFromName = UrlParser.extractExtension(cleanedInput)
        val finalExt = (defaultExtension ?: extFromName ?: "")
            .trimStart('.')
            .lowercase(Locale.US)
            .filter { it.isLetterOrDigit() }

        val base = if (extFromName != null && cleanedInput.lowercase(Locale.US).endsWith(".$extFromName")) {
            cleanedInput.dropLast(extFromName.length + 1)
        } else {
            cleanedInput
        }.trim().trim('_', ' ', '.').ifBlank { "vylo_media_${System.currentTimeMillis()}" }

        val allowedBaseLen = max(16, maxLength - (if (finalExt.isNotEmpty()) finalExt.length + 1 else 0))
        val safeBase = base.take(allowedBaseLen).trimEnd('.', ' ', '_')
        return if (finalExt.isNotEmpty()) "$safeBase.$finalExt" else safeBase
    }

    /**
     * Parses YouTube ISO-8601 duration strings (e.g. "PT1H2M15S") into seconds.
     */
    fun parseIsoDurationSeconds(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val match = ISO_DURATION_REGEX.matchEntire(iso.trim().uppercase(Locale.US)) ?: return null
        val hours = match.groupValues[1].toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLongOrNull() ?: 0L
        val seconds = match.groupValues[3].toLongOrNull() ?: 0L
        return hours * 3600L + minutes * 60L + seconds
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "--:--"
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatDurationMs(ms: Long): String = formatDuration(ms / 1000L)

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Unknown size"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSecond)}/s"
    }

    fun formatEta(remainingBytes: Long, bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L || remainingBytes <= 0L) return "--"
        val secs = remainingBytes / bytesPerSecond
        return when {
            secs < 60L -> "${secs}s left"
            secs < 3600L -> "${secs / 60L}m ${secs % 60L}s left"
            else -> "${secs / 3600L}h ${(secs % 3600L) / 60L}m left"
        }
    }
}
