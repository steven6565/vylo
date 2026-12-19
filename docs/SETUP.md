# Setup Instructions

## Prerequisites
- Android Studio Jellyfish / Koala or newer (or JDK 17 + Android SDK 34)
- Android SDK Platform 34 (`platforms;android-34`)
- Build Tools 34.0.0 (`build-tools;34.0.0`)
- Minimum target device: Android 8.0 (API 26)

## Opening in Android Studio
1. Open the `vylo/` directory in Android Studio.
2. Update `local.properties` so `sdk.dir` points to your local Android SDK installation.
3. Let Gradle sync (Gradle 8.9, AGP 8.5.2, Kotlin 1.9.24).
4. Run the `app` configuration on an emulator or physical Android device.

## Permissions Requested
VYLO requests only essential runtime permissions:
- `INTERNET` / `ACCESS_NETWORK_STATE` — authorized HTTPS downloads & metadata probes
- `POST_NOTIFICATIONS` (Android 13+) — live download progress & completion alerts
- `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` / `READ_MEDIA_IMAGES` (Android 13+) — local library/converter access
- `WRITE_EXTERNAL_STORAGE` (Android 8–9 only) — legacy download folder saving; Android 10+ uses Scoped Storage / MediaStore with zero broad storage permission
- `FOREGROUND_SERVICE_DATA_SYNC` — WorkManager background transfer reliability
- `REQUEST_INSTALL_PACKAGES` — optional user-confirmed APK update flow
