# अहम् Music

**by Dharmendra**

One player for the music you already have. Spotify, YouTube Music, the files on your
phone and add-on catalogues, in one quiet, native Android app.

<p align="center"><em>Your music. Nothing else.</em></p>

---

## What it is

अहम् Music is a fork of [Melo](https://github.com/aarush-io/melo), rebuilt around a
single idea: a music player should get out of the way. No feed to scroll, no
recommendation engine shouting for attention, no advertising, no account required.

The interface is monochrome by design. Artwork supplies the colour, the type does the
rest, and every screen uses the same spacing, the same three surface steps and the same
motion curve.

## What actually plays

Nothing here is a mock. Every source below is a real integration:

| Source | Role |
| --- | --- |
| **Spotify** | Catalogue, library, playlists and metadata. Tracks play through their YouTube Music match, resolved per track. |
| **YouTube Music** | Search, home, artist and album pages, and the audio stream itself. |
| **Local files** | On-device library read through MediaStore. |
| **Add-ons** | Optional catalogues that provide search results and plain progressive, DASH or HLS streams. |

Spotify's own audio is not decoded here and no DRM is touched. If a track cannot be
matched, the app says so instead of pretending.

## Features

- **One search** across every connected source, or narrowed to one.
- **A real library**: songs, albums, artists, playlists, downloads and local files.
- **Universal playlists** and favourites that do not care which source a track came from.
- **Synced lyrics**, word by word, with a shareable still card.
- **A queue you control**: reorder, play next, history, sleep timer.
- **Background playback** through a Media3 session, with notification and lock-screen controls.
- **Downloads and offline mode**, so a flight does not stop the music.
- **Light and dark themes**, five app icons, liquid-glass surfaces, an equalizer and
  volume normalisation.
- **Cast**, backups and Discord presence, if you want them.

## Privacy

- No analytics SDK is bundled. The usage-analytics switch that upstream shipped is gone,
  because there is nothing behind it to switch.
- No advertising ID, no trackers, no presence pings to anybody's server.
- No account is required to use the app. Connecting an account is optional and only
  affects what that source can show you.
- The only network traffic is the traffic your chosen sources need to answer you.

See [PRIVACY.md](PRIVACY.md) for the upstream description of what the music sources
themselves receive.

## Build it

Requirements: JDK 21 or newer, and the Android SDK with platform 37 and build-tools 37.

```bash
# point Gradle at your SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

A release build needs a signing config; create `.signing/melo-release.properties` with
`storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run
`./gradlew :app:assembleRelease`.

Optional build flags:

| Flag | Effect |
| --- | --- |
| `-PmeloNoInternet` | Builds a variant whose manifest forbids opening a socket, for offline verification. |
| `-PmeloAbiSplits` | Splits release output per ABI next to the universal APK. |

## Design

The mark is the Devanagari letter **अ** — *aham*, "I". It is drawn from the platform's
own Devanagari face and shipped as vector paths, so the icon, the splash and the
in-app wordmark are the same drawing at every size.

The splash holds the mark on near-black, then opens into the app on an iris. Cold start
does not wait for a network call, a font download or a remote config.

## Credits

- **[Melo](https://github.com/aarush-io/melo)** — the upstream project this fork is built
  on. Its playback architecture, source integrations and much of its visual language are
  the work of the Melo contributors. Licensed GPL-3.0.
- **Bloome** and **opentune** — design references for calm, artwork-led music interfaces.
- **AndroidX Media3**, **Coil**, **Ktor** and the other libraries listed in
  `app/build.gradle.kts`.

अहम् Music is not affiliated with, endorsed by or connected to Spotify, YouTube, Google
or the Melo project.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).

Built by Dharmendra.
