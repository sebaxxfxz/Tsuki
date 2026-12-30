# Changelog

Notable changes to TSuki. Older versions are described in [GitHub Releases](https://github.com/sebaxxfxz/TSuki/releases).

## 4.9.9 (2026-12-30)

### Added
- Redesigned video channel screen in Material 3 Expressive: new header, icon section selector, featured video, two-column playlists and an About section with stats.
- Search and share a channel from the top bar.
- Save a channel's playlists to your Library.

### Fixed
- Channel playlists now show their cover and video count instead of an empty dark block.
- Channel sections load more items automatically when scrolling.
- Changing the video order in a channel no longer mixes results from the previous order.
- Closing the floating video no longer brings it back while the same video is loading.

## 4.9.8 (2026-12-29)

### Added
- Save playlists created by others to your Library (and sync likes with YouTube Music when signed in).

### Fixed
- Pressing Back from a video opened from search now returns to search results instead of Home.
- MiniPlayer playback bar no longer stays hidden when starting a playlist.
- Improved 3-button navigation support: synced system bar contrast, bottom/landscape insets across Shorts, sheets and lists, and Back navigation to the home tab.

## 4.9.7

### Fixed
- App shortcuts in the `foss` build opened the `full` build instead of their own app.

## 4.9.6 (2026-12-25)

Changes since 4.3.0.

### Added
- AutoMix: beat and energy aware transitions, analyzed on the device.
- Radio builder from 1 to 5 artists or songs, with variety and mood.
- Lyrics translation (Google, or Gemini with your own key) and romanization.
- Playback to Google Cast (`full` only), DLNA and FCast devices.
- Smart downloads, download manager and playlists kept available offline.
- Filter for AI-generated music in automatic queues, recommendations and radios.
- Bit-Perfect output for compatible DACs (Android 14 or later).
- Per-device AutoEQ, crossfeed, stereo width, reverb, vocal reduction and 8D audio.
- Floating bubble to recognize songs from any app.
- Automatic backups.
- Turntable, listening stats and expressive player widgets.
- Bluetooth codec and stream details.

### Changed
- Redesigned player, queue and artist screen.
- Settings reorganized into sections.

### Fixed
- Playback stability, including on Android 17.
