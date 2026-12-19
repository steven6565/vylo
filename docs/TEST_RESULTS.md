# Test & Verification Results — VYLO v1.0.0

**Date:** 2026-12-19  
**Artifact:** `output/VYLO-v1.0.0.apk` (24 MB debug APK, signed with APK Signature Scheme v2)  
**SHA-256:** `2dca06ddf650ebd6d31681da07fcd3b486f749827258e193388cb37d3fe39bf9`

## 1. Gradle Build & Compilation
- Initial clean build (`clean assembleDebug :core:test :app:testDebugUnitTest :app:lintDebug`): **PASSED**
- Post-fix incremental rebuild (`assembleDebug :app:lintDebug :core:test :app:testDebugUnitTest`): **PASSED** (0 errors, 0 Kotlin compiler warnings)
- Environment: Termux Android (aarch64), OpenJDK 17, Gradle 8.9, AGP 8.5.2, Kotlin 1.9.24, Android SDK 34, native aarch64 `aapt2`.

## 2. Automated Unit Tests (14/14 Passed)
### `:core` (`CoreLogicTest` — 9/9 passed)
- `parseYouTubeStandardWatchUrl` — PASSED
- `parseYouTubeShortAndShortenedUrl` — PASSED
- `parseInstagramReelAndPostUrls` — PASSED
- `parseDirectMediaAndUnknownUrls` — PASSED
- `extractMultilingualUnicodeHashtags` (Latin, Arabic/Urdu, Devanagari, Korean, dedup) — PASSED
- `sanitizeFilenamesSafely` — PASSED
- `formatDurationsBytesAndIso` — PASSED
- `semverUpdateComparatorOnlyAcceptsNewerStable` — PASSED
- `youtubeThumbnailUrlsAllHttps` — PASSED

### `:app` (`LinkAnalyzerTest` — 5/5 passed)
- `emptyUrlReturnsEmptyError` — PASSED
- `invalidUrlReturnsInvalidError` — PASSED
- `unsupportedHostReturnsUnsupportedError` — PASSED
- `instagramWithoutTokenReturnsPolicyNoticeHonestly` — PASSED
- `httpDirectMediaRejectedByHttpsPolicy` — PASSED

## 3. APK Verification
- `apksigner verify output/VYLO-v1.0.0.apk`: **Verified (v2 scheme, 1 signer)**
- `aapt2 dump badging`:
  - Package: `com.vylo.downloader`
  - `versionCode`: `1`, `versionName`: `1.0.0`
  - `minSdkVersion`: `26` (Android 8.0)
  - `targetSdkVersion`: `34` (Android 14)
  - Adaptive launcher background, foreground gradient vector drawables, monochrome icon, `AndroidManifest.xml`, and DEX files verified present inside the APK.

## 4. Android Lint Summary
- Fixed `WrongConstant` in `MediaConverter.kt` (explicitly mapping `MediaExtractor.SAMPLE_FLAG_*` to `MediaCodec.BUFFER_FLAG_*`).
- Fixed `UnusedMaterial3ScaffoldPaddingParameter` in `MainActivity.kt`.
- Fixed all 3 `AutoMirrored` icon deprecation warnings in `LibraryScreen.kt` and `MediaPreviewSheet.kt`.
- Remaining 3 `MissingPermission` notices in `DownloadNotificationHelper.kt` are static-analysis false positives from `NotificationManagerCompat.notify(...)` being guarded inside helper method `canPostNotifications()` (which explicitly checks `Manifest.permission.POST_NOTIFICATIONS` on Android 13+).

## 5. Live Network Endpoint Verification
- Official YouTube oEmbed API (`https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=jNQXAC9IVRw&format=json`): **200 OK** (returned real title `"Me at the zoo"`, author `"jawed"`, and thumbnail URL).

## 6. Features Requiring External Credentials or On-Device Manual Testing
- **Manual UI/Device QA (no ADB/emulator attached in this Termux container):** Interactive splash animation, theme switching across all 8 palettes, Android Share Sheet intake, runtime permission dialogs, Media3 video/audio playback UI, real device file download pause/resume, and local MP3/M4A/frame extraction should be smoke-tested directly by installing `output/VYLO-v1.0.0.apk` on your Android device (Android 15, CPH2413).
- **Optional External Credentials (never hardcoded):**
  - YouTube Data API v3 key (for full descriptions, durations, and tags).
  - Meta / Instagram oEmbed Access Token (for official Instagram metadata/covers).
  - Authorized HTTPS backend URL (for permitted video/audio streams from YouTube/Instagram).
  - Release signing keystore (not provided; deliverable is an installable debug-signed APK).
