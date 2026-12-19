package com.vylo.core

import java.net.URI
import java.util.Locale

data class ParsedLink(
    val originalInput: String,
    val normalizedUrl: String,
    val platform: Platform,
    val mediaKind: MediaKind,
    val contentId: String?,
    val host: String,
    val isHttps: Boolean,
    val fileExtension: String?
)

object UrlParser {

    private val URL_REGEX = Regex(
        """https?://[^\s<>"{}|\\^`\[\]]+""",
        RegexOption.IGNORE_CASE
    )

    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv", "m4v", "3gp")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus")
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
        "youtube-nocookie.com", "www.youtube-nocookie.com", "youtu.be"
    )

    private val INSTAGRAM_HOSTS = setOf(
        "instagram.com", "www.instagram.com", "m.instagram.com", "instagr.am"
    )

    private val YOUTUBE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val INSTAGRAM_CODE_REGEX = Regex("""^[A-Za-z0-9_-]{5,40}$""")

    /**
     * Extracts the first valid HTTP/HTTPS URL from raw user text (e.g., Android Share Sheet text).
     */
    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val trimmed = rawText.trim()
        val match = URL_REGEX.find(trimmed)?.value ?: return null
        return match.trimEnd('.', ',', ';', ')', ']', '>', '!', '?')
    }

    /**
     * Parses a raw URL or shared text snippet and identifies the platform, media type, and ID.
     */
    fun parse(rawInput: String?): ParsedLink? {
        val candidate = extractFirstUrl(rawInput) ?: return null
        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return null
        }

        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "https" && scheme != "http") return null

        val rawHost = uri.host?.lowercase(Locale.US) ?: return null
        if (rawHost.isBlank() || !rawHost.contains('.')) return null

        val path = uri.path ?: ""
        val segments = path.split('/').filter { it.isNotBlank() }
        val queryMap = parseQuery(uri.rawQuery)

        // Upgrade known platform links to HTTPS cleanly
        val normalizedUrl = if (scheme == "http" && (rawHost in YOUTUBE_HOSTS || rawHost in INSTAGRAM_HOSTS)) {
            candidate.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        } else {
            candidate
        }

        // YouTube detection
        if (rawHost in YOUTUBE_HOSTS) {
            val (ytId, ytKind) = parseYouTube(rawHost, segments, queryMap)
            if (ytId != null) {
                return ParsedLink(
                    originalInput = rawInput ?: candidate,
                    normalizedUrl = canonicalYouTubeUrl(ytId, ytKind),
                    platform = Platform.YOUTUBE,
                    mediaKind = ytKind,
                    contentId = ytId,
                    host = rawHost,
                    isHttps = true,
                    fileExtension = null
                )
            }
            return ParsedLink(
                originalInput = rawInput ?: candidate,
                normalizedUrl = normalizedUrl,
                platform = Platform.YOUTUBE,
                mediaKind = MediaKind.VIDEO,
                contentId = null,
                host = rawHost,
                isHttps = true,
                fileExtension = null
            )
        }

        // Instagram detection
        if (rawHost in INSTAGRAM_HOSTS) {
            val (igId, igKind) = parseInstagram(segments)
            val canonical = if (igId != null) {
                when (igKind) {
                    MediaKind.REEL -> "https://www.instagram.com/reel/$igId/"
                    MediaKind.VIDEO -> "https://www.instagram.com/tv/$igId/"
                    else -> "https://www.instagram.com/p/$igId/"
                }
            } else {
                normalizedUrl
            }
            return ParsedLink(
                originalInput = rawInput ?: candidate,
                normalizedUrl = canonical,
                platform = Platform.INSTAGRAM,
                mediaKind = igKind,
                contentId = igId,
                host = rawHost,
                isHttps = true,
                fileExtension = null
            )
        }

        // Direct authorized media link detection by extension
        val ext = extractExtension(path)
        if (ext != null) {
            val kind = when (ext) {
                in VIDEO_EXTENSIONS -> MediaKind.VIDEO
                in AUDIO_EXTENSIONS -> MediaKind.AUDIO
                in IMAGE_EXTENSIONS -> MediaKind.PHOTO
                else -> null
            }
            if (kind != null) {
                return ParsedLink(
                    originalInput = rawInput ?: candidate,
                    normalizedUrl = normalizedUrl,
                    platform = Platform.DIRECT_MEDIA,
                    mediaKind = kind,
                    contentId = null,
                    host = rawHost,
                    isHttps = scheme == "https",
                    fileExtension = ext
                )
            }
        }

        return ParsedLink(
            originalInput = rawInput ?: candidate,
            normalizedUrl = normalizedUrl,
            platform = Platform.UNKNOWN,
            mediaKind = MediaKind.VIDEO,
            contentId = null,
            host = rawHost,
            isHttps = scheme == "https",
            fileExtension = ext
        )
    }

    private fun parseYouTube(
        host: String,
        segments: List<String>,
        query: Map<String, String>
    ): Pair<String?, MediaKind> {
        if (host == "youtu.be") {
            val id = segments.firstOrNull()?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            return id to MediaKind.VIDEO
        }
        val first = segments.firstOrNull()?.lowercase(Locale.US)
        return when (first) {
            "watch" -> {
                val id = query["v"]?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                id to MediaKind.VIDEO
            }
            "shorts" -> {
                val id = segments.getOrNull(1)?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                id to MediaKind.SHORT
            }
            "embed", "v", "live" -> {
                val id = segments.getOrNull(1)?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                id to MediaKind.VIDEO
            }
            else -> {
                val id = query["v"]?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                id to MediaKind.VIDEO
            }
        }
    }

    private fun parseInstagram(segments: List<String>): Pair<String?, MediaKind> {
        if (segments.isEmpty()) return null to MediaKind.PHOTO
        val first = segments[0].lowercase(Locale.US)
        return when (first) {
            "reel", "reels" -> {
                val code = segments.getOrNull(1)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                code to MediaKind.REEL
            }
            "p" -> {
                val code = segments.getOrNull(1)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                code to MediaKind.PHOTO
            }
            "tv" -> {
                val code = segments.getOrNull(1)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                code to MediaKind.VIDEO
            }
            "stories" -> {
                val code = segments.getOrNull(2)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                code to MediaKind.VIDEO
            }
            "share" -> {
                val sub = segments.getOrNull(1)?.lowercase(Locale.US)
                val code = segments.getOrNull(2)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                val kind = if (sub == "reel" || sub == "reels") MediaKind.REEL else MediaKind.PHOTO
                code to kind
            }
            else -> {
                // Handle /{username}/reel/{code} or /{username}/p/{code}
                val second = segments.getOrNull(1)?.lowercase(Locale.US)
                val third = segments.getOrNull(2)?.takeIf { INSTAGRAM_CODE_REGEX.matches(it) }
                when (second) {
                    "reel", "reels" -> third to MediaKind.REEL
                    "p" -> third to MediaKind.PHOTO
                    "tv" -> third to MediaKind.VIDEO
                    else -> null to MediaKind.PHOTO
                }
            }
        }
    }

    fun canonicalYouTubeUrl(videoId: String, kind: MediaKind): String =
        if (kind == MediaKind.SHORT) "https://www.youtube.com/shorts/$videoId"
        else "https://www.youtube.com/watch?v=$videoId"

    fun youTubeThumbnailUrls(videoId: String): List<Pair<String, String>> = listOf(
        "Max HD (1280×720)" to "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
        "Standard (640×480)" to "https://i.ytimg.com/vi/$videoId/sddefault.jpg",
        "High (480×360)" to "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
        "Medium (320×180)" to "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
        "Default (120×90)" to "https://i.ytimg.com/vi/$videoId/default.jpg"
    )

    fun extractExtension(path: String): String? {
        val lastSegment = path.substringAfterLast('/')
        val dotIdx = lastSegment.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == lastSegment.lastIndex) return null
        return lastSegment.substring(dotIdx + 1).lowercase(Locale.US)
            .takeIf { it.length in 2..5 && it.all { ch -> ch.isLetterOrDigit() } }
    }

    fun isDirectMediaExtension(ext: String?): Boolean {
        if (ext == null) return false
        val low = ext.lowercase(Locale.US)
        return low in VIDEO_EXTENSIONS || low in AUDIO_EXTENSIONS || low in IMAGE_EXTENSIONS
    }

    fun extensionToMimeType(ext: String): String = when (ext.lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "3gp" -> "video/3gpp"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        "opus" -> "audio/opus"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        else -> "application/octet-stream"
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx)
                val value = pair.substring(idx + 1)
                result[key] = value
            }
        }
        return result
    }
}
