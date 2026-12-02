# अहम् Music

**by Dharmendra**

One player for the music you already have. Spotify, YouTube Music, the files on your
phone and add-on catalogues, in one quiet, native Android app.

<p align="center"><em>Your music. Nothing else.</em></p>

---
<p align="center"><b>DOWNLOAD ON YOUR MOBILE</b></p>
<div align="center">
  <a href="https://github.com/dharma-labs/ahamusic/releases/download/v1.0.0/AHAM-Music-1.0.0.apk">
    <img src="https://img.shields.io/badge/Download-AHAM--Music--1.0.0.apk-00B4D8?style=for-the-badge&logo=android&logoColor=white" alt="Download AHAM Music APK" height="42" />
  </a>
  <br />
  <sub>Android 8.0+ • <a href="https://github.com/dharma-labs/ahamusic/releases/tag/v1.0.0">Release Notes (v1.0.0)</a></sub>
</div>

<br />

<table>
  <tr>
    <td><img src="https://github.com/user-attachments/assets/3a10b9cc-48df-4114-96fe-481ed6db41e6" width="210" alt="Screenshot 1" /></td>
    <td><img src="https://github.com/user-attachments/assets/1da00f0a-70e0-4cc1-85cb-f5e44943f4d0" width="210" alt="Screenshot 2" /></td>
    <td><img src="https://github.com/user-attachments/assets/31698338-3742-44d6-a517-d49f7ce9b481" width="210" alt="Screenshot 3" /></td>
    <td><img src="https://github.com/user-attachments/assets/0f8ebbc7-c2a8-4d99-bbdc-9a172d6f7c63" width="210" alt="Screenshot 4" /></td>
    <td><img src="https://github.com/user-attachments/assets/851074da-2ed0-4d89-80a3-842d5054a86d" width="210" alt="Screenshot 5" /></td>
    <td><img src="https://github.com/user-attachments/assets/47de510e-7116-47da-9886-11adadcfc38f" width="210" alt="Screenshot 6" /></td>
    <td><img src="https://github.com/user-attachments/assets/cd9c0bc5-904b-469b-9dc3-a6752ad29d75" width="210" alt="Screenshot 7" /></td>
    <td><img src="https://github.com/user-attachments/assets/197d0f20-fcd9-4e58-b123-9ad84c24affb" width="210" alt="Screenshot 8" /></td>
    <td><img src="https://github.com/user-attachments/assets/da2960a8-c230-41b5-951a-ffbf1f0591d5" width="210" alt="Screenshot 9" /></td>
  </tr>
</table>

---

## What it is

अहम् Music is a open source project, built around a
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
- **AHAM RECAP**: five story cards of your own listening, month / year / all time, with a
  9:16 card for the share sheet.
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


Optional build flags:

| Flag | Effect |
| --- | --- |
| `-Popen sourceNoInternet` | Builds a variant whose manifest forbids opening a socket, for offline verification. |
| `-Popen sourceAbiSplits` | Splits release output per ABI next to the universal APK. |

## Design

The mark is the Devanagari letter **अ** — *aham*, "I". It is drawn from the platform's
own Devanagari face and shipped as vector paths, so the icon, the splash and the
in-app wordmark are the same drawing at every size.

The splash holds the mark on near-black, then opens into the app on an iris. Cold start
does not wait for a network call, a font download or a remote config.

## Credits

- [Mornye](https://github.com/mornyeapp/Mornye), [BitChord](https://github.com/kushagrasinghx/BitChord), [Resona](https://github.com/code-saksham-hash/Resona)  — the upstream projects this fork is built on. Its playback architecture, source integrations, and much of its visual language are the work of the open source and Mornye contributors. Licensed GPL-3.0.
- **Bloome** and **opentune** — design references for calm, artwork-led music interfaces.
- **AndroidX Media3**, **Coil**, **Ktor**, and the other libraries listed in `app/build.gradle.kts`.
- **Lyrics providers** — credit to lrc.red, BiniLyrics, BetterLyrics, LyricsPlus, SimpMusic, Unison, Megalobiz, KuGou, LRCLIB, and Genius.

अहम् Music is not affiliated with, endorsed by or connected to Spotify, YouTube, Google
or the open source project.

## # About AHAMUSIC 

AHAMUSIC is an independent, community-driven, third-party audio player and client. It is not affiliated with, endorsed by, or officially connected to Google LLC, YouTube Music, Deezer, Telegram, or their respective parent organizations.

- **No Media Hosting:** AHAMUSIC does not host, upload, or distribute copyrighted music files. It functions solely as a media interface, allowing users to access locally stored audio or stream content through publicly accessible or user-authorized third-party APIs.

- **Responsible Use & API Compliance:** AHAMUSIC is developed for personal, educational, research, and other lawful purposes. Users are responsible for ensuring that their activities comply with applicable copyright legislation, platform policies, and third-party API terms of service.

- **Third-Party Platform Limitations:** AHAMUSIC aims to provide a clean and streamlined listening experience. However, it does not promise uninterrupted access, permanent ad-free playback, or the circumvention of restrictions imposed by third-party services.

- **Open Source & Copyleft:** AHAMUSIC is free and open-source software distributed under the GNU General Public License v3.0 (GPL-3.0). Anyone may use, modify, redistribute, or commercially distribute the software, provided they comply with the license terms, including preserving the same licensing freedoms and making the corresponding source code available when required.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).

Built by Dharmendra.
