# Vinylogue Android App

Vinylogue is an interactive music discovery and vinyl playback experience, wrapped as a native Android application using Capacitor.

## Features
- **Native Android APK Container**: Powered by Capacitor 8 with full hardware acceleration and media session support.
- **Embedded Web Assets**: Pre-packaged in `www/` with full offline capability and local asset resolution.
- **Automated CI/CD**: Automated GitHub Actions workflow builds a signed debug APK on every commit to `main`.

## Download Pre-built APK
1. Go to the **Actions** tab on GitHub: [Actions](https://github.com/theneotic/vinylogue-app/actions).
2. Click on the latest workflow run for **Build Android APK**.
3. Under **Artifacts**, download `vinylogue-debug-apk`.
4. Install `vinylogue-debug.apk` directly on any Android device (enable "Install unknown apps" if prompted).

## Local Development & Building

### Prerequisites
- Node.js 18+ & npm
- JDK 17 or 21
- Android Studio or Android SDK (Build Tools 36.0.0, Platform SDK 36)

### Install Dependencies
```bash
npm install
```

### Sync Web Assets with Android Platform
```bash
npx cap sync android
```

### Build APK locally with Gradle
```bash
cd android
./gradlew assembleDebug
```
The output APK will be generated at:
`android/app/build/outputs/apk/debug/app-debug.apk`

### Open in Android Studio
```bash
npx cap open android
```
