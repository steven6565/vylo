# Test & Verification Results — VYLO v1.4.0 (Seal Engine Integration)

**Date:** 2026-12-19  
**Artifact:** `output/VYLO-v1.4.0.apk` (`78,880,603 bytes`, ARM64-v8a debug-signed APK, V2 scheme)  
**SHA-256:** `34d607b668619f763dbcb66b7421ce4a5e62ba2605a4525430f40974e289ef9d`  
**Package:** `com.vylo.downloader` · `versionName=1.4.0` · `versionCode=5`  
**Signing Cert SHA-256 (matches v1.0.0–v1.3.0):** `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30`

## Embedded Native Engine Verification (inside APK)
- `res/raw/ytdlp` (`3,170,726 bytes`) — verified present
- `lib/arm64-v8a/libpython.so` + `libpython.zip.so` (`14,305,904 bytes`) — verified present
- `lib/arm64-v8a/libffmpeg.so` + `libffmpeg.zip.so` (`35,624,931 bytes`) — verified present
- `lib/arm64-v8a/libffprobe.so` (`233,664 bytes`) — verified present
- `lib/arm64-v8a/libqjs.so` (`916,104 bytes`) — verified present
- Binary `AndroidManifest.xml`: `android:extractNativeLibs=true`, `android:usesCleartextTraffic=false`

## Automated Tests (22/22 Android + Core + 8/8 Backend = 30/30 Passed)
- `:core:test` (`CoreLogicTest`): **9/9 passed**
- `:core:test` (`MediaIntegrityTest`): **3/3 passed**
- `:app:testDebugUnitTest` (`LinkAnalyzerTest`): **6/6 passed**
- `:app:testDebugUnitTest` (`SealEngineParserTest`): **3/3 passed**
- `:app:testDebugUnitTest` (`NativeMp3EncoderTest`): **1/1 passed** — **Real MP3 output:** `25,077 bytes`, 1s 440Hz stereo @192kbps, SHA-256 `ba1181b4ad7929bc27c6952b3174cc43bce6399cbe05c302a615400355bc0731`
- `backend/test_backend.py`: **8/8 passed**

## Honest On-Device Runtime Testing Note
- No ADB or Android emulator session is attached inside this Termux container, so interactive runtime extraction of `YoutubeDL.init()`/`FFmpeg.init()` logcat lines and live in-app MP4/MP3 download+playback must be executed directly on your Android phone after installing `/sdcard/Download/VYLO-v1.4.0.apk`.
- Check live engine init status anytime under **Settings → About VYLO** (`Engine: VYLO Seal Engine`).
