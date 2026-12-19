# VYLO — Premium Android Media Downloader v1.4.0

<p align="center">
  <img src="assets/logo/vylo-icon-256.png" width="128" height="128" alt="VYLO Logo" />
</p>

<p align="center">
  <strong>Paste. Download. Enjoy.</strong><br/>
  A native Kotlin & Jetpack Compose Material 3 Android media utility with liquid-glass aesthetics, real background downloads, pure on-device MP3/M4A/AAC conversion, and policy-compliant platform integrations.
</p>

---

## Identity
- **App Name:** VYLO – Media Downloader
- **Version:** `1.4.0` (`versionCode 5`) · **License:** GPL-3.0 (see [`LICENSE`](LICENSE))
- **Package Name:** `com.vylo.downloader`
- **Developer:** Suhail Butt
- **Platform:** Android 8.0+ (`minSdk 26`, `targetSdk 34`, `compileSdk 34`)
- **Stack:** Kotlin 1.9.24 · Jetpack Compose · Material 3 · MVVM · Coroutines/Flow · Room (KSP) · DataStore · OkHttp/Retrofit · Coil · AndroidX Media3 · WorkManager · Koin · `jump3r` (LGPL v2.1+ LAME MP3 encoder)

---

## Key Features
- **Original Liquid-Glass Branding:** Adaptive icon, vector assets, and Android 13+ monochrome themed icon featuring a futuristic **V + downward download arrow** emblem.
- **8 Selectable Live Themes:** Midnight Purple, Ocean Blue, Neon Pink, Emerald Green, Sunset Orange, Aurora Gradient, AMOLED Black, and Pure Light — plus System/Dark/Light mode, floating background bubbles, frosted glass toggles, animation intensity, reduced-motion mode, and dynamic haptics.
- **Animated Splash Sequence:** Floating gradient bubbles smoothly converge into the VYLO logo with a subtle glass reflection sweep.
- **Android Share Sheet & Deep Links:** Share links directly from browsers or supported apps into VYLO; clipboard is read **strictly** after user tap.
- **Smart Download Manager:** Real HTTPS downloads using OkHttp with HTTP `Range` pause/resume, ETag validation, live speed/ETA, configurable concurrency (1–5), Wi-Fi-only gating, low-storage protection, duplicate detection, filename sanitization, Android notifications, and interrupted-download recovery persisted in Room.
- **Media Library & Built-in Player:** Categorized gallery (`All Media`, `Videos`, `Music`, `Images`, `Covers`, `Thumbnails`) stored via Android **MediaStore / Scoped Storage** under `Download/VYLO/{Videos,Music,Images}` with search, sorting, multi-select, rename, delete confirmation, share, details, and **Media3 ExoPlayer** video & audio playback.
- **Creator Toolkit:**
  - **Video to MP3 Converter** (real pure-Java LAME MP3 encoder via `de.sciss:jump3r` at 128/192/256/320 kbps)
  - **Video to M4A Converter** (lossless AAC track remux or `MediaCodec` AAC-LC encode)
  - **Local Video Frame Extractor** (`MediaMetadataRetriever` PNG capture)
  - **Media Information Viewer** (resolution, duration, bitrate, tracks, rotation, file size)
  - **Unicode Hashtag Extractor** (Latin, Arabic/Urdu, Hindi, CJK, Cyrillic, emojis — tap individual or copy all)
  - **Caption Copier**, **Thumbnail Saver**, **IG Cover Saver**, **YouTube Description Copier**
- **Actual Seal Engine (`youtubedl-android` + FFmpeg `0.18.1`):** Embedded native ARM64 `yt-dlp` + `FFmpeg` engine with real format/resolution detection, video+audio merging, automatic MP3/M4A/AAC conversion, progress/ETA reporting, process cancellation, and upstream `updateYoutubeDL()` maintenance.
- **Lightweight FastAPI Backend (Render Free Plan):** Ready-to-deploy [`backend/`](backend/README.md) with [`render.yaml`](render.yaml), YouTube Data API v3 metadata (via secure env vars), SSRF-protected direct media probing, and automatic health/provider availability diagnostics.
- **Optional GitHub Releases Updater:** Strict semantic version verification pointing to `steven6565/vylo`.

---

## Policy Compliance & External Credentials
VYLO never accesses private accounts, bypasses authentication/DRM, or relies on unreliable third-party scraper sites:
- **Direct Authorized HTTPS Media:** Works out of the box with zero API keys (MP4, WebM, MOV, MP3, M4A, AAC, WAV, FLAC, JPG, PNG, WebP).
- **YouTube:** Uses official YouTube oEmbed metadata & real probed thumbnails (`maxresdefault`, `sddefault`, `hqdefault`, `mqdefault`, `default`) with zero API key. Optional **YouTube Data API v3 Key** (Settings → API & Update Configuration) unlocks full descriptions, durations, and tags. Direct stream downloads are only enabled if you configure your own **authorized HTTPS backend endpoint**.
- **Instagram:** Normalizes Reel/Post/TV/Story permalinks. Optional **Meta oEmbed Access Token** or **authorized backend endpoint** enables fetching permitted metadata/covers.

See [`docs/API_CONFIGURATION.md`](docs/API_CONFIGURATION.md) for setup details.

---

## Project Structure
```
vylo/
├── core/                         # Pure Kotlin module: models, URL parser, text tools, semver
├── app/                          # Android Compose application
│   └── src/main/java/com/vylo/downloader/
│       ├── converter/            # Real M4A/AAC/MP3 converter & frame extractor
│       ├── data/                 # Room DB, DAOs, DataStore PreferencesManager
│       ├── di/                   # Koin dependency injection module
│       ├── download/             # Smart DownloadEngine, WorkManager, notifications
│       ├── parser/               # LinkAnalyzer coordinator
│       ├── player/               # Media3 ExoPlayer controller
│       ├── provider/
│       │   ├── authorized/       # Direct HTTPS probe & optional authorized backend client
│       │   ├── instagram/        # Instagram Meta oEmbed provider
│       │   └── youtube/          # YouTube oEmbed & Data API v3 metadata provider
│       ├── storage/              # MediaStore / Scoped Storage manager
│       ├── theme/                # 8-palette dynamic Compose theme manager
│       ├── ui/                   # Splash, Home, Downloads, Library, Tools, Settings, Sheet
│       └── update/               # GitHub Releases UpdateManager
├── assets/logo/                  # Original PNG logo assets
├── docs/                         # Setup, API config, build guide, privacy policy, tests
└── output/VYLO-v1.0.0.apk        # Built & verified installable APK
```

---

## Documentation
- **Engine Architecture & Licenses:** [docs/ENGINE_ARCHITECTURE.md](docs/ENGINE_ARCHITECTURE.md)
- [Setup Instructions](docs/SETUP.md)
- [API Configuration Guide](docs/API_CONFIGURATION.md)
- [Build Instructions](docs/BUILD_INSTRUCTIONS.md)
- [Privacy Policy](docs/PRIVACY_POLICY.md)
- [Test Results](docs/TEST_RESULTS.md)
- [Changelog](CHANGELOG.md)
