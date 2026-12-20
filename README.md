<div align="center">

<br/>

<img src="android/app/src/main/res/drawable/app_logo.png" width="150" height="150" alt="Vinyltune Logo" style="border-radius: 26%" />

<h1>Vinyltune</h1>

<p>
  <strong>Artisanal Turntable Aesthetics · Pure-Native Audiophile Engine · 100% Customizable UI</strong>
  <br />
  <em>A slim, pure-native Kotlin &amp; Jetpack Compose music player packed with audiophile DSP, rich synced lyrics, and live UI customization in a fast <strong>20.6 MB</strong> Android app.</em>
</p>

<br/>

<p>
  <a href="https://github.com/theneotic/vinyltune-app/releases/tag/v5.4.3"><img src="https://img.shields.io/badge/Release-v5.4.3-D4AF37?style=for-the-badge&logo=github&logoColor=white&labelColor=0d1117" alt="Latest release" /></a>
  <a href="https://github.com/theneotic/vinyltune-app/releases/tag/v5.4.3"><img src="https://img.shields.io/badge/APK_Size-~20.7_MB-2ea043?style=for-the-badge&logo=android&logoColor=white&labelColor=0d1117" alt="APK size" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=0d1117" alt="Kotlin 2.0" /></a>
  <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white&labelColor=0d1117" alt="Jetpack Compose" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-58a6ff?style=for-the-badge&labelColor=0d1117" alt="License" /></a>
</p>

<p>
  <a href="#-download"><b>Download</b></a> ·
  <a href="#-features"><b>Features</b></a> ·
  <a href="#-appearance-studio"><b>Appearance Studio</b></a> ·
  <a href="#-icon-pack-showcase"><b>Icons</b></a> ·
  <a href="#-ecosystem"><b>Ecosystem</b></a> ·
  <a href="#-local-development"><b>Build</b></a>
</p>

</div>

---

> [!IMPORTANT]
> **Vinyltune** is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, Tidal, or Apple in any way. It is distributed exclusively through **GitHub Releases** — use it at your own discretion.

> [!NOTE]
> Starting with **`v5.2.0`**, Vinyltune dropped the Capacitor/WebView wrapper, duplicate Coil 2, extra ABIs, unused bundled `.onnx` models, and unused `libffmpegJNI.so` binaries — shrinking the signed `arm64-v8a` release APK from **`114.02 MB` down to `~20.6 MB` (-82%)**.

---

<div align="center">
  <h2><a id="-download"></a>Download</h2>
</div>

