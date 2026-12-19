# Build Instructions

## Standard Build (macOS / Linux / Windows / Android Studio)
```bash
./gradlew clean assembleDebug
```
The compiled debug APK is written to:
`app/build/outputs/apk/debug/app-debug.apk`

## Run Unit Tests
```bash
./gradlew :core:test :app:testDebugUnitTest
```

## Run Android Lint
```bash
./gradlew :app:lintDebug
```

## Building Natively on Termux (aarch64 Android)
Because Google's packaged `aapt2` binary is x86_64 Linux, override it with Termux's native aarch64 `aapt2`:
```bash
gradle clean assembleDebug -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
```

## Signed Release Build
Provide signing credentials via `keystore.properties` or environment variables (never commit keystores or passwords) and run:
```bash
./gradlew clean assembleRelease
```
