<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="120" height="120" alt="TSuki" />

  <h1>TSuki</h1>

  <p><b>English</b> · <a href="README.es.md">Español</a></p>

  <p>
    <strong>Native music and video client for Android, built with Kotlin and Jetpack Compose.</strong><br />
    <sub>Ad-free streaming, word-by-word karaoke lyrics, equal-power crossfade, multiple accounts and Material 3 Expressive.</sub>
  </p>

  <p>
    <a href="https://sebaxxfxz.github.io/TSuki/"><b>Website</b></a> ·
    <a href="#screenshots"><b>Screenshots</b></a> ·
    <a href="#download"><b>Download</b></a> ·
    <a href="#features"><b>Features</b></a> ·
    <a href="#architecture"><b>Architecture</b></a> ·
    <a href="#build"><b>Build</b></a> ·
    <a href="#credits"><b>Credits</b></a>
  </p>

  <p>
    <a href="https://github.com/sebaxxfxz/TSuki/releases/latest">
      <img src="https://img.shields.io/github/v/release/sebaxxfxz/TSuki?style=for-the-badge&color=6366f1&labelColor=111318&logo=github" alt="Latest version" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/releases">
      <img src="https://img.shields.io/github/downloads/sebaxxfxz/TSuki/total?style=for-the-badge&color=0ea5e9&labelColor=111318" alt="Downloads" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/stargazers">
      <img src="https://img.shields.io/github/stars/sebaxxfxz/TSuki?style=for-the-badge&color=eab308&labelColor=111318" alt="Stars" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/issues">
      <img src="https://img.shields.io/github/issues/sebaxxfxz/TSuki?style=for-the-badge&color=ef4444&labelColor=111318" alt="Issues" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/sebaxxfxz/TSuki?style=for-the-badge&color=22c55e&labelColor=111318" alt="GPL-3.0 license" />
    </a>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3ddc84?style=flat-square&logo=android&logoColor=white&labelColor=111318" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/Kotlin-2.2-7f52ff?style=flat-square&logo=kotlin&logoColor=white&labelColor=111318" alt="Kotlin 2.2" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=111318" alt="Jetpack Compose Material 3" />
    <img src="https://img.shields.io/badge/Media3-ExoPlayer-f97316?style=flat-square&labelColor=111318" alt="Media3 ExoPlayer" />
  </p>
</div>

---

> [!IMPORTANT]
> **Availability and use:** TSuki is an independent open-source client that connects to YouTube and YouTube Music. If YouTube Music is not available in your region, you will need a VPN or proxy in a supported one. You use it with your account at your own risk.

