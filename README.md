# VX Player — Video Player for Android

<p align="center">
  <img src="store-assets/icon.png" alt="VX Player app icon" width="128" />
</p>

<p align="center">
  <a href="https://github.com/aravind9643/vx-player-android/releases/latest"><img src="https://img.shields.io/github/v/release/aravind9643/vx-player-android?label=Download&color=1E6BF1" alt="Latest release" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-1E6BF1" alt="Android 8.0 or later" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-1E6BF1" alt="GPL-3.0 license" /></a>
</p>

![VX Player feature graphic](store-assets/feature-graphic.png)

VX Player is a free, ad-free video player for the videos on your phone and your home network. It opens on your folders, works offline, and is built with Jetpack Compose, Material 3 Expressive, AndroidX Media3 and FFmpeg.

## Screenshots

| Folders | Videos | Player | Equalizer |
| :---: | :---: | :---: | :---: |
| ![Folders](store-assets/screenshot-1-folders.png) | ![Videos](store-assets/screenshot-2-videos.png) | ![Player](store-assets/screenshot-3-player.png) | ![Equalizer](store-assets/screenshot-4-equalizer.png) |

![Player with the phone held sideways](store-assets/screenshot-5-landscape.png)

## Installation

Download the APK from the [Releases](https://github.com/aravind9643/vx-player-android/releases/latest) page and open it on your phone. Most phones need `arm64-v8a`; if that one does not install, use `universal`.

Coming from an older build (app ID `io.github.aravind9643.haloplayer`)? This one is `io.aravind9643.vxplayer`, so it installs as a new app next to the old one and can't take over its history, playlists or vault. Move vault files out of the old app, set the new one up, then uninstall the old version. Later updates arrive in the app as usual.

## First start

A short tour opens the first time: a practice video to try the gestures on (swipe to seek, up and down for brightness and volume, double-tap to skip), then the library, the home network and TVs, the private vault, and access to your videos. **Settings → General → Show the tour again** replays it.

## Features

**Playback**
- Hardware decoding with FFmpeg fallback, switchable while you watch
- Every decoder FFmpeg has, including Xvid, DivX, WMV, VC-1, RealVideo, Flash, Theora and ProRes, with a reader for their older file types
- HLS and DASH streams, external audio files
- Videos and music on your computers and NAS: Windows shares (SMB 2 and 3), FTP and WebDAV
- Plays on smart TVs over DLNA, with the phone as the remote control (no Chromecast)
- Speed from 0.25× to 4×, A–B repeat, one frame at a time, chapters, bookmarks, queue, shuffle, sleep timer
- Picture-in-picture, popup player over other apps, background and audio-only playback
- Resume automatically, ask, or start over; remembers speed, tracks, zoom and brightness if you want

**Picture and sound**
- Aspect ratios, pinch zoom, mirror, rotation, color filters, screenshots, and a screen rate that matches the video
- 10-band equalizer, bass boost, night audio, channel modes, volume up to 300%, audio delay, and saving a video's sound to a file

**Subtitles**
- Embedded, SRT, WebVTT and ASS/SSA with their full styling, delay and speed correction
- Two subtitles at once; drag them, pinch them, or swipe them to jump to the next line
- OpenSubtitles search with your own free API key

**Music**
- Songs by title, album, artist, folder and playlist, with cover art and search
- A player of its own with queue, shuffle, repeat, equalizer, speed and sleep timer
- Keeps playing in the background, with controls in the notification and on the lock screen

**Library**
- Opens on your folders; search works everywhere, and one button resumes the last video
- List, compact and grid layouts, quick filters, pinned items, swipe actions, multi-select
- History, favorites, playlists, statistics, and a storage page that finds large and duplicate files
- Recycle bin on Android 11 and later, and home-screen shortcuts to folders
- A kids lock that only opens with a sum
- An optional app lock with your fingerprint, face or screen lock (Settings → General)
- A private vault that moves videos into app storage behind a PIN, with biometrics and a recovery code. The files are hidden from other apps but not encrypted, and uninstalling the app deletes them

**Look and feel**
- A clean blue look by default, or Material You colors and nine accents in five styles; light, dark and black themes; five font choices or a font file of your own, four app icons. The look is shared with the author's other apps through [android-core](https://github.com/aravind9643/android-core)
- Configurable gestures, player buttons and seek bar
- Backup and restore

## Privacy

There are no ads, accounts or trackers. The app goes online only when you play a stream, open a server or TV you chose, search for subtitles, or check for updates. Server passwords are encrypted on your phone and left out of backups. Checking at start is off until you turn it on.

## Updates

**Settings → About and updates** finds new versions on this repository's releases page, downloads the right APK, checks its SHA-256 and signature, and hands it to Android to install. The updater comes from android-core's `core-update`; release APKs must keep names ending in `-<abi>.apk` or `-universal.apk`.

## Building

You need JDK 21 and Android SDK platform 37.2. The build, versions and release setup come from android-core's shared Gradle plugin (`io.aravind9643.android-app`) and version catalog (`core`); `gradle/libs.versions.toml` only lists the few libraries the family doesn't share.

```bash
./gradlew testDebugUnitTest   # also draws every screen into app/build/screens
./gradlew assembleDebug
```

The pictures above come from the app's own screens, with sample videos. `python tools/store_assets.py` makes them again after the tests have run.

For a signed release, set `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`, then run `./gradlew assembleRelease`.

To publish from GitHub, store the same key once as the repository secrets `HALO_KEYSTORE_BASE64`, `HALO_KEYSTORE_PASSWORD`, `HALO_KEY_ALIAS` and `HALO_KEY_PASSWORD`, then push a `v*` tag. The release runs through android-core's shared workflow, with notes from `.github/release-notes/v<version>.md`. Keep that key safe: Android accepts an update only if it is signed with the key of the installed version.

## Project structure

The code follows android-core's [app structure](https://github.com/aravind9643/android-core#app-structure), under `io.aravind9643.vxplayer`:

- `VxPlayerApplication`, `MainActivity` at the root; `app/` holds `AppRoot` (lock, tour, app), the navigation shell and `MainViewModel`
- `data/` with `local/` (library scanning, history, vault, recycle bin), `remote/` (home network, TV casting, OpenSubtitles), `repository/`, `model/` and `prefs/`
- `feature/<name>/` for each screen, with `components/` for its pieces; the playback engine lives in `feature/player/engine/`
- `ui/` for the theme glue and the video lists and cards, `service/` for playback, casting and shortcuts, `util/` for the rest

## Credits

- [AndroidX Media3](https://github.com/androidx/media), [NextLib](https://github.com/anilbeesetti/nextlib) and [FFmpeg](https://ffmpeg.org/), built as described in [codecs](codecs/README.md)
- [android-core](https://github.com/aravind9643/android-core) for the shared theme, components, motion and updater, which uses [material-color-utilities](https://github.com/jordond/materialkolor) by Jordon de Hoog and Google
- [jcifs-ng](https://github.com/AgNO3/jcifs-ng) (LGPL-2.1), [Apache Commons Net](https://commons.apache.org/proper/commons-net/) and [OkHttp](https://square.github.io/okhttp/) for the home network
- Inter, Plus Jakarta Sans, Sora and Space Grotesk, under the [SIL Open Font License](app/src/main/assets/licenses/fonts.txt)

## License

[GNU General Public License v3.0](LICENSE)
