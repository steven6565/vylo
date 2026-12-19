# VYLO Native Media Engine v1.3.0 — Architecture & Open-Source Evaluation

## Reference Repositories Evaluated

| Project | License | Architecture | APK / Runtime Impact | Decision for VYLO v1.3.0 |
| :--- | :--- | :--- | :--- | :--- |
| **[JunkFood02/Seal](https://github.com/JunkFood02/Seal)** | GPL-3.0 (branding prohibited for forks) | Kotlin/Compose MAD architecture, download queue, format picker, progress/ETA, FFmpeg post-processing | Primary UX/architecture reference | **Architecture reference only** — queue state machine, auto post-processing, and independent engine version manager patterns adapted in original VYLO code. Zero Seal code or branding copied. |
| **[TeamNewPipe/NewPipe](https://github.com/TeamNewPipe/NewPipe)** / `NewPipeExtractor` | GPL-3.0 | Pure Java/Kotlin HTML/JSON front-end scraper (`OkHttp` + `Jsoup`) | Low APK size, high breakage risk, copyleft GPL-3.0 | **Not integrated** — scrapes YouTube front-end without official API authorization. |
| **[yt-dlp/yt-dlp](https://github.com/yt-dlp/yt-dlp)** | Unlicense | Python CLI extractor | Requires embedded Python runtime on Android | **Not integrated** — primarily circumvents platform streaming protections; policy-restricted. |
| **[yausername/youtubedl-android](https://github.com/yausername/youtubedl-android)** | GPL-3.0 | Bundles Python + `yt-dlp` + optional `ffmpeg` native binaries | +60–100 MB per ABI APK bloat; GPL-3.0 copyleft | **Not integrated** — heavy native bloat & unauthorized stream extraction. |
| **[imputnet/cobalt](https://github.com/imputnet/cobalt)** | AGPL-3.0 (API) | Node.js server-side resolver API + Svelte frontend | Requires persistent server hosting; AGPL network copyleft | **Not integrated** — avoids cloud dependency & AGPL server obligations. |
| **`com.arthenica:ffmpeg-kit`** | LGPL/GPL | Prebuilt Android FFmpeg AAR | **404 / Retired** on Maven Central (archived early 2025) | **Replaced** with maintained Google **Media3 Transformer 1.4.0** + native Android `MediaExtractor`/`MediaMuxer`/`MediaCodec` + pure-Java **`jump3r`**. |

## Integrated Native ARM64 Stack in VYLO v1.3.0
1. **`NativeMediaEngine`** (`engine/NativeMediaEngine.kt`):
   - Real hardware/OS codec enumeration (`MediaCodecList`), ABI detection (`arm64-v8a`), and track inspection (`MediaExtractor` + `MediaMetadataRetriever`).
   - Native video + audio muxing (`mergeVideoAndAudio`) via `MediaExtractor` + `MediaMuxer` with proper `SAMPLE_FLAG_*` → `BUFFER_FLAG_*` mapping, cancellation, and progress reporting.
2. **Automatic Source-to-Audio Pipeline** (`download/DownloadEngine.kt`):
   - On the `AUDIO` tab of `MediaPreviewSheet`, authorized downloadable video sources trigger **download → integrity verify → auto-convert to MP3/M4A/AAC → save to `Download/VYLO/Music`** with zero manual file-selection steps.
3. **AndroidX Media3 `1.4.0` (incl. `media3-transformer:1.4.0`)** — Apache 2.0, ARM64-native hardware-accelerated media processing & ExoPlayer playback.
4. **`de.sciss:jump3r:1.0.5`** — LGPL v2.1+ pure-Java LAME MP3 encoder (353 KB, zero native NDK bloat, produces genuine CBR MP3 files at `128 / 192 / 256 / 320 kbps`).
5. **`MediaIntegrity`** (`core/.../MediaIntegrity.kt`):
   - Real container header detection (`ftyp` MP4/M4A/MOV, `EBML` WebM/MKV, `ID3`/MPEG Layer III MP3, ADTS AAC, WAV, FLAC, OGG, PNG, JPEG, WebP, GIF) + streaming SHA-256 verification.
6. **`EngineVersionManager`** (`engine/EngineVersionManager.kt`):
   - Independent engine version & maintenance check with ARM64 ABI reporting, transient retry, and active-download lock protection.

## Dependency Licenses Summary
- Jetpack Compose, Material 3, Room, DataStore, WorkManager, AndroidX Media3 (`exoplayer`, `ui`, `session`, `transformer`) — **Apache 2.0**
- Kotlin Coroutines, Koin, OkHttp, Retrofit, Gson, Coil — **Apache 2.0**
- `de.sciss:jump3r:1.0.5` — **LGPL v2.1+**