> [!TIP]
> **Official source:** Download TSuki only from [GitHub Releases](https://github.com/sebaxxfxz/TSuki/releases/latest) or through [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sebaxxfxz/TSuki). There is no official Google Play release.

---

<a id="screenshots"></a>

## Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/reproductor.webp" width="250" alt="Player with artwork, progress bar and controls" /><br /><sub><b>Player</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/letras.webp" width="250" alt="Synced lyrics with the current word highlighted" /><br /><sub><b>Karaoke lyrics</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/cola.webp" width="250" alt="Editable playback queue" /><br /><sub><b>Queue</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/biblioteca.webp" width="250" alt="Library showing the local music tab" /><br /><sub><b>Library</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/sonido.webp" width="250" alt="Sound panel with speed, pitch and equalizer" /><br /><sub><b>Sound</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/ajustes.webp" width="250" alt="Settings screen" /><br /><sub><b>Settings</b></sub></td>
  </tr>
</table>

<sub>The app is available in English and Spanish; these screenshots show it in Spanish. The songs, artists and artwork are fictional.</sub>

---

<a id="download"></a>

## Download

<div align="center">
  <p>
    <a href="https://github.com/sebaxxfxz/TSuki/releases/latest">
      <img src="https://img.shields.io/badge/Download%20APK-GitHub%20Releases-6366f1?style=for-the-badge&logo=github&logoColor=white&labelColor=111318" alt="Download APK from GitHub Releases" />
    </a>
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sebaxxfxz/TSuki">
      <img src="https://img.shields.io/badge/Get%20it%20on-Obtainium-8b5cf6?style=for-the-badge&logo=android&logoColor=white&labelColor=111318" alt="Add to Obtainium" />
    </a>
  </p>
</div>

Requires Android 7.0 or later. Pick the APK for your device:

| File | Devices |
| :--- | :--- |
| `TSuki-v<version>-full-arm64-v8a.apk` | **Recommended.** Almost all current phones (64-bit). |
| `TSuki-v<version>-full-armeabi-v7a.apk` | Older 32-bit phones. |
| `TSuki-v<version>-full-x86_64.apk` | Emulators and x86_64 devices. |
| `TSuki-v<version>-full-universal.apk` | Any of the above. Larger; use it if you are not sure which one to pick. |

The `foss` files (`TSuki-v<version>-foss-*.apk`) are the variant without Discord.

---

<a id="features"></a>

## Features

### Playback
- **Ad-free:** streaming from YouTube Music, with NewPipeExtractor as a fallback.
- **Crossfade and AutoMix:** equal-power or gapless transitions. AutoMix analyzes beats and vocals on the device, using models that are downloaded separately.
- **Casting:** playback to Google Cast (`full` only), DLNA and FCast devices.
- **Music and video:** video up to 1080p, subtitles, SponsorBlock and Return YouTube Dislike.
- **Editable queue and AI filter:** reorder with gestures, let radio continue when it ends, and filter out AI-generated music in automatic queues, recommendations and radios.
- **Offline and smart downloads:** download manager, daily smart downloads over Wi-Fi and playlists kept available offline.
- **Android Auto**, background playback and sleep timer.

### Lyrics and discovery
- **Word-by-word karaoke** with Enhanced LRC and TTML, plus translation (Google, or Gemini with your own key) and romanization.
- **Several lyrics sources**, including LRCLIB, BetterLyrics, KuGou and YouTube, plus a built-in editor.
- **Radio builder:** create a radio from 1 to 5 artists or songs with variety and mood, and save it as a playlist.
- **Song recognition** for music playing around you, from any app with a floating bubble, and history.
- **YouTube subscriptions, Shorts and comments** without leaving the app.

### Sound
- **Equalizer and DSP:** profiles, per-device AutoEQ, crossfeed, stereo width, reverb, vocal reduction and 8D audio.
- **Bit-Perfect output** for compatible DACs (Android 14 or later), plus Bluetooth codec and stream details.
- **Bass Boost, Virtualizer** and volume normalization.
- **Speed and pitch** in real time.

### Library and backups
- **Multiple Google accounts** with quick switching.
- **Playlists, likes and local music** in one place.
- **Import** from Spotify (JSON, CSV, M3U) and ArchiveTune ZIP backups.
- **Selective and automatic backups** to ZIP or JSON.

### Customization
- **Material 3 Expressive** with light, dark and OLED themes.
- **Configurable player:** animated backgrounds, styles, controls and artwork.
- **AOD mode**, turntable, listening stats and expressive player widgets, alternative icons and shareable stats cards.
- **Optional Discord Rich Presence.**

See [CHANGELOG.md](CHANGELOG.md) for the full version history.

---

<a id="architecture"></a>

## Architecture

Kotlin, Jetpack Compose, Media3, Ktor, Koin, Room and DataStore. Exact versions are in [`libs.versions.toml`](gradle/libs.versions.toml).

| Module | Responsibility |
| :--- | :--- |
| `:app` | Compose UI, playback service, lyrics, accounts, widgets and importers. |
| `:core:domain` | Domain models. |
| `:core:data` | Local persistence with Room. |
| `:core:network` | InnerTube client, fallback extractor, SponsorBlock and Return YouTube Dislike. |
| `:core:playback` | Queue and audio policies, crossfade and AutoMix planning. |

---

<a id="build"></a>

## Build

You need **JDK 21**, the **Android SDK** (API 37) and a `local.properties` file in the project root with `sdk.dir=/path/to/your/Android/Sdk`.

```bash
git clone https://github.com/sebaxxfxz/TSuki.git
cd TSuki
./gradlew :app:assembleFullDebug
```

The APK is written to `app/build/outputs/apk/full/debug/`, for example `app-full-arm64-v8a-debug.apk`.

| Variant | Difference |
| :--- | :--- |
| `full` | Includes Discord Rich Presence. |
| `foss` | No Discord. Installs alongside `full` as `com.example.tsuki.foss`. Build it with `:app:assembleFossDebug`. |

For tests and technical notes, see [CONTRIBUTING.md](CONTRIBUTING.md).

---

<a id="credits"></a>

## Credits

| Project | Contribution | License |
| :--- | :--- | :--- |
| [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) | Stream extraction and comments fallback | GPL-3.0 |
| [Better Lyrics](https://github.com/better-lyrics/better-lyrics) | Lyrics enhancement and sync | GPL-3.0 |
| [LRCLIB](https://lrclib.net) | Open database of synced lyrics | MIT / Public |
| [InnerTune](https://github.com/z-huang/InnerTune) | Initial reference for architecture and InnerTube | GPL-3.0 |
| [Flow](https://github.com/Flow-Tube/Flow) | Basis for the NewPipe Extractor integration and its helpers | GPL-3.0 |
| [Beat This!](https://github.com/CPJKU/beat_this) | Beat model for AutoMix | MIT |
| [Open-Unmix](https://github.com/sigsep/open-unmix-pytorch) | Vocal separation model for AutoMix | MIT |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | On-device inference | MIT |

AutoMix and Flow notices are in [NOTICE.md](NOTICE.md).

---

Distributed under the [GNU General Public License v3.0](LICENSE).
