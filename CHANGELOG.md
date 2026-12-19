# Changelog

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
