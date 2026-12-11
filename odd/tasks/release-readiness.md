# MusicLea — Release readiness

Objective: make the app lawful to ship and able to keep working after the sources it depends on move on.
Branch: `main` · Delivery: GitHub Releases only (no Play Store) · License: GPL-3.0 · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build check: `.\gradlew.bat :app:assembleDebug` · Release check: `.\gradlew.bat :app:assembleRelease`

## Specs

**S1 — License in the app.** GPL-3.0 obliges the application itself to carry the license, not only the repository. Settings shows MusicLea's license as GPL-3.0, yt-dlp's as Unlicense and youtubedl-android's as GPL-3.0, and each entry opens the full text of that license inside the app. The GPL-3.0 text ships as `res/raw/gpl_3_0.txt` and the Unlicense text as `res/raw/unlicense.txt`, both byte-identical to the upstream texts.

**S2 — Product reference disclosure.** `README.md` states that Mornye and Seal were product references and that no code from either project is used. The disclosure is optional under the licenses, but it is the difference between a project that looks honest and one that looks like it took something.

**S3 — Engine version.** Settings shows the version of the download engine in use. Before any update the engine reports no version, and the screen says the bundled version is in use.

**S4 — Engine update.** Settings offers an action that updates the download engine to the latest stable yt-dlp release, and reports one of three outcomes: updated, already current, or failed with the reason. The update runs off the main thread. The engine is initialized before the update, because the runtime refuses to update before it starts. A failed update leaves the bundled engine working.

**S5 — Update does not break the build.** The release build stays green and the release APK keeps the classes the engine needs: `VideoInfo`, `ObjectMapper`, `BeanDeserializer` and the `VideoInfo` getters, because Jackson reads the metadata through them by name.

**S6 — Signing.** The release build reads its signing material from `local.properties` or the environment, never from the repository. Without that material the release build still succeeds and produces an unsigned APK. No keystore is committed.

## Tasks

| ID | Spec | Route | Status | Evidence |
|----|------|-------|--------|----------|
| T1 | S1–S2 — license texts, Settings notices, README disclosure | inline | done | — |
| T2 | S3–S4 — engine version and update, Settings action | inline | done | — |
| T3 | S5 — release build and APK inspection | inline | done | `app-release-unsigned.apk` 100.3 MB, all probes present (2026-12-04) |
| T4 | S6 — signing configuration | inline | done | — |

Route note: every task runs inline. The tasks touch different files, but T2 depends on the engine port that T1 does not change, and T3 verifies the build that both produce, so they run one after another rather than as parallel writers.

## Log

**L1 — 2026-11-15** — User request, verbatim: "ok entonces hazlo", answering the P0 list: the license notice in the app, the yt-dlp update path, the release build rules and the signing configuration.

**L2 — 2026-11-15** — The release build was verified before anything was changed, because a broken release is the failure nobody sees until a user installs it. `:app:assembleRelease` finished green in 3m 12s with no R8 warnings, producing `app-release-unsigned.apk` at 35.2 MB. The APK was unpacked and its dex inspected by string: `com/yausername/youtubedl_android/mapper/VideoInfo`, `com/fasterxml/jackson/databind/ObjectMapper`, `com/fasterxml/jackson/databind/deser/BeanDeserializer` and `com/musiclea/app/data/engine/YtDlpDownloadEngine` are all present, and so are `getTitle`, `getUploader`, `getThumbnail`, `getDuration`, `getFulltitle`, `getDisplayId`, `upload_date` and `extractor_key`. Jackson reads the metadata through those getters by name, so the release build keeps working. The reason is the `packageScope` of the release optimization, which leaves `com.yausername` and `com.fasterxml` untouched. The same probes on the debug APK match.

**L3 — 2026-11-15** — The updater in the shipped 0.18.1 sources was read rather than guessed: `YoutubeDL.updateYoutubeDL` calls `assertInit()` first, so the engine must be running before it can update, and it reads the latest release from `https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest`, which is an unauthenticated GitHub API call and therefore rate limited. The version is kept in shared preferences and is empty until the first update, which is why S3 defines the bundled version as its own case.

**L4 - 2026-11-15** - T1 and T2 delivered. The GPL-3.0 text ships as `res/raw/gpl_3_0.txt` and is byte-identical to the repository `LICENSE` (674 lines, copied rather than retyped); the Unlicense text ships as `res/raw/unlicense.txt` and came from the yt-dlp repository. Settings shows three licenses - MusicLea (GPL-3.0), yt-dlp (Unlicense) and youtubedl-android (GPL-3.0) - and each opens its full text inside the app. `README.md` gained a "Product reference" section that states Mornye and Seal were read as products and that no code from either project is used, and explains that neither license reaches the project because neither code was copied. The engine port gained `version()` and `update()`, the adapter implements them against `YoutubeDL.version` and `YoutubeDL.updateYoutubeDL`, and Settings gained the engine version with an update action that reports one of three outcomes.

