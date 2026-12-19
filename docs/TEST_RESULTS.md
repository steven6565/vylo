# Test & Verification Results — VYLO v1.3.0

**Date:** 2026-12-19  
**Artifact:** `output/VYLO-v1.3.0.apk` (`24,473,713 bytes`, debug-signed with APK Signature Scheme v2)  
**SHA-256:** `20ecbf6af1f3746cc221af0f9ce88172cfd64532db78f10c848593ff8de5db5e`  
**Package:** `com.vylo.downloader` · `versionName=1.3.0` · `versionCode=4`  
**Signing Cert SHA-256 (matches v1.0.0–v1.2.0):** `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30`

## Automated Tests (27/27 Passed)
- `:core:test` (`CoreLogicTest`): **9/9 passed**
- `:core:test` (`MediaIntegrityTest`): **3/3 passed** (MP4 `ftyp`, WebM `EBML`, PNG, JPEG, MP3 sync, mismatch/empty rejection, SHA-256)
- `:app:testDebugUnitTest` (`LinkAnalyzerTest`): **6/6 passed**
- `:app:testDebugUnitTest` (`NativeMp3EncoderTest`): **1/1 passed** — **Real media output produced:** `25,077 bytes`, 1s 440Hz stereo @192kbps, verified `mp3` header, SHA-256 `ba1181b4ad7929bc27c6952b3174cc43bce6399cbe05c302a615400355bc0731`
- `backend/test_backend.py`: **8/8 passed** (TTL cache, sliding rate limiter, format validation, SSRF guard, parsers, Unicode hashtags)

## Live Media Checks
- Live YouTube official thumbnail download (`hqdefault.jpg`): `16 KB`, JPEG magic `FF D8 FF` verified.
- Meta Graph `v25.0` tokenless `instagram_oembed`: Confirmed active endpoint.
- Gradle build (`assembleDebug :core:test :app:testDebugUnitTest` with native Termux `aapt2`): **BUILD SUCCESSFUL** (0 errors, 0 Kotlin warnings).

## Honest Limitations & External Notes
- No ADB/emulator is attached inside this Termux container, so interactive on-device UI gestures (in-place upgrade install, Media3 ExoPlayer playback screen, Share Sheet, notifications) should be smoke-tested after tapping `/sdcard/Download/VYLO-v1.3.0.apk`.
- `com.arthenica:ffmpeg-kit` is retired (`404` on Maven Central); VYLO uses maintained Google **Media3 Transformer 1.4.0** + native Android `MediaExtractor`/`MediaMuxer`/`MediaCodec` + pure-Java LGPL **`de.sciss:jump3r:1.0.5`**.
- `yt-dlp`, `youtubedl-android`, and `NewPipeExtractor` are intentionally excluded to respect platform access protections and avoid +60–100 MB APK bloat.
