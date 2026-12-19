# Test & Verification Results — VYLO v1.2.0

**Date:** 2026-12-19  
**Artifact:** `output/VYLO-v1.2.0.apk` (`24,145,808 bytes`, debug-signed with APK Signature Scheme v2)  
**SHA-256:** `bcdc70838f3028b0405847aee755258f910d72acec71b6dd2b47ef49698e1b70`  
**Package:** `com.vylo.downloader` · `versionName=1.2.0` · `versionCode=3`  
**Signing Cert SHA-256 (matches v1.0.0 & v1.1.0):** `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30`

## Automated Tests (23/23 Passed)
- `:core:test` (`CoreLogicTest`): **9/9 passed**
- `:app:testDebugUnitTest` (`LinkAnalyzerTest`): **6/6 passed**
- `backend/test_backend.py` (with stubbed ASGI/HTTP modules in Termux Python 3.14): **8/8 passed** (including TTL cache eviction/expiry, sliding-window rate limiter, format validation, SSRF protection, YouTube/Instagram URL parsing, Unicode hashtags/mentions, ISO durations)

## Gradle Build
- `clean assembleDebug :core:test :app:testDebugUnitTest` with native Termux `aapt2`: **BUILD SUCCESSFUL** (0 errors, 0 Kotlin warnings)

## Live Checks & Blockers
- Meta Graph `v25.0` tokenless `instagram_oembed`: Confirmed live endpoint (no access token required).
- YouTube official oEmbed: Confirmed live (`200 OK`).
- YouTube Data API v3 key check: Returned `"Permission denied on the service."` — YouTube Data API v3 must be enabled on the Google Cloud project before placing the key into Render's `YOUTUBE_API_KEY` environment variable (never embedded in the APK/repo).
- Render deployment blocker: No Render CLI/account session is present in this Termux environment, so no fake backend URL was invented. Deploy directly via `render.yaml` on Render's free tier and pass `-PvyloBackendUrl=https://<service>.onrender.com` if baking in a default URL.
