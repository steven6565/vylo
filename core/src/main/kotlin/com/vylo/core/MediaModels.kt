package com.vylo.core

enum class Platform(val displayName: String) {
    INSTAGRAM("Instagram"),
    YOUTUBE("YouTube"),
    DIRECT_MEDIA("Direct Media"),
    UNKNOWN("Unsupported")
}

enum class MediaKind(val displayName: String) {
    VIDEO("Video"),
    REEL("Reel"),
    SHORT("Short"),
    AUDIO("Audio"),
    PHOTO("Photo"),
    CAROUSEL("Carousel"),
    COVER("Cover"),
    THUMBNAIL("Thumbnail")
}

enum class VideoQuality(val label: String, val height: Int) {
    P360("360p", 360),
    P480("480p", 480),
    P720("720p HD", 720),
    P1080("1080p Full HD", 1080),
    P1440("1440p QHD", 1440),
    P2160("4K", 2160);

    companion object {
        fun fromHeight(h: Int?): VideoQuality? =
            when {
                h == null -> null
                h >= 2160 -> P2160
                h >= 1440 -> P1440
                h >= 1080 -> P1080
                h >= 720 -> P720
                h >= 480 -> P480
                else -> P360
            }
    }
}

enum class AudioQuality(val label: String, val kbps: Int) {
    KBPS_128("128 kbps", 128),
    KBPS_192("192 kbps", 192),
    KBPS_256("256 kbps", 256),
    KBPS_320("320 kbps", 320);

    companion object {
        fun fromKbps(kbps: Int): AudioQuality =
            entries.minByOrNull { kotlin.math.abs(it.kbps - kbps) } ?: KBPS_192
    }
}

enum class FormatCategory {
    VIDEO,
    AUDIO,
    COVER,
    THUMBNAIL,
    PHOTO
}

enum class MediaCategory(val label: String) {
    ALL("All Media"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    IMAGES("Images"),
    COVERS("Covers"),
    THUMBNAILS("Thumbnails")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class MediaFormatOption(
    val id: String,
    val label: String,
    val extension: String,
    val mimeType: String,
    val category: FormatCategory,
    val url: String,
    val width: Int? = null,
    val height: Int? = null,
    val bitrateKbps: Int? = null,
    val fileSizeBytes: Long? = null,
    val qualityTag: String? = null,
    val formatSelector: String? = null,
    val isEngineTask: Boolean = false,
    val mergeOutputFormat: String? = null,
    val extractAudioFormat: String? = null
)

data class CarouselItem(
    val index: Int,
    val kind: MediaKind,
    val thumbnailUrl: String?,
    val downloadUrl: String?,
    val mimeType: String,
    val fileSizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null
)

data class MediaItemMetadata(
    val sourceUrl: String,
    val canonicalUrl: String,
    val platform: Platform,
    val kind: MediaKind,
    val id: String?,
    val title: String,
    val creatorName: String?,
    val creatorHandle: String?,
    val caption: String?,
    val description: String?,
    val hashtags: List<String>,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val coverUrl: String?,
    val officialPlaybackUrl: String?,
    val formats: List<MediaFormatOption>,
    val carouselItems: List<CarouselItem> = emptyList(),
    val providerNotice: String? = null,
    val requiresAuthorization: Boolean = false,
    val supportsAudioExtraction: Boolean = false,
    val isLiveOrProtected: Boolean = false
)

sealed class AnalysisError(val title: String, val message: String, val retryable: Boolean) {
    data object EmptyUrl : AnalysisError(
        "No Link Entered",
        "Paste an Instagram, YouTube, or direct authorized media HTTPS link to analyze.",
        false
    )
    data object InvalidUrl : AnalysisError(
        "Invalid URL",
        "That doesn't look like a valid HTTPS link. Please double-check the URL and try again.",
        false
    )
    data object UnsupportedPlatform : AnalysisError(
        "Unsupported Platform",
        "VYLO currently supports Instagram, YouTube metadata/thumbnails, and direct authorized media URLs.",
        false
    )
    data object NoInternet : AnalysisError(
        "No Internet Connection",
        "Please check your Wi-Fi or mobile data connection and try again.",
        true
    )
    data object PrivateContent : AnalysisError(
        "Private or Restricted Content",
        "This content is private or requires login. VYLO respects platform privacy and never bypasses authentication.",
        false
    )
    data object UnavailableContent : AnalysisError(
        "Content Unavailable",
        "This media could not be found. It may have been deleted, expired, or made unavailable.",
        true
    )
    data object RestrictedDownload : AnalysisError(
        "Download Restricted",
        "Direct offline download isn't permitted or authorized for this source. You can still preview details, copy text, or save permitted thumbnails.",
        false
    )
    data object RateLimited : AnalysisError(
        "Too Many Requests",
        "The platform temporarily rate-limited requests. Please wait a moment before trying again.",
        true
    )
    data object ExpiredUrl : AnalysisError(
        "Expired Media Link",
        "This temporary download URL has expired. Re-analyze the original link to refresh it.",
        true
    )
    data object UnsupportedFormat : AnalysisError(
        "Unsupported Format",
        "This link doesn't point to a supported media format.",
        false
    )
    data class ServerError(val code: Int, val detail: String? = null) : AnalysisError(
        "Server Error ($code)",
        detail ?: "The remote server returned an unexpected response. Please try again later.",
        true
    )
    data class NetworkError(val detail: String) : AnalysisError(
        "Connection Failed",
        detail,
        true
    )
}

sealed class AnalysisResult {
    data class Success(val metadata: MediaItemMetadata) : AnalysisResult()
    data class Failure(val error: AnalysisError) : AnalysisResult()
}