| Release | Link | Size | ABI | Android |
| :--- | :--- | :---: | :---: | :---: |
| **`v5.4.3` (Latest)** | [Vinyltune-v5.4.3-release.apk](https://github.com/theneotic/vinyltune-app/releases/download/v5.4.3/Vinyltune-v5.4.3-release.apk) | `~20.7 MB` | `arm64-v8a` | Android 8.0+ (API 26–36) |
| **`v5.4.2`** | [Vinyltune-v5.4.2-release.apk](https://github.com/theneotic/vinyltune-app/releases/download/v5.4.2/Vinyltune-v5.4.2-release.apk) | `~20.7 MB` | `arm64-v8a` | Android 8.0+ (API 26–36) |
| **`v5.4.1`** | [Vinyltune-v5.4.1-release.apk](https://github.com/theneotic/vinyltune-app/releases/download/v5.4.1/Vinyltune-v5.4.1-release.apk) | `20.69 MB` | `arm64-v8a` | Android 8.0+ (API 26–36) |

<div align="center">
  <a href="https://github.com/theneotic/vinyltune-app/releases/latest">
    <img src="https://img.shields.io/badge/Download_Latest_APK-GitHub_Releases-2ea043?style=for-the-badge&logo=android&logoColor=white" alt="Download Latest APK" />
  </a>
</div>

---

<div align="center">
  <h1><a id="-features"></a>Features</h1>
</div>

<table>
  <tr>
    <td width="50%" valign="top">

### Playback & Audiophile Audio
- **Authentic Turntable Engine** — Spinning grooved vinyl platter (33⅓ / 45 RPM), tonearm toggle, RPM pill, and 4 disc finishes (*Wax, Amber Gold, Frosted Acrylic, Picture Disc*).
- **Pure-Native Media3 Pipeline** — `OkHttpDataSource` backed by a shared HTTP/2 connection pool (`ConnectionPool(20, 5m)`), gapless playback, and custom `AudioProcessor` DSP chain (`Spatial → Equalizer → TransitionFilter → EBU R128 Loudness`).
- **Live AutoEQ Headphones** — Searchable `AutoEqCatalog` directly inside `DspRackDialog`, applying measured headphone curves via `ParametricEqualizer` to Hardware 5-band or Float32 7-band DSP without double-EQ.
- **Bit-Perfect USB DAC & Native C++/JNI** — Android 15/16 **16 KB page-size aligned** native audio engines (analysis, loopmix, DSD, DST, exclusive output, USB UAC1/2 + static `libusb`), `BluetoothAudioTracker`, `BluetoothA2dpMonitor`, `PauseOnMuteController`, and `DirectAudioProbe`.
- **InnerTubeX (`core-main`) + NewPipe Fallback** — Multi-client resolution (`WEB_REMIX → IOS → TVHTML5_SIMPLY_EMBEDDED_PLAYER`) with `NetworkGatekeeper` unblocked by default.
- **4-Way Parallel Downloads** — HTTP Range parallel downloader (`>= 1 MiB`) with `64 KiB` buffered I/O, throttled Room updates, and offline FLAC/MP4 tagging.
- **Safe ONNX Guard** — `VocalTracker` catches `UnsatisfiedLinkError` when optional `.onnx` binaries are omitted, gracefully falling back to native autocorrelation DSP.

### Lyrics, AI & Share Cards
- **14+ Provider Cascade** — BetterLyrics, Binimum, Unison, LRCLIB, lrc.red, YouLyPlus, SimpMusic, KuGou (**HTTPS**), Genius, Megalobiz, Limusic, YouTube, Embedded tags, and installed **`.vinyl`/`.arch` module lyrics providers** (`ModuleLyricsProvider`).
- **Rich Formats** — LRC, Enhanced LRC, TTML (word/syllable sweep), QQ `QRCParser`, and **MLX** (`MlxFormat`: `[meta]`, `[agents]`, `[songparts]`, `[romanlyrics]`, `[translatedlyrics]`, `[bg:...]`).
- **Built-In Lyrics Editor** — `LyricsEditorDialog` with 50-step undo/redo, live tap-to-timestamp, `±0.5s` global shift, add/edit/delete lines.
- **Shareable Lyrics Cards** — `LyricsShareModal`: pick 1–6 lyric lines, toggle **Compact Strip** vs **Story (9:16)**, toggle VinylTune logo, live `renderLyricsShareCard` preview & Android `FileProvider` share sheet.
- **Provider Gating & Translation** — Honor `enabled_lyrics_providers` toggles plus translation/romanization controls.

    </td>
    <td width="50%" valign="top">

### Customization & Experience
- **94 / 94 Live Appearance Fields** — Zero dead toggles; every screen reads `LocalAppearance` (`Home`, `Explore`, `Library`, `Queue`, `DSP Rack`, `Stats/Replay`, `Downloads`, `Recognition`, `Player`, `Lyrics`).
- **Kyant0 Frosted Glass & AGSL Shaders** — 31-file `backdrop/` shader pipeline with `ContinuousCornerShape` and graceful API < 33 fallback.
- **Motion Canvas & Artist Signatures** — Multi-source animated album artwork (Apple Music, Tidal, Community, Spotify `sp_dc`) with battery/cellular heuristics.
- **Library Flexibility & Moderation** — Grid/List/Compact modes with pinch-to-zoom (`LibraryGridPinch`), `ContentModerationStore` (cycle-safe artist aliases, artist blocking, AI-slop filter), and SponsorBlock.
- **Instant Searchable Settings** — `SettingsSearchBar` indexes all 17 settings subpages & keywords live.
- **Replay & Year-in-Music Posters** — Period-synced `YearInMusicDialog` + **Share Replay Card** (`renderReplayPoster` 1080×1920 PNG export) directly from `StatsScreen`.

### Modules, Casting, Social & System
- **`.vinyl` / `.arch` QuickJS Plugin Host** — `ModulesManagerScreen` inspects real `ModuleManifest` metadata via `ModuleRuntime.inspect` (fixed in `v5.4.0`), and `ModuleMediaResolver` / `ModuleLyricsProvider` route streams & lyrics live.
- **Multi-Protocol LAN Casting** — `MdnsCastDiscovery` (`NsdManager` for Google Cast, FCast, DLNA/Sonos) paired with live `CastDialog` from the Player's Cast pill.
- **Listen Together (Party Mode)** — `PartyRuntimeBridge` links `ListenTogetherServerConfig` (self-hostable Rust `vinyltune-server` URL & gzip protobuf/JSON wire selector) into `VinyltunePlayerHost.party`.
- **Ambient AOD, Recognition Bubble & Widgets** — `AodDreamService` + `AodModeTileService`, draggable `FloatingMusicRecognitionService` overlay bubble, `MainActivity` Quick Settings tile deep-links (`ACTION_START_RECOGNITION` / `ACTION_OPEN_AOD`), and live `TurntableGlanceWidget` / `CapsuleGlanceWidget` (`ActionCallback` + theme sync).
- **Scrobbling, Discord & Local Shares** — Last.fm / ListenBrainz / Teal.fm with `ScrobbleRetry` startup install, Kizzy Discord Rich Presence, SMB2/SMB3 NAS & WebDAV streaming.
- **Safe Backups & Full Crash Diagnostics** — Room `exportSchema = true` (`2.json` baseline, no destructive `v2+` wipe), `ScheduledBackupWorker` (rotating daily/weekly/monthly ZIPs), and `formatFullStackTrace()` printing **every frame, cause & suppressed exception** with zero truncation.

    </td>
  </tr>
</table>

---

<div align="center">
  <h2><a id="-appearance-studio"></a>Appearance Studio — Live UI Matrix</h2>
  <p><em>Switch design languages, layouts, shaders, scrubbers, miniplayers, and navigation styles live — zero restarts.</em></p>
</div>

| Customization Axis | Count | Available Options |
| :--- | :---: | :--- |
| **Base Design Language** | **3** | Material 3 Expressive · Frosted Glass (Haze / AGSL) · Flat / Minimal |
| **Theme Modes** | **5** | OLED Pure Black · Studio Dark · Daylight Paper · System / Monet Dynamic · **Scheduled Day/Night** |
| **Player Layouts** | **15** | Vinyl Turntable · Classic Cover · Full-Bleed Sleeve · Motion Canvas · Compact Mini-Card · Lyrics Split Stage · Queue First · Audiophile Signal Chain · Minimalist Text · Waveform Stage · Landscape Split · **Editorial Frame** · **Morph Deck** · **Glass Deck** · **Expressive Modern** |
| **Backdrop Shaders** | **10** | Orbiting 4-Node Mesh · Bottom-15% Wash · Frosted Cover Blur · Pure Black OLED · Solid Dynamic · Animated Album Canvas · Custom Static Image · Ambient Particle Glow · **Dual-Stop Gradient** · **6-Node Glow Orbit** |
| **Scrubbers / Sliders** | **6** | Hairline Spring Capsule (`ThinSlider`) · Expressive Wavy Bar · **Squiggly Wave** · **Metro Train Rail** · Minimal Precision Line · Glowing Waveform Bar |
| **MiniPlayer Styles** | **9** | Floating Vinyl · Compact Bar · Minimal Chrome · Expandable Drawer · Edge-Peek · Full-Width Waveform · **Frosted Glass Pill** · **Circular Progress Ring** · **Expressive Tinted Pill** |
| **Navigation Bar Modes** | **5** | Liquid Glass Lens · Floating Pill Dock · **Apple Music Split (+Search)** · **Connected Dock Morph** · Compact Docked Bar |
| **One-Tap Presets** | **4** | *VinylTune Default* · *Frosted Glass* · *Expressive Color* · *AMOLED Minimal* (+ JSON Import/Export) |

---

<div align="center">
  <h2><a id="-icon-pack-showcase"></a>Artisan Icon Pack Showcase</h2>
  <p><em>Switch your launcher icon dynamically in-app via Android <code>activity-alias</code> — zero duplicates bundled.</em></p>
  <p>
    <img src="android/app/src/main/res/drawable/ic_pack_aqua_element.png" width="76" alt="Aqua Element" />
    <img src="android/app/src/main/res/drawable/ic_pack_blush_ribbon.png" width="76" alt="Blush Ribbon" />
    <img src="android/app/src/main/res/drawable/ic_pack_celestial_eclipse.png" width="76" alt="Celestial Eclipse" />
    <img src="android/app/src/main/res/drawable/ic_pack_celestial_smoke.png" width="76" alt="Celestial Smoke" />
    <img src="android/app/src/main/res/drawable/ic_pack_cosmic_crescent.png" width="76" alt="Cosmic Crescent" />
    <br/>
    <img src="android/app/src/main/res/drawable/ic_pack_elegant_pastel.png" width="76" alt="Elegant Pastel" />
    <img src="android/app/src/main/res/drawable/ic_pack_glossy_pastel.png" width="76" alt="Glossy Pastel" />
    <img src="android/app/src/main/res/drawable/ic_pack_lavender_blossom.png" width="76" alt="Lavender Blossom" />
    <img src="android/app/src/main/res/drawable/ic_pack_neon_pixel.png" width="76" alt="Neon Pixel" />
    <img src="android/app/src/main/res/drawable/ic_pack_sakura_monogram.png" width="76" alt="Sakura Monogram" />
  </p>
</div>

---

<div align="center">
  <h2><a id="-ecosystem"></a>Ecosystem Architecture</h2>
</div>

```mermaid
flowchart LR
    APP["vinyltune-app\nPure-Native Android Client\n(~20.6 MB · arm64-v8a)"]
    SRV["vinyltune-server\nRust 2024 · WebSocket\nProtobuf · redb · gzip"]
    LYR["vinyltune-lyrics\n9-Module Pure-JVM Library\nKotlin 2.0.21 · Ktor 3.0.3"]
    MOD[".vinyl / .arch Modules\nQuickJS Sandboxed Sources"]

    APP <-->|"Listen Together (wss://)"| SRV
    APP -->|"TTML / LRC / QRC Providers"| LYR
    APP <-->|"Streams & Lyrics"| MOD
```

| Repository | Stack | Role |
| :--- | :--- | :--- |
| **[vinyltune-app](https://github.com/theneotic/vinyltune-app)** | Kotlin 2.0 · Jetpack Compose · Media3 · C++/JNI | Slim phone-only Android player |
| **[vinyltune-server](https://github.com/theneotic/vinyltune-server)** | Rust 2024 · Tokio · Prost · `redb` · Docker | Self-hostable Listen Together sync server |
| **[vinyltune-lyrics](https://github.com/theneotic/vinyltune-lyrics)** | Kotlin 2.0.21 · Ktor 3.0.3 · Pure JVM 17 | 9 standalone lyrics provider modules |

---

## Release History

<details open>
<summary><b>Recent Releases (v5.2.0 – v5.4.3)</b></summary>

- **`v5.4.3`** — Rebuilt the Home feed with ambient tonal radial glow, morphing 9-lobed header badge & translucent action buttons, pill mood chips, centered Hero Quick Picks carousel (with toggle to 4-row snapped `SongStackShelf`), paginated 3×3 square Speed Dial pager with Shuffle tile & animated pill dots, rounded `Keep listening` cards, `Your playlists` card, 4-row `Forgotten favorites` stacks, and 2×2 artist discovery decks. Also fixed `IllegalArgumentException: Key "..." was already used` in `ModulesManagerScreen` and hardened `SearchScreen` / `CastDialog` `LazyColumn` keys.
- **`v5.4.2`** — Fixed Media3 `Player is accessed on the wrong thread` crashes (`startStatsTracking`, `extendQueueWithRadio`, and thread-safe Glance widget snapshots mirrored on main thread).
- **`v5.4.1`** — Clean README refresh and verified signed `arm64-v8a` release build (`20.69 MB`).
- **`v5.4.0`** — Fixed `ModulesManagerScreen` installer (`ModuleRuntime.inspect` / `ModuleManifest`), added live searchable **AutoEQ Headphones** in `DspRackDialog` (`AutoEqCatalog` + `ParametricEqualizer`), **`LyricsShareModal`** (1–6 lines, Compact Strip / Story 9:16, logo toggle, `FileProvider` share sheet), **Share Replay Poster** inside `StatsScreen` Wrapped card & period-synced `YearInMusicDialog`, and `MainActivity` Quick Settings tile deep-links (`ACTION_START_RECOGNITION` / `ACTION_OPEN_AOD`).
- **`v5.3.0`** — Added `ModuleMediaResolver` & `ModuleLyricsProvider`, `CastDialog` (`MdnsCastDiscovery`), live Glance widgets (`ActionCallback` + theme sync), `FloatingMusicRecognitionService`, `PartyRuntimeBridge`, and all `v5.2.1` fixes (`20.64 MB`).
- **`v5.2.1`** — Fixed `Theme.AppCompat` startup crash (`postSplashScreenTheme` + `installSplashScreen()` + `setTheme`) and replaced elided traces with full untruncated `formatFullStackTrace()` (`20.58 MB`).
- **`v5.2.0`** — Pure-native `arm64-v8a` slim migration (`114.02 MB → 20.58 MB`), R8 full mode, `94 / 94` live Appearance Studio fields, 15 Player / 10 Backdrop / 6 Scrubber / 9 MiniPlayer / 5 Nav styles, HTTP/2 pool, 4-way parallel Range downloads, DSP chain, `core-main`, MLX + Limusic + `LyricsEditorDialog`, `AodDreamService`, `ScheduledBackupWorker`, Room `2.json` migration safety, and Android 16 fixes.

</details>

---

## <a id="-local-development"></a>Local Development

### Prerequisites
- **JDK 17**
- **Android SDK** (Build Tools `35.0.0+`, Compile SDK `35`/`36`)
- **Android NDK + CMake `3.22.1`** (for native `arm64-v8a` audio libraries)

### Verify Compilation (No APK)
```bash
cd android
./gradlew :app:compileDebugKotlin
```

### Build Signed Release APK
```bash
cd android
./gradlew assembleRelease
```

<div align="center">
  <br/>
  <sub>MIT © <a href="https://github.com/theneotic">theneotic</a></sub>
</div>