**L5 - 2026-11-15** - Two defects were found by the tests while writing T2. The guard that keeps a second update from starting was raised inside the launched coroutine, so two taps in a row could both start an update; it is now raised before the launch, and the test proves it with an update that is held open. The screen state was also read with `.value` in the tests, which never sees anything because the state only flows while something watches it; the tests now collect the flow.

**L6 - 2026-11-15** - Evidence: `:app:testDebugUnitTest` green with 55 tests and 0 failures, `:app:assembleDebug` and `:app:assembleDebugAndroidTest` green with zero compiler warnings. The signing configuration reads `MUSICLEA_STORE_FILE`, `MUSICLEA_STORE_PASSWORD`, `MUSICLEA_KEY_ALIAS` and `MUSICLEA_KEY_PASSWORD` from `local.properties` or the environment; with none of them present the release build still succeeds and produces an unsigned APK, and no keystore is committed.

**L7 - 2026-12-04** - T3 delivered after the download-recovery and cancel work: `:app:assembleRelease` green in 3m 16s, producing `app-release-unsigned.apk` at 100.3 MB. The APK was unpacked and its single `classes.dex` searched by byte for the classes and getters Jackson and youtubedl-android read by name: `com/yausername/youtubedl_android/mapper/VideoInfo`, `com/fasterxml/jackson/databind/ObjectMapper`, `com/fasterxml/jackson/databind/deser/BeanDeserializer`, `getTitle`, `getUploader`, `getThumbnail`, `getDuration`, `getFulltitle`, `getDisplayId`, `upload_date` and `extractor_key` are all present.

**L8 - 2026-12-10** - Android Lint is clean of errors and down to the warnings that are not defects: 0 errors, 16 warnings. The dead template palette, the KTX equivalents for `SharedPreferences.edit` and `Uri.parse`, the raw-resource read through `LocalResources`, and the activity label repeated on top of the application label are gone in `c062cb2`. What is left, with the reason each is left alone for now: 14 dependency-update advisories in `gradle/libs.versions.toml` (AGP 9.5.3, Compose BOM 2026.12.00, lifecycle 2.11.1, Kotlin 2.5.0, coil 3.7.0, serialization 1.13.0, coroutines 1.11.0, mockk 1.14.13) that are a planned upgrade, not a cleanup, because this project pins Kotlin 2.2.10 to match AGP's bundled Kotlin and KSP; `InlinedApi` on `MediaPermissions.kt:19`, which is the API 33 constant read behind an `sdkInt` comparison - the code is correct, so it carries `@SuppressLint("InlinedApi")` with that reason instead of a code change; and `ObsoleteSdkInt` on `mipmap-anydpi-v26`, whose rename to `mipmap-anydpi` was attempted and reverted because AAPT then failed to find `mipmap/ic_launcher`, so the cosmetic warning stays rather than a broken resource table. After the suppression lint reports 0 errors and 15 warnings.

**L9 - 2026-12-10** - The latest code change (`b6350f7`, plus the follow-up fixes the review left) keeps lint exactly where L8 left it: 0 errors, 15 warnings, checked again after the branch changes. The native review of `c20d3f4..b6350f7` was granted, approved and acknowledged with no blocker, and its non-blocking findings were closed in code and tests; see `download-engine.md` L20 and `hifi-glass-redesign.md` L11. `:app:lintDebug` green, JVM 19 suites / 162 tests / 0 failures / 0 skipped, `:app:compileDebugAndroidTestKotlin` green.

**L10 - 2026-12-11** - The instrumented suite ran on the M2101K6G: 43 tests, 1 failure, 0 errors, 0 skipped. The failure was a stale expectation in `MediaStorePublisherInstrumentedTest`, not a product defect (`expected:<Publisher Test[].m4a> but was:<Publisher Test[ - MusicLea].m4a>`); after correcting it, the publisher, Home and real-download classes ran 19/19 green. Two real downloads with the user's own link published to MediaStore, so this check now covers the engine's network path and the media handoff, not only the JVM. The device dropped off adb again before the Settings sweep, so that visual read remains open; see `hifi-glass-redesign.md` L12 and `download-engine.md` L21.

**L11 - 2026-12-11** - The credential path ran in the real app, not only in the harness: the user imported the jar through the picker (697 cookies) and the same link then resolved and downloaded without a scratch cookie store. The published file was inspected off the device: Opus 48 kHz stereo, 173 kbps overall including the cover, 188.18 s, cover 720x720 square, name `Title - Artist.ext`, staging empty. The catalog enrichment stays out by the user's decision, so the file keeps `genre=Music` and the YouTube synopsis; see `download-engine.md` L23.
