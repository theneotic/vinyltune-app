# Vinyltune — High-Fidelity Turntable Music Player for Android

[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B_(arm64--v8a)-3DDC84?logo=android&logoColor=white)](https://github.com/theneotic/vinyltune-app)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin_2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/UI-Jetpack_Compose_Material_3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Release](https://img.shields.io/badge/Release-v5.3.0-orange)](https://github.com/theneotic/vinyltune-app/releases/tag/v5.3.0)
[![APK Size](https://img.shields.io/badge/APK_Size-20.64_MB-brightgreen)](https://github.com/theneotic/vinyltune-app/releases/tag/v5.3.0)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> **Pure-Native Kotlin/Compose · 94/94 Live UI Customization Fields · Media3 Float DSP & USB DAC · Multi-Provider MLX/TTML Lyrics · Self-Hostable Rust Listen Together**

**Vinyltune** is a pure-native, slim (`arm64-v8a`, **20.64 MB** R8-minified) Android music player combining authentic turntable aesthetics with an audiophile audio pipeline and deep live UI customization.

---

## Download Latest Release

**[Download Vinyltune v5.3.0 (Signed Release APK — 20.64 MB)](https://github.com/theneotic/vinyltune-app/releases/download/v5.3.0/Vinyltune-v5.3.0-release.apk)** · [Release Notes](https://github.com/theneotic/vinyltune-app/releases/tag/v5.3.0)

| Property | Value |
| :--- | :--- |
| **Latest Version** | `v5.3.0` (`versionCode 5300`) |
| **File Size** | `21,644,236` bytes (**`20.64 MB`** — down 82% from `114.02 MB` in `v5.1.1`) |
| **SHA-256** | `42feae5f00a80912fc8622f4a4d1d68ad5d6135dbddec8270cf9b4a95d292cde` |
| **ABI** | `arm64-v8a` (phone-only slim build with R8 `minifyEnabled` + `shrinkResources`) |
| **Android Support** | Android 8.0 (API 26+) · Tested through Android 16 (API 36) |

---

## Highlights & Features

### Live Appearance Studio (`94 / 94` Fields Wired)
- **Base Design Languages**: Material 3 Expressive, Frosted Glass (Kyant0 `backdrop/` AGSL shaders with API < 33 fallback), and Flat / Minimal.
- **Themes & Typography**: OLED Pure Black, Studio Dark, Daylight Paper, System / Monet Dynamic, **Scheduled Day/Night** (with matching status-bar icon polarity), custom Hex/HSL accent, custom `.ttf`/`.otf` font loading, UI scale, corner radius, and `ContinuousCornerShape`.
- **15 Player Layouts**: Vinyl Turntable (4 disc finishes, tonearm toggle, RPM pill), Classic Cover, Full-Bleed Sleeve, Motion Canvas, Compact Mini-Card, Lyrics Split Stage, Queue First, Audiophile Signal Chain, Minimalist Text, Waveform Stage, Landscape Split, ArchiveTune V11 Editorial, ArchiveTune V9 Morph, BitChord Glass Deck, and Metrolist Expressive.
- **10 Backdrop Styles**: Orbiting 4-Node Mesh (auto-freeze + saturation boost), Bottom-15% Wash Blend, Frosted Cover Blur, Pure Black OLED, Solid Dynamic, Animated Album Canvas, Custom Static Image, Ambient Particle Glow, Dual-Stop Atmospheric Gradient, and 6-Node Slow Glow Orbit.
- **6 Scrubber Styles**: Hairline Spring Capsule (`ThinSlider`), Expressive Wavy Bar, **Squiggly Wave**, **Metro Train Rail**, Minimal Precision Line, and Glowing Waveform Bar.
- **9 MiniPlayer Styles & 5 Navigation Modes**: Floating Turntable, Compact Bar, Minimal Chrome, Expandable Drawer, Edge-Peek, Full-Width Waveform, BitChord Frosted Pill, ArchiveTune Circular Ring, Metrolist Expressive Pill; Liquid Glass Pill, Floating Pill Dock, **Apple Music Split (+ detached Search)**, Connected Dock Morph, and Compact Docked Bar.
- **Feature Toggles & Moderation**: Every major subsystem has a live toggle; `ContentModerationStore` provides cycle-safe artist aliases, artist blocking, and AI-slop filtering. `LocalAppearance` is wired across Home, Explore, Library (Grid/List/Compact + pinch-to-zoom), Queue, DSP Rack, Stats/Replay, Downloads, Music Recognition, Player, and Lyrics.

### Audio Engine, InnerTubeX & Performance
- **Pure-Native Media3 Playback**: `OkHttpDataSource` backed by a shared HTTP/2 connection pool (`Http.client`, `ConnectionPool(20, 5m)`), custom `DefaultRenderersFactory.buildAudioSink` DSP chain (`SpatialAudioProcessor → EqualizerProcessor → TransitionFilterProcessor → EBU R128 Loudness`), `BluetoothAudioTracker`, `BluetoothA2dpMonitor`, `PauseOnMuteController`, and `DirectAudioProbe`.
- **Native C++/JNI Targets**: Built with 16KB page-size alignment (`-Wl,-z,max-page-size=16384`) for Android 15/16 (`bitchord_analysis`, `bitchord_loopmix`, `bitchord_dsd`, `bitchord_dst`, `bitchord_exclusive`, `bitchord_usb` + static `libusb`).
- **InnerTubeX (`core-main`)**: Multi-client resolution (`WEB_REMIX → IOS → TVHTML5_SIMPLY_EMBEDDED_PLAYER`) alongside NewPipeExtractor fallback, with `NetworkGatekeeper` unblocked by default.
- **4-Way Parallel Downloads**: HTTP Range parallel downloads (`>= 1 MiB`) with `64 KiB` buffered I/O and throttled SQLite updates.
- **Safe ONNX Guard**: Unused bundled `.onnx` models and `libonnxruntime*.so` are stripped from the slim APK; `VocalTracker` guards against `UnsatisfiedLinkError` and falls back to native autocorrelation DSP.

### Synchronized Lyrics & Editor
- **Multi-Provider Cascade**: BetterLyrics, Binimum, Unison, LRCLIB, lrc.red, YouLyPlus, SimpMusic, KuGou (**HTTPS**), Genius, Megalobiz, Limusic, YouTube, Embedded tags, and installed `.vinyl`/`.arch` module lyrics providers (`ModuleLyricsProvider`).
- **Formats & Built-In Editor**: Supports LRC, Enhanced LRC, TTML, QRC, and **MLX** (`MlxFormat`), plus an in-sheet **Lyrics Editor** (`LyricsEditorDialog`: 50-step undo/redo, live tap-to-timestamp, `±0.5s` global shift, add/edit/delete lines) and `LyricsShareCard` (configurable logo).
- **Provider Gating**: `SyncedLyricsManager` respects `enabled_lyrics_providers` toggles from Appearance Studio.

### Modules, Casting, Party Mode, Recognition, Widgets & Backups
- **`.vinyl` / `.arch` QuickJS Modules**: `ModuleMediaResolver` & `ModuleLyricsProvider` wire installed modules into `OnlineMusicRepository` and `SyncedLyricsManager`. *(Known caveat in `v5.3.0`: `ModulesManagerScreen.installBytes()` currently passes JS source to `JSONObject(...)` instead of inspecting the manifest — scheduled for `v5.3.1`.)*
- **Multi-Protocol LAN Cast Discovery**: `MdnsCastDiscovery` (`NsdManager` for Google Cast, FCast, and DLNA/Sonos) paired with `CastDialog` from the Player's Cast pill.
- **Listen Together**: `PartyRuntimeBridge` wires `ListenTogetherServerConfig` (self-hostable Rust server URL & protocol mode), `MetroListenTogetherCompat` (gzip protobuf), and `ListenTogether.state` into `VinyltunePlayerHost.party`.
- **Ambient, Recognition & Widgets**: `AodDreamService` + `AodModeTileService`, `FloatingMusicRecognitionService` draggable overlay bubble (with `SYSTEM_ALERT_WINDOW` guard), and upgraded `TurntableGlanceWidget` & `CapsuleGlanceWidget` with live metadata, theme sync, and `ActionCallback` controls.
- **Backups, Search & Diagnostics**: Room `exportSchema = true` with safe `v2+` migration policy (baseline `2.json`), `ScheduledBackupWorker` (daily/weekly/monthly rotating ZIP backups), instant **Settings Search Bar** indexing all 17 subpages, and `formatFullStackTrace()` printing complete untruncated exception chains (`16,000`-char logcat tail).

---

## Ecosystem Repositories

| Repository | Description | CI Status |
| :--- | :--- | :--- |
| **[vinyltune-app](https://github.com/theneotic/vinyltune-app)** | Pure-native Android phone client (`v5.3.0`, `20.64 MB`) | Green |
| **[vinyltune-server](https://github.com/theneotic/vinyltune-server)** | Standalone Rust 2024 WebSocket Listen Together server (`metroproto`, `redb`, gzip protobuf) | Green |
| **[vinyltune-lyrics](https://github.com/theneotic/vinyltune-lyrics)** | Standalone 9-module pure-JVM lyrics library (Kotlin `2.0.21`, Ktor `3.0.3`) | Green |

---

## Recent Releases

- **`v5.3.0`** — `ModuleMediaResolver` / `ModuleLyricsProvider`, `CastDialog` (`MdnsCastDiscovery`), live Glance widgets (`ActionCallback` + theme sync), `FloatingMusicRecognitionService`, `PartyRuntimeBridge`, plus all `v5.2.1` fixes (`20.64 MB`).
- **`v5.2.1`** — Fixed `Theme.AppCompat` startup crash (`postSplashScreenTheme` + `installSplashScreen()` + `setTheme`) and added full untruncated crash stack traces (`20.58 MB`).
- **`v5.2.0`** — Pure-native `arm64-v8a` slim migration (`114.02 MB → 20.58 MB`), R8 full mode, `94 / 94` appearance fields, 15 Player / 10 Backdrop / 6 Scrubber / 9 MiniPlayer / 5 Nav styles, HTTP/2 pool, 4-way parallel downloads, DSP chain, `core-main`, MLX + Limusic + LyricsEditor, `AodDreamService`, `ScheduledBackupWorker`, Room `2.json`, and Android 16 fixes.

---

## Local Development

### Prerequisites
- JDK 17
- Android SDK (Build Tools 35.0.0+, Compile SDK 35/36)
- Android NDK + CMake 3.22.1 (for native `arm64-v8a` audio libraries)

### Verify Compilation (No APK)
```bash
cd android
./gradlew :app:compileDebugKotlin
```

### Build Release APK
```bash
cd android
./gradlew assembleRelease
```

---

## License

MIT © [theneotic](https://github.com/theneotic)
