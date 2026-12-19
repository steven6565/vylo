# Changelog

## [1.4.0] — 2026-12-19
### Added
- **Actual Seal Media Engine Integration (`SealEngine.kt`):**
  - Integrated **`io.github.junkfood02.youtubedl-android:library:0.18.1`** (embedded Python + `yt-dlp`) and **`io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1`** (native ARM64 FFmpeg) directly from Maven Central.
  - Enabled `packaging.jniLibs.useLegacyPackaging = true`, `android:extractNativeLibs="true"`, and `abiFilters("arm64-v8a")` for reliable binary extraction on Android 8–15 and compact APK size.
  - Pre-initializes `YoutubeDL.init()` + `FFmpeg.init()` asynchronously on app launch inside `VyloApplication.kt`.
  - Routes YouTube & Instagram link analysis through `SealEngine.fetchMetadata()` (`--dump-single-json`) to populate real video (MP4/WebM, 144p–4K), audio (MP3/M4A/AAC), thumbnail, and Instagram carousel formats without requiring API keys, tokens, or a backend server.
  - Routes engine downloads through `YoutubeDL.execute()` with FFmpeg video+audio merging, `-x --audio-format` audio extraction, live progress/speed/ETA parsing, `destroyProcessById()` cancellation, and atomic MediaStore saving.
- **Zero-Data-Loss Room Migration (`MIGRATION_1_2`):** Preserves all existing download history from v1.0.0–v1.3.0.
- **GPL-3.0 Compliance:** Added `LICENSE` and complete third-party attributions for Seal, youtubedl-android, yt-dlp, FFmpeg, jump3r, and AndroidX/Media3.
- Added `SealEngineParserTest` verifying real yt-dlp progress/size/speed line parsing.

### Preserved
- Exact package name (`com.vylo.downloader`), original signing certificate compatibility, VYLO branding, liquid-glass UI, themes, bubbles, 3-tab preview sheet, and animations.

## [1.3.0] — 2026-12-19
### Added
- **Native Media Engine (`engine/NativeMediaEngine.kt`):** ARM64-native codec enumeration, track/resolution/bitrate inspection, real video+audio MP4 muxing via `MediaExtractor`/`MediaMuxer`, and AndroidX Media3 `Transformer 1.4.0`.
- **Automatic Source-to-Audio Pipeline:** Authorized downloadable videos on the `AUDIO` tab can now be downloaded and converted to MP3/M4A/AAC automatically with zero manual file-selection steps (local file import preserved as an option).
- **Real Media Container & SHA-256 Verifier (`core/.../MediaIntegrity.kt`):** Validates MP4, M4A, MOV, WebM, MP3, AAC, WAV, FLAC, OGG, PNG, JPEG, WebP, and GIF headers post-download and post-conversion.
- **Independent `EngineVersionManager`:** Reports engine version, ABI (`arm64-v8a`), codec count, and locks updates during active transfers.
- **Loading Skeleton:** Smooth preview skeleton on Home while analyzing links.
- **Real Media Proof Test (`NativeMp3EncoderTest`):** Encodes a genuine 1-second 440Hz stereo MP3 via `de.sciss:jump3r` and verifies MPEG header & file size.
- **Engine Architecture & License Evaluation:** Added `docs/ENGINE_ARCHITECTURE.md` documenting Seal, NewPipe, yt-dlp, youtubedl-android, cobalt, and retired FFmpegKit.

### Fixed
- Fixed truncated **`Watch O...`** button on `MediaPreviewSheet` by giving action buttons full responsive width with `maxLines = 1, softWrap = false`.

### Preserved
- Exact package name (`com.vylo.downloader`), signing key compatibility, liquid-glass UI, logo, themes, bubbles, and animations.

## [1.2.0] — 2026-12-19
### Added
- **Redesigned `MediaPreviewSheet`:** Three animated tabs (`VIDEO | AUDIO | THUMBNAIL`) with real available format chips, JPG/PNG thumbnail conversion (genuine PNG re-encoding on-device), compact availability banners, Watch Official player button, and direct **Import Owned Video → MP3/M4A/AAC** workflow.
- **Automatic Zero-Config Settings:** Removed manual API key, token, backend URL, and GitHub repo entry dialogs from user-facing Settings. Replaced with an auto-initialized **Smart Media Engine** status card and read-only diagnostics inside **About VYLO**.
- **In-App GitHub Releases Updater:** Permanently bound to `steven6565/vylo` with silent startup check, live APK download progress bar, ZIP/APK magic-byte & size integrity verification, and user-confirmed installation.
- **Upgraded FastAPI Backend (`v1.2.0`):** Added bounded LRU TTL response cache, per-IP sliding-window rate limiter, automatic transient retry with exponential backoff, format validation, and public non-secret `/api/v1/config` endpoint.
- Compact, friendly availability notices replacing oversized technical warning boxes.

### Preserved
- Exact package name (`com.vylo.downloader`), original signing key compatibility, liquid-glass UI, logo, themes, and animations.

## [1.1.0] — 2026-12-19
### Added
- Lightweight Python **FastAPI** backend (`backend/`) ready for **Render's free hosting plan** (`render.yaml`, `requirements.txt`, `.env.example`, `backend/README.md`, `backend/test_backend.py`).
- Support for **Meta Graph v25.0 tokenless Instagram oEmbed API** directly in-app and in the FastAPI backend (with optional token override).
- Backend **YouTube Data API v3** integration via secure `YOUTUBE_API_KEY` environment variable, with automatic official oEmbed fallback.
- SSRF-protected direct HTTPS media probing and optional `AUTHORIZED_MEDIA_JSON` registry on the backend.
- Automatic backend connection testing (`GET /api/v1/health`) with live latency & provider availability matrix in **Settings → API & FastAPI Backend**.
- GitHub Releases updater pointed to `steven6565/vylo`.
- Dynamic version badge on Home screen (`v1.1.0`).

### Preserved
- Exact package name (`com.vylo.downloader`), signing compatibility, liquid-glass UI, original logo, animations, and all v1.0.0 features.

## [1.0.0] — 2026-12-19
### Added
- Original VYLO liquid-glass adaptive icon, vector assets, and Android 13+ monochrome icon.
- Animated splash sequence with converging gradient bubbles and glass reflection sweep.
- Modular Kotlin + Jetpack Compose Material 3 architecture (`:core` + `:app` with Koin DI).
- 8 live selectable color palettes + System/Dark/Light mode + visual/motion/haptics controls.
- Home dashboard with automatic platform detection, user-triggered clipboard paste, and Android Share Sheet / deep link integration.
- YouTube oEmbed + optional Data API v3 metadata provider & multi-resolution thumbnail probing.
- Instagram URL normalizer + optional Meta oEmbed API / authorized backend provider.
- Direct HTTPS authorized media probing & smart download engine with real `Range` pause/resume, live speed/ETA, queue concurrency, Wi-Fi-only gating, duplicate detection, low-storage protection, notifications, and Room recovery.
- Media Library using Android MediaStore / Scoped Storage (`Download/VYLO/{Videos,Music,Images}`) with built-in Media3 ExoPlayer video/audio playback, search, sort, rename, multi-select, share, and delete confirmation.
- Creator Toolkit with real pure-Java LAME MP3 encoding (`de.sciss:jump3r`), lossless/transcoded M4A & AAC export, video frame extractor, media info viewer, Unicode hashtag extractor, and caption copier.
- Optional GitHub Releases semantic-version update checker.
