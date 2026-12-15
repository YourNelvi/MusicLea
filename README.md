# MusicLea

An Android music downloader.

MusicLea fetches audio with an embedded yt-dlp runtime, publishes each finished file to the shared `Music/MusicLea` collection, and hands it to whatever player you already use. It never plays audio itself.

## Status

Active development.

- **Done** — device library: MusicLea reads the tracks already on the device through MediaStore, keeps them in a local database, and survives restarts.
- **Done** — download engine: resolve a URL, download one audio file or every entry of a playlist, publish it to the shared music collection, and record the result.
- **Done** — settings surface: every download choice (format, quality, cover, cleanup, duplicates, folders and names) exposed in one place, with the update check next to it.
- **In progress** — device verification pass.

## Features

- Scans the device media library through MediaStore and keeps it in sync.
- Downloads a single audio stream, or every entry of a playlist, from a URL through an embedded yt-dlp runtime.
- Keeps public downloads anonymous by default. Settings can import a Netscape `cookies.txt` per supported service (YouTube Music, YouTube, Facebook, TikTok, Instagram, Pinterest, X, Reddit and Vimeo); each jar stays in private storage and is passed only to its own service, never as a fallback for another.
- Says when a link needs a session and which one is missing, without blocking the public path. OAuth is offered for no service: none of them publishes an official flow that authorizes downloading media, and the engine reads a cookie file only, so no token ever reaches it.
- Picks the container (Opus or M4A) and the quality ceiling, and can list the streams a source offers before the download starts.
- Embeds the cover, crops it to a square, and cleans the title and the catalog tags the source adds.
- Asks before downloading a song that is already in the collection, and then offers to replace it or to keep both.
- Retries a failed download once, then cleans up and says what went wrong.
- Publishes every finished download to `Music/MusicLea`, tagged with title, artist, album and duration.
- Lists every download with its state, and opens the published file in your own player.
- Can check a public GitHub Releases repository for a newer build and offer it inside the app, installing it only after the published SHA-256 matches the downloaded bytes. The check is off until you turn it on in Settings.

## Build

Requirements: JDK 17 and an Android SDK with platform 37.

```bash
./gradlew :app:assembleDebug     # build the APK
./gradlew :app:testDebugUnitTest # JVM tests
./gradlew :app:connectedDebugAndroidTest # instrumented tests, device attached
```

The download runtime ships native libraries for `arm64-v8a` and `armeabi-v7a`. To build for an x86 emulator, add `x86_64` to the `abiFilters` list in `app/build.gradle.kts`.

## License

MusicLea is released under the **GNU General Public License v3.0**. The full text is in [LICENSE](LICENSE).

### Third-party components

| Component | License | Role |
| --- | --- | --- |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | Unlicense | The downloader that actually fetches media |
| [JunkFood02/youtubedl-android](https://github.com/JunkFood02/youtubedl-android), a fork of [yausername/youtubedl-android](https://github.com/yausername/youtubedl-android) | GPL-3.0 | Android wrapper and the bundled Python runtime |

## Product reference

MusicLea started as a study of how [Mornye](https://github.com/mornyeapp/Mornye) and [Seal](https://github.com/junkfood02/Seal) work: both were read as products, not as codebases to copy. **No code from either project is used here.** What MusicLea took from them was the shape of the problem — a downloader that hands files to a player you already own — and nothing else.

Mornye is licensed under LGPL-3.0 and Seal under GPL-3.0. Neither license reaches this project, because neither project's code was copied. What reaches it is GPL-3.0, through `youtubedl-android`.

## Downloading content

MusicLea ships no provider list and no bundled sources. It downloads whatever URL you hand it, and it stores what it downloads on your own device. You are responsible for holding the rights to the content you download, and for following the terms of the services you use it with.
