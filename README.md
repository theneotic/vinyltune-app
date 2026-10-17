# Vinyltune — High-Fidelity Turntable Music Player for Android

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](https://github.com/theneotic/vinylogue-app)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin_2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/UI-Jetpack_Compose_Material_3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v11.6.0-orange)](https://github.com/theneotic/vinylogue-app/releases/latest)

> **Artisanal Turntable Physics · Millisecond-Synced Lyrics · Bit-Perfect DAC Decoding · Material 3 Expressive Dynamic Theming**

**Vinyltune** is a modern, high-fidelity Android music streaming application combining authentic vinyl record aesthetics with cutting-edge audio processing engines.

---

### 🏷 Topics & Tags
`android-app` · `music-player` · `jetpack-compose` · `kotlin` · `material3` · `turntable` · `vinyl` · `youtube-music` · `music-streaming` · `synchronized-lyrics` · `audio-player` · `sponsorblock` · `dynamic-theming` · `audiophile` · `foss` · `clean-architecture` · `offline-playback`

---

## ✨ Key Features

- **Authentic Turntable Visualizer**: Square album jacket sleeve in front with real-depth inner pocket and realistic grooved vinyl record spinning continuously at 33⅓ or 45 RPM.
- **Resilient Audio Extraction**: Multi-strategy streaming engine with dynamic `visitorData` resolution, `ANDROID_VR` client fallback, and `MWEB` signature deobfuscation.
- **High-Hit-Rate Synced Lyrics**: Intelligent LRCLIB query cleaning with millisecond timestamp synchronization and Romanization for Japanese and Korean.
- **Audiophile DSP & Playback Engine**: EBU R128 ReplayGain normalization, Dual-Sink Bezier crossfade, and bit-perfect DAC offload.
- **Artisan Icon Pack Studio**: 8 handcrafted launcher icons (Silk Ribbon, Obsidian Noir, Celestial Gold, Sakura Blossom, Oceanic Azure, Astral Violet, Sunset Planet, Royal Lavender) with dynamic activity-alias switching.
- **5-Group Categorical Settings Architecture**: Meticulously grouped segmented card layout for Account, Player, Integrations, Storage, and System diagnostics.
- **SponsorBlock Integration**: Auto-skip intros, music video sketches, and non-music segments.

---

## 📥 Download Pre-built APK

Get the latest production-ready APK directly from the releases page:

👉 **[Download Latest APK (v11.6.0)](https://github.com/theneotic/vinylogue-app/releases/latest)**

* Output artifact: `app-debug.apk` (29.4 MB)
* Minimum Android version: Android 8.0 (API 26+)
* Target Android version: Android 15 (API 35/36)

---

## 🛠 Local Development & Building

### Prerequisites
- JDK 17
- Android SDK (Build Tools 35.0.0+, Compile SDK 35/36)
- Node.js 18+

### Build APK locally with Gradle
```bash
cd android
./gradlew assembleDebug
```
The output APK will be generated at:
`android/app/build/outputs/apk/debug/app-debug.apk`

---

## 🌐 Companion Web Platform

Visit the companion web analytics and taste explorer:
👉 **[Vinyltune Web Platform](https://github.com/theneotic/vinylogue)**

---

## 📜 License

MIT © [theneotic](https://github.com/theneotic)
