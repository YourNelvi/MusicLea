# MusicLea — Download engine

Objective: make MusicLea actually download audio through an embedded yt-dlp runtime and publish every file to the shared music collection, so a dedicated player can read it.
Branch: `main` · Delivery: GitHub Releases only (no Play Store) · License: GPL-3.0 · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build check: `.\gradlew.bat :app:assembleDebug` · Instrumented: `.\gradlew.bat :app:connectedDebugAndroidTest`

## Specs

**S1 — License and attribution.** The project is GPL-3.0. The repository root holds the verbatim GPL-3.0 text in `LICENSE`. `README.md` states the license and credits the bundled runtime: yt-dlp (Unlicense) executed through `io.github.junkfood02.youtubedl-android` 0.18.1 (GPL-3.0), a fork of `yausername/youtubedl-android` maintained by JunkFood02. Settings shows the license and the same attribution.

**S2 — Network permission.** `AndroidManifest.xml` declares `android.permission.INTERNET`.

**S3 — Engine packaging.** The build depends on `io.github.junkfood02.youtubedl-android:library:0.18.1` from Maven Central. Native libraries are extracted at install (`useLegacyPackaging = true`), and ABI filters keep `arm64-v8a` and `armeabi-v7a`. `:app:assembleDebug` stays green.

**S4 — Initialization.** The embedded runtime initializes exactly once per process, off the main thread. A failed initialization is reported as a state the UI can show; it must not crash the process.

**S5 — Resolution.** Given a URL, the engine returns the source id, title, uploader used as artist, duration in milliseconds, and thumbnail URL, or a typed failure. No file is written during resolution.

**S6 - Download.** Given a URL and a destination directory, the engine writes exactly one audio file into app-private storage, reports progress in `0f..1f`, and returns the absolute path and extension. The format preference is `m4a`, then `mp3`, then any audio-only stream. No video stream is downloaded and no re-encoding is required. The artwork is embedded in every container: the Python runtime ships mutagen, which writes the Ogg Opus picture tag, so the cover travels inside the file for Opus, M4A, MP3 and FLAC instead of being fetched later.

**S7 — Publication.** A finished file is copied into the shared collection `Music/MusicLea` through `MediaStore.Audio.Media`, tagged with title, artist, album and duration, and its `content://` URI is returned. The app-private copy is deleted only after the MediaStore row exists. A publication failure leaves the app-private file in place.

**S8 — Persistence.** A `downloads` table records every attempt: source URL, source id, title, artist, duration, thumbnail, state, bytes written, destination URI and error message. State transitions are `queued → running → completed | failed`. The database is at version 3: `MIGRATION_1_2` adds the `downloads` table and leaves the existing `tracks` rows untouched; `MIGRATION_2_3` adds the nullable `albumId` column to `tracks`, which starts empty and is filled by the next scan. `bytesWritten` holds the size of the finished file; the progress of a running download is not persisted, because progress only means something while the download is alive.

**S9 — Home.** Home shows a URL field and a Download action. The screen shows resolving, running with a numeric percentage, completed with the title, and failed with the recorded error text. Submitting the same URL again while it is running is ignored.

**S10 — Downloads.** The Downloads tab lists recorded downloads newest first, showing state and title. Tapping a completed entry opens the published `content://` URI in the user's own player through `ACTION_VIEW`; MusicLea never plays audio itself.

**S11 — Checks.** JVM tests cover the download state machine, the entity-to-domain mapping and the resolution mapping against a fake engine. An instrumented test opens version 2 of the database and proves the migration kept the `tracks` rows. Device verification confirms one real download from a real URL, the file visible to the system media scanner, and a clean `adb logcat -b crash`.

**S12 — Recovery and cancel.** A download belongs to the process that runs it. On app start, every row left `QUEUED` or `RUNNING` by a previous process is marked `FAILED` with "The app closed before the download finished", and its URL stops counting as active, so the same link can be requested again. `cancel` stops the coroutine and tells the engine to stop its process; it records `FAILED` with "Cancelled" even when the job was cancelled before it ran, and leaves a finished attempt untouched. The Home status card and the Downloads list offer a cancel action while an attempt is `QUEUED` or `RUNNING`. Checks: `OfflineDownloadRepositoryTest` covers recovery, the released URL lock, cancellation before the job runs and while it runs; `DownloadsScreenTest` covers the cancel action.

Out of scope, stated so nobody adds it: playback, playlists, favorite lists, a JS extension host, and any bundled provider registry.

## Tasks

