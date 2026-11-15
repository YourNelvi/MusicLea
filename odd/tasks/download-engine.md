# MusicLea — Download engine

Objective: make MusicLea actually download audio through an embedded yt-dlp runtime and publish every file to the shared music collection, so a dedicated player can read it.
Branch: `main` · Delivery: GitHub Releases only (no Play Store) · License: GPL-3.0 · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build check: `.\gradlew.bat :app:assembleDebug` · Instrumented: `.\gradlew.bat :app:connectedDebugAndroidTest`

## Specs

**S1 — License and attribution.** The project is GPL-3.0. The repository root holds the verbatim GPL-3.0 text in `LICENSE`. `README.md` states the license and credits the bundled runtime: yt-dlp (Unlicense) executed through `io.github.junkfood02.youtubedl-android` 0.18.1 (GPL-3.0), a fork of `yausername/youtubedl-android` maintained by JunkFood02. Settings shows the license and the same attribution.

**S2 — Network permission.** `AndroidManifest.xml` declares `android.permission.INTERNET`.

**S3 — Engine packaging.** The build depends on `io.github.junkfood02.youtubedl-android:library:0.18.1` from Maven Central. Native libraries are extracted at install (`useLegacyPackaging = true`), and ABI filters keep `arm64-v8a` and `armeabi-v7a`. `:app:assembleDebug` stays green.

**S4 — Initialization.** The embedded runtime initializes exactly once per process, off the main thread. A failed initialization is reported as a state the UI can show; it must not crash the process.

**S5 — Resolution.** Given a URL, the engine returns the source id, title, uploader used as artist, duration in milliseconds, and thumbnail URL, or a typed failure. No file is written during resolution.

**S6 — Download.** Given a URL and a destination directory, the engine writes exactly one audio file into app-private storage, reports progress in `0f..1f`, and returns the absolute path and extension. The format preference is `m4a`, then `mp3`, then any audio-only stream. No video stream is downloaded and no re-encoding is required.

**S7 — Publication.** A finished file is copied into the shared collection `Music/MusicLea` through `MediaStore.Audio.Media`, tagged with title, artist, album and duration, and its `content://` URI is returned. The app-private copy is deleted only after the MediaStore row exists. A publication failure leaves the app-private file in place.

**S8 — Persistence.** A `downloads` table records every attempt: source URL, source id, title, artist, duration, thumbnail, state, bytes written, destination URI and error message. State transitions are `queued → running → completed | failed`. The database moves to version 2 with a migration that preserves the existing `tracks` rows.

**S9 — Home.** Home shows a URL field and a Download action. The screen shows resolving, running with a numeric percentage, completed with the title, and failed with the recorded error text. Submitting the same URL again while it is running is ignored.

**S10 — Downloads.** The Downloads tab lists recorded downloads newest first, showing state and title. Tapping a completed entry opens the published `content://` URI in the user's own player through `ACTION_VIEW`; MusicLea never plays audio itself.

**S11 — Checks.** JVM tests cover the download state machine, the entity-to-domain mapping and the resolution mapping against a fake engine. An instrumented test opens version 2 of the database and proves the migration kept the `tracks` rows. Device verification confirms one real download from a real URL, the file visible to the system media scanner, and a clean `adb logcat -b crash`.

Out of scope, stated so nobody adds it: playback, playlists, favorite lists, a JS extension host, and any bundled provider registry.

## Tasks

| ID | Spec | Route | Status | Evidence |
|----|------|-------|--------|----------|
| T1 | S1–S3 — license, network, engine dependency, packaging | inline | pending | — |
| T2 | S8 — `downloads` entity, DAO, database v2 and migration test | inline | pending | — |
| T3 | S4–S6 — engine port, yt-dlp adapter, fake and JVM tests | inline | pending | — |
| T4 | S7 — MediaStore publisher and instrumented test | inline | pending | — |
| T5 | S9 — download repository state machine and Home UI | inline | pending | — |
| T6 | S10 — Downloads list and open-in-player handoff | inline | pending | — |
| T7 | S11 — device verification and closure | inline | pending | — |

Route note: every task runs inline. No writer delegation reason holds — one module, one understood change at a time, no parallel independent units, parent context below the backstop. T3 and T4 touch different files, but T4 depends on T3's output type, so they are not independent and must not run as parallel writers.

## Log

**L1 — 2026-11-14** — User request, verbatim: "quiero que descargue musica asi como mornye"

**L2 — 2026-11-14** — Engine decision, user answer verbatim: "Extractor embebido (GPL-3.0) (Recommended)". Consequence accepted: the whole application becomes GPL-3.0 and cannot be closed later, in exchange for working downloads within days instead of a multi-month extension host. Verified before coding: Mornye's core ships no sources; it runs third-party JavaScript in an embedded QuickJS VM (`rust_backend/crates/extensions/`, `rquickjs`), so "like Mornye" without that host means an embedded extractor instead.

**L3 — 2026-11-14** — Dependency verified against Maven Central, not assumed: `io.github.junkfood02.youtubedl-android` publishes `library`, `ffmpeg` and `aria2c`, latest `0.18.1` (2025-11-16), packaging `aar`, POM declares GPL-3.0, upstream `yausername/youtubedl-android`, fork maintained by JunkFood02. `library-0.18.1.aar` is 59,213,110 bytes. `ffmpeg` and `aria2c` are deliberately not added: `-f bestaudio` produces a single audio file with no merging or re-encoding, so neither is required. `-f` preference and the `--ffmpeg-location` option that the library always injects are recorded in S6 and T3.