| ID | Spec | Route | Status | Evidence |
|----|------|-------|--------|----------|
| T1 | S1–S3 — license, network, engine dependency, packaging | inline | done | `d85b63a` |
| T2 | S8 — `downloads` entity, DAO, database v2 and migration test | inline | done | `30ea7df` |
| T3 | S4–S6 — engine port, yt-dlp adapter, fake and JVM tests | inline | done | `ea1cf57` |
| T4 | S7 — MediaStore publisher and instrumented test | inline | done | `4497c61` |
| T5 | S9 — download repository state machine and Home UI | inline | done | `b200397` |
| T6 | S10 — Downloads list and open-in-player handoff | inline | done | `bbfd0d5` |
| T7 | S11 — device verification and closure | inline | done | `fdc539c` · L12 |
| T8 | S12 — startup recovery, real cancel and the cancel action | inline | done | `fdc539c` · L9 |

Route note: every task runs inline. No writer delegation reason holds — one module, one understood change at a time, no parallel independent units, parent context below the backstop. T3 and T4 touch different files, but T4 depends on T3's output type, so they are not independent and must not run as parallel writers.

## Log

**L1 — 2026-11-14** — User request, verbatim: "quiero que descargue musica asi como mornye"

**L2 — 2026-11-14** — Engine decision, user answer verbatim: "Extractor embebido (GPL-3.0) (Recommended)". Consequence accepted: the whole application becomes GPL-3.0 and cannot be closed later, in exchange for working downloads within days instead of a multi-month extension host. Verified before coding: Mornye's core ships no sources; it runs third-party JavaScript in an embedded QuickJS VM (`rust_backend/crates/extensions/`, `rquickjs`), so "like Mornye" without that host means an embedded extractor instead.

**L3 — 2026-11-14** — Dependency verified against Maven Central, not assumed: `io.github.junkfood02.youtubedl-android` publishes `library`, `ffmpeg` and `aria2c`, latest `0.18.1` (2025-11-16), packaging `aar`, POM declares GPL-3.0, upstream `yausername/youtubedl-android`, fork maintained by JunkFood02. `library-0.18.1.aar` is 59,213,110 bytes. `ffmpeg` and `aria2c` are deliberately not added: `-f bestaudio` produces a single audio file with no merging or re-encoding, so neither is required. `-f` preference and the `--ffmpeg-location` option that the library always injects are recorded in S6 and T3.

**L4 — 2026-11-14** — The shipped sources of 0.18.1 were read, not guessed: the wrapper injects `--js-runtimes quickjs:<nativeLibraryDir>/libqjs.so` on every call, so yt-dlp gets a JavaScript engine from the same AAR and no runtime has to be installed on the device. The AAR also carries `libpython.so` and `libpython.zip.so` per ABI, which is why the build extracts native libraries at install time and why the debug APK is 64.2 MB with two ABIs. `VideoInfo` exposes `id`, `title`, `fulltitle`, `duration`, `thumbnail` and `uploader`; the progress callback reports a percentage between 0 and 100 and `-1` before the first progress line.

**L5 — 2026-11-14** — Work delivered across six commits: `d85b63a` license and engine dependency, `30ea7df` the downloads table and the migration, `ea1cf57` the engine port and the yt-dlp adapter, `4497c61` the publisher, `b200397` the repository and Home, `bbfd0d5` the Downloads tab and the handoff to the player's own app. Evidence: `:app:testDebugUnitTest` green with 50 tests and 0 failures — `OfflineDownloadRepositoryTest` 8, `YtDlpDownloadEngineTest` 9, `MediaStorePublisherTest` 6, `MediaRowMapperTest` 10, `OfflineLibraryRepositoryTest` 7, `MediaPermissionsTest` 2, `LibraryViewModelTest` 5, `MusicLeaDestinationTest` 3; `:app:assembleDebug` and `:app:assembleDebugAndroidTest` green with zero compiler warnings.

**L6 — 2026-11-14** — The provider chain cards that stood on Home were removed. They described a metadata, lyrics and audio chain that this design does not build: the embedded engine replaces the chain, and lyrics are out of scope.

**L7 — 2026-11-14** — RDD assessment of the slice (`42b0d30..HEAD`, committed-only): risk `medium` (`executable_change`), 41 changed paths, 2,723 changed lines, `review_due: false` with reason `under_budget`. No native review started; the slice stays pending until a later commit reaches the budget.

**L8 — 2026-11-14** — T7 is blocked on hardware, not on code: `adb devices` lists no device, so the instrumented migration test, the publisher test and one real download could not be run yet. Everything that does not need a device is green.

**L9 — 2026-12-04** — Download robustness delivered: a startup recovery marks rows a previous process left `QUEUED`/`RUNNING` as `FAILED` with "The app closed before the download finished", which also releases the one-at-a-time guard on their links; `cancel` is wired from the Downloads list and the Home card, cancels the running job, tells the engine to stop the process, and records "Cancelled"; a cancellation that races the launch is closed by the cancel path itself. Evidence: four new `OfflineDownloadRepositoryTest` cases observed RED first and then green (13/13), full `:app:testDebugUnitTest` 13 suites / 92 tests / 0 failures, and `:app:compileDebugAndroidTestKotlin` green with the new `runningDownloadOffersCancel` Compose test. T7 stays pending until a device runs the instrumented suite.

**L10 — 2026-12-04** — First device run (M2101K6G, API 37) executed 13 of 20 instrumented tests: migration (3), TrackDao (4), MediaStore publisher (2) and the example test were green, and three problems surfaced. (1) The Compose tests died before their bodies because the coroutines workaround replaced a private `static final` field and Android 17 refuses that write. With only the Android pre-handler declared, the library's `Sequence.toList()` returns an immutable one-element list, so the fix gives the debug APK a second declared handler (`app/src/debug`) and the workaround appends the test collector to the resulting `ArrayList` in place. (2) The real-download test met the source's bot check, an authentication demand no engine change can satisfy; it now skips with that exact reason only for documented source refusals and still fails on every other engine error. (3) A second run was interrupted after 3 tests because the device disconnected, so no green full-suite evidence exists yet. T7 remains pending that run.

**L11 — 2026-12-04** — User instruction, verbatim: "hazlo segun el orden y luego arreglas" and "arregla lo que veas, mietras vuelvo con el celular". This authorized the robustness work in L9-L10 and its specification as S12. RDD assessment of the current worktree candidate: risk `medium` (`executable_change`), 17 changed paths, 368 changed lines, `review_due: false` with reason `under_budget`; the untracked debug handler is declared as part of the candidate. The JVM suite was rerun after the workaround change: 13 suites / 92 tests / 0 failures / 0 skipped. Device evidence remains pending on T7.

**L12 — 2026-12-07** — T7 closed with the whole instrumented suite green on the M2101K6G (API 37, device `c3228f2a`), read from `app/build/outputs/androidTest-results/connected/debug/TEST-M2101K6G - 17.xml` and not from the Gradle line: 23 tests, 0 failures, 0 errors, 0 skipped. `RealDownloadDeviceTest.downloadsOneRealTrackAndPublishesIt` ran for 71.775 s with no skip, so a real track was resolved, downloaded, published to `MediaStore.Audio.Media` and its private copy removed; the source did not answer the bot check on this network this time. `DownloadsScreenTest` 9/9 and `LibraryArtRenderingTest` 3/3 executed their bodies, which confirms the `app/src/debug` exception-handler workaround holds on Android 17; `DatabaseMigrationTest` 3/3, `TrackDaoTest` 4/4 and `MediaStorePublisherInstrumentedTest` 2/2 also green. Operational note: `connectedDebugAndroidTest` uninstalls both APKs when it finishes, so the app visibly opens and closes once per test while the run lasts and disappears afterwards; that is the runner, not a crash, and the crash buffer stayed empty.

**L13 — 2026-12-07** — The default download lost its cover art for no reason. `AudioPlan` asked for `--embed-thumbnail` on M4A, MP3 and FLAC but not on Opus, with the comment "Ogg Opus carries artwork in a tag the engine cannot write without an extra library". The premise was false: the APK ships the Python runtime and, inside `lib/arm64-v8a/libpython.zip.so`, `usr/lib/python3.12/site-packages/mutagen/oggopus.py` and `mutagen/flac.py` are present, and yt-dlp's `EmbedThumbnailPP` writes `METADATA_BLOCK_PICTURE` through mutagen for `ogg`, `opus` and `flac`. Since Opus is the default format, every download without an explicit choice landed without a cover. Fixed with the test first: `AudioPlanTest` asserted the cover on Opus, observed RED, then `AudioPlan.embedsCoverArt` became true for OPUS and the suite went green (17 suites / 117 tests / 0 failures). `RealDownloadDeviceTest` now also reads the produced file and asserts the `METADATA_BLOCK_PICTURE` key is in the container header, so a future change that drops the artwork fails on a real download: on the M2101K6G the whole suite ran 23 tests, 0 failures, 0 skipped, with the real download green.

**L14 - 2026-12-08** - Correction to L3, which still reads as if ffmpeg were absent: "`ffmpeg` and `aria2c` are deliberately not added". That was true when `-f bestaudio` was the only plan, and it stopped being true when the format options landed. `YtDlpDownloadEngine` imports `com.yausername.ffmpeg.FFmpeg` and `audioPlan` requests conversion for MP3 and FLAC, which cannot happen without the ffmpeg binary; only Opus and M4A keep the source stream. Read L3 as the record of that decision at that date, not as the current dependency set.
