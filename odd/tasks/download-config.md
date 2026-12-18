# MusicLea — Download configuration (yt2 parity)

Objective: bring the download pipeline to parity with the user's `yt2.bat` decisions, add the app-update system, and expose every control in Settings.
Branch: `feat/download-options` (last code commit `c62bff7`; pushed; release `v1.1` published) · Delivery: GitHub Releases only · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build: `.\gradlew.bat :app:assembleDebug` · Instrumented: `.\gradlew.bat :app:connectedDebugAndroidTest`

## Specs

**S1 — Visible formats.** The picker offers Opus and M4A only. The user chose "B" ("Opus y M4A (los nativos, sin recodificar)"). MP3, FLAC and WAV are not offered (5.1 B, 5.2 A). A stored MP3/FLAC value migrates to the default Opus.

**S2 — Quality ladder.** Profiles are `Auto`, `96`, `128`, `160`, `192`, in that order, with 192 as the maximum; the user wrote "deberia tener este orden, 92, 128, 160, y 192. que el ultimo vendria siendo el maximo" (92 read as 96, the existing medium tier). `Auto` and every target copy the source stream when the codec matches and never upscale: if the source ceiling is below the target, the source is kept and the app states it (4.2 A, 4.3 A).

**S3 — Quality on paste.** A setting decides whether, after the link resolves, the app lists the available audio streams (codec and declared bitrate) so the user picks one before downloading. The user asked "coloca en la configuracion si quiere que le pregunte cuando no mas coloque el link, en que calidad esta disponible para que comience la descarga" (4.1).

**S4 — No size estimate.** The pre-download size table is not shown (4.4 A).

**S5 — Duplicates.** A download is a duplicate when the YouTube video id matches OR the title and artist match; the user chose "C" for both criteria. The app asks before downloading again, and when the user confirms it asks once more: replace the existing file or keep both (3.3 C, 3.4 C). A Settings policy covers the automatic modes (10.1 c).

**S6 — Track number.** The track number tag is written when the source provides it and, for playlists, from `playlist_index`; the user wrote "B, para que siempre este presente en las playlist" (3.2 B).

**S7 — Playlists.** Playlist-shaped links download every entry, each published as its own row with its track number; a `watch?v=` link stays single even when it carries a `list` parameter. The user chose "B, quiero que tenga el numero de la pista asi como la de yt music" (8.3 B).

**S8 — Cover.** Embedded, cropped 1:1 (720x720 accepted, catalog covers out of scope). After the download the app verifies that the picture is embedded and warns when it is not (6.1 A, 6.2 A, 6.3 A).

**S9 — Junk tags.** `genre`, `synopsis`, `purl` and `comment` are removed from the published file; the user chose "B". Proven reachable with the Metadata postprocessor: `--ppa "Metadata+ffmpeg_o:-metadata genre= -metadata synopsis= -metadata purl= -metadata comment="` (7.1 B).

**S10 — Title cleanup.** The title tag is cleaned by default; the file name is not; both are Settings options. The user wrote "por defecto que limpie el tag, pero que tambien tenga una opcion en la configuracion" (7.2).

**S11 — Album and date.** Album and date keep the YouTube Music values, including the date, which the user wants for Poweramp categorization ("aqui si quiero que quede registrado la fecha en los meta data") (7.3).

**S12 — Folders.** Flat `Music/MusicLea/` by default, with Settings options for artist, artist/album and playlist. The user wrote "ok por defecto dejala plana, pero coloca una opcion en los ajustes que tenga las otras 3 opciones" (8.1).

**S13 — File name.** `Title - Artist.ext` by default, with the other patterns available as an option (8.2 A).

**S14 — Retry.** A failed attempt is retried once; if it fails again the staging is cleaned and the error is shown. The user wrote "que reintente una vez, y si no que limpie y muestre el error" (9.1).

**S15 — Settings surface.** Every control is exposed: format, quality, ask-on-paste, cover on/off and crop, duplicate policy, tag cleanup, title cleanup, folder layout and name pattern. The user chose "f y despues vamos probando con que nos quedamos" (10.1 f).

**S16 — App self-update.** Port the Dolita updater: check `https://api.github.com/repos/<owner>/<repo>/releases/latest`, compare semver with `BuildConfig.VERSION_NAME`, show an in-app notice with release notes and APK size, download only when the release publishes a SHA-256 digest, verify it, and hand the APK to the system installer. Settings exposes the check interval (daily, weekly, manual) and a manual check. The user wrote "quiero que copies el que se pueda actualizar directamente en la aplicacion igual que ella. con una notificacion dentro de la app" and linked `https://github.com/YourNelvi/Dolita`.

**S17 — QuickJS.** No app change: the bundled wrapper already injects `--js-runtimes quickjs:<nativeLibraryDir>/libqjs.so` on every request (verified in the 0.18.1 bytecode). The measurement asked for in 3.1 A is the one already recorded: identical format lists with node, deno and no runtime on the desktop, so there is nothing to toggle.

## Tasks

| ID | Spec | Route | Status |
| --- | --- | --- | --- |
| T1 | S1, S2, S15 - settings model, quality ladder and format list | inline | done (`65e4b7e`) |
| T2 | S3 - preview exposes available audio streams and the picker | inline | done (`65e4b7e`) |
| T3 | S5 - duplicate detection and the two-step prompt | inline | done (`a26008e`) |
| T4 | S9, S10, S11 - metadata cleanup and title cleaning flags | inline | done (`737c3ca`) |
| T5 | S8 - cover verification after download | inline | done (`5ca683e`) |
| T6 | S12, S13, S6 - folder layout, name pattern and track number | inline | done (`c7fac8a`) |
| T7 | S7 - playlist downloads | inline | done (`6468928`) |
| T8 | S14 - retry once | inline | done (`0ddf818`) |
| T9 | S16 - app self-update | inline | done (`061e6f5`, `bf8c024`, `497f1de`, `608418d`, `668abed`) - the check is off until the releases live somewhere public |
| T10 | S15 - Settings screen sections | inline | done (`8baf9c5`) |
| T11 | S1-S15 - device verification (announce before starting) | delegated | done (`2cfe1f1`) - 55 instrumented tests on M2101K6G |

## Log

**L1 - 2026-12-11** - User request verbatim: "ya esta listo el archivo .md para que comiences con todo y al final me digas para las pruebas cuando vayas a hacer lo de la parte final que me pusiste en notas libres me avisas por favor". The answers live in `formulario_configuracion.md` (untracked, never committed). All 29 fields answered; closed sections confirmed.

**L2 - 2026-12-11** - Technical findings before the first source write:
- `com.yausername.youtubedl_android.YoutubeDL` injects `--js-runtimes quickjs:<libqjs.so>` and `--ffmpeg-location <ffmpeg dir>` into every request (AAR bytecode, 0.18.1). QuickJS is already on; S17 records it.
- The yt-dlp Metadata postprocessor accepts `-metadata genre=` / `synopsis=` / `purl=` / `comment=` appended through `--ppa`; a desktop run produced a file with title, date, artist and album only, cover intact. This removes the need for mutagen or a Python tag step.
- ffmpeg cannot remux an Ogg/Opus attached picture (both copy and JPG give "Unsupported codec id in stream 1"), so a post-download ffmpeg rewrite is not a route. M4A remux works, but is unnecessary now.
- No FFmpeg/FFprobe execution API exists in the wrapper; the only reachable path is yt-dlp postprocessors. Cover verification therefore uses Android `MediaMetadataRetriever`.
- Dolita's updater: `UpdateChecker` (GitHub latest release, semver), `UpdatePreferences` (daily/weekly/manual), `ApkDownloader` (streaming SHA-256 verify, delete on mismatch), `ApkInstaller` (`FileProvider` + `canRequestPackageInstalls`), `UpdateDialog` (notes, size, progress), manifest `REQUEST_INSTALL_PACKAGES` and a `files-path updates/` provider. MusicLea already has OkHttp 5.5.1 in the catalog and `versionName = "1.0"`.
- Assumption recorded: 92 in 4.1 read as 96.
- Working tree: `documentacion_yt2.md`, `formulario_configuracion.md`, the session dump and the generated image stay untracked.

**L3 - 2026-12-14** - T1-T4 delivered, in four work-unit commits: `65e4b7e` (T1+T2: formats, quality ladder, preview stream picker), `a26008e` (T3: duplicate prompt), `737c3ca` (T4: tag cleanup). Verification: `:app:testDebugUnitTest` — 20 suites, 189 tests, 0 failures; `:app:compileDebugAndroidTestKotlin` builds.

- T2 route: the preview already called `getInfo`, so it reduces `info.formats` to audio-only `AudioStream` values; the pinned id rides on `DownloadOptions.sourceStreamId` for one attempt and is never persisted.
- T3 route: the attempt is held before its first byte, after `resolve`, so the question carries the real title and no staging file exists yet. `DownloadDao.completedMatching` is the duplicate query (id, or title plus null-safe artist); replace deletes the collection entry and the old row before writing the new one.
- T4 route: `--replace-in-metadata [WHEN:]FIELDS REGEX REPLACE` is what `yt-dlp --help` reports on 2026.10.26, and the real parser accepted the 4-token groups (a probe reached URL resolution with no nargs error). The noise list is the user's own `clean_title` regexes; bracket variants for `[Lyrics]`/`[Letra]` were added because `[Lyrics]` is common and the script only had parentheses. Artist decoration is applied to `artist`, `creator` and `uploader`, since which one reaches the tag depends on the source.
- T4 decision: `cleanTitle` (tag, default on) and `cleanFileName` (also the published name, default off) describe the form's b) and c); asking for the name implies the tag. The published name is cleaned in the repository, so the row keeps the source title and duplicate matching stays stable.

**L4 - 2026-12-14** - T5 and T6 delivered.

- T5 route (`5ca683e`): the engine embeds the picture itself, so the check opens the produced file with `MediaMetadataRetriever` before publishing. A missing picture is recorded as `warning` on the row (schema v4, `MIGRATION_3_4`) and shown in the finished line; the file still enters the collection. Verified: 20 suites, 193 tests.
- T6 route (`c7fac8a`): `PublishMetadata` now carries `fileName`, `folder` and `trackNumber`, so the provider writes what it is handed. `deliveryName`/`deliveryFolder` live in `domain/publish/Delivery.kt` and are tested without a device: three patterns, the padded index, the four layouts, missing levels collapsing to flat, and dot-only levels refused so a path cannot climb out of the collection.
- T6/S6 split: a single video reports no position, so the repository passes `trackNumber = null`; the publisher already writes `MediaStore.Audio.Media.TRACK` and the index pattern uses the number. T7 supplies it from the playlist entry, together with the embedded `track` tag through `--parse-metadata`.
- T6 decision: artist/album uses the app's own album value, because the source reports no album to the mapper. When `album` is missing the level collapses instead of naming a folder `Unknown`.
- T5/T6 verification: `:app:testDebugUnitTest` - 21 suites, 204 tests, 0 failures; `:app:compileDebugAndroidTestKotlin` builds. The instrumented publisher test gained a nested-folder case (not run on a device yet).

**L5 - 2026-12-14** - T7 delivered (playlist downloads).

- Route: `DownloadEngine.resolve` now answers `ResolvedLink` (`Track` or `Playlist`), so a caller learns what the link holds before any process starts. `preview` returns the same type and the Home preview card shows the playlist name and entry count; the per-stream picker is hidden for a playlist, because each entry has its own format list.
- Playlist reading: the wrapper's `VideoInfo` mapper has no `entries`/`playlist_index`/`track`, so a playlist page is listed with `--flat-playlist --print` and parsed line by line (`PlaylistReading.kt`). Fields are joined with `0x1F`, a character a title cannot hold; `NA` is read as unknown. An entry without an id is dropped (it could not be downloaded), one without a URL is rebuilt from its id, and a missing index falls back to its place in the list.
- Download flow: the row that held the playlist link is replaced — atomically, under `NonCancellable` — by one row per entry before the first byte is fetched, so the list shows the whole playlist at once. Entries then run one at a time in play order; an entry the user cancelled while it waited is skipped, an entry that fails is recorded as failed without stopping the rest. The pinned preview stream is not carried into entries (`sourceStreamId = null`).
- Delivery: each entry passes its `playlist_index` as `DownloadOptions.trackNumber` and the playlist name as `playlistTitle`, which reach the name pattern, the playlist folder layout and `MediaStore.Audio.Media.TRACK`.
- Embedded `track` tag: written with the metadata postprocessor (`-metadata track=N`) inside the same `--ppa` value the junk-tag cleanup already uses, so both changes travel in one ffmpeg call (`--parse-metadata` was the earlier plan; the postprocessor keeps a single write).
- Correction: the previous turn left `FakeDownloadEngine` with a broken primary constructor and one test engine still returning `ResolvedSource`; both were repaired.
- Verification: `:app:testDebugUnitTest` — 22 suites, 224 tests, 0 failures (new: `PlaylistReadingTest` 13, `OfflineDownloadRepositoryTest` 6 playlist cases); `:app:compileDebugAndroidTestKotlin` builds. Device test not run yet.

**L6 - 2026-12-14** - T8 delivered (retry once).

- Route: `downloadWithRetry` wraps the single `engine.download` call: one retry, same process id (the wrapper removes a finished process from its registry, so the id is free again and `cancel` still reaches the live process), same staging folder. A `CancellationException` is rethrown untouched, so the user's own cancel is never retried. The failed attempt's folder is deleted before the retry, so a half-written file cannot be mistaken for the produced one.
- When the retry also fails, its message is the one recorded on the row and the staging copy is already gone through the existing `finally`.
- Verified RED first: the two retry tests failed on the previous code (one attempt, row failed). GREEN after the wrapper: 22 suites, 228 tests, 0 failures.

**L7 - 2026-12-14** - T8 and T9 delivered.

- T8 (`0ddf818`): one retry, as described in L6. The commit holds the wrapper, the two retry tests and the fake engine's failure queue.
- T9 (`061e6f5` data, `bf8c024` UI) - app self-update, ported from the user's Dolita repo (`YourNelvi/Dolita`, local copy at `d52a51b`).
- Route: the port keeps Dolita's shape and changes what had to change. The release check is two steps: the releases page answers "which version is published?" with a redirect (no API quota), and only when that version is newer than the installed one is the API asked for the notes, the APK and the digest. The notice lives in the shell (`MusicLeaApp`), so it arrives wherever the user is; Settings owns the interval (daily, weekly, manual) and the manual check. A release the user sent away with "Later" is remembered for that version only.
- No dependency was added: MusicLea has no direct OkHttp dependency (Coil brings 4.12.0 transitively while the catalog pins 5.5.1), so the port uses `HttpURLConnection` and changes nothing in the APK. The JSON reader is Android's own `org.json`, and the digest is normalized to its hex payload before it leaves the parser, so a digest in another format can never enable a download.
- Risk: item 2 (security: the app installs a downloaded APK, so the SHA-256 verification is the guard against unverified code). The download hashes the bytes it writes, deletes the file on a mismatch, and only then hands it to the installer through a `FileProvider` URI (`REQUEST_INSTALL_PACKAGES` + `res/xml/update_paths.xml`).
- Verification: `:app:testDebugUnitTest` - 25 suites, 260 tests, 0 failures (new: `UpdateCheckerTest` 13, `ApkDownloaderTest` 8, `UpdateViewModelTest` 9); `:app:compileDebugAndroidTestKotlin` and `:app:assembleDebug` build. The release payload parser is tested by `ReleaseParsingTest`, an instrumented test: `org.json` is a stub on the JVM, so that one case waits for the device phase.
- Native assessment of the updater range: `risk: high` (escalated item 2), `review_due: true`. The independent verifier ran over the same range before the review and found one blocker (see L9), which `497f1de` fixes. The T10 slice alone (`bf8c024..8baf9c5`) assesses `medium` / `under_budget`, so it does not need its own review.

**L8 - 2026-12-14** - T10 delivered (every download choice in Settings).

- Route: `DownloadSettingsPanel` replaces the old two-control chooser in the Settings "Downloads" section. It shows format, quality, ask-on-paste, cover on/off, cover crop, the catalog tag cleanup, the title cleanup, the file-name cleanup, the duplicate policy, the folder layout and the name pattern — every control S15 names, each with the sentence that says what it does.
- The eleven callbacks travel as one `DownloadSettingsActions` object, so the screen keeps a readable signature and every control has to say what it changes. The port (`DownloadSettings`) grew one setter per choice, and the ViewModel one `on*` method per setter, so the stored value and the shown value can never disagree.
- The crop switch is disabled while the cover is off: cropping is part of embedding, so with the cover off there is nothing to crop.
- Verified RED first: the new test failed to compile against the old view model (the nine `on*` methods did not exist). GREEN after the change: 25 suites, 261 tests, 0 failures (the new `every download choice is stored and shown` case in `SettingsViewModelTest`).
- Risk: none. The change adds no contract others consume: the options were already stored and read, and only the surface that edits them grew.
- The device phase (T11) waits for the phone: `adb devices -l` reports no attached device, so it runs as soon as one is connected.

**L9 - 2026-12-14** - The independent verifier ran over the T9 range (`0ddf818..bf8c024`) and returned one blocker: the version comparison dropped the prerelease identifiers, so `1.2.0-beta.2` was not newer than `1.2.0-beta.1` and S16's "compare with semver" was not met. Fixed in `497f1de` with the full SemVer precedence (a release sits above the prerelease that leads to it, a numeric identifier compares as a number and below a word, the longer identifier list wins), and the verifier's probe is now a committed test (`SemverPrereleaseTest`, 3 cases). Verified: 26 suites, 264 tests, 0 failures.

The same verifier could not confirm the GitHub path: `YourNelvi/MusicLea` is private, so the anonymous calls answer 404. The updater sends no credentials, so it can only read a public repository - `YourNelvi/Dolita`, the app this one was copied from, is public, which is why the same code works there. With the private repository the check would always answer "There are no published releases yet." Where the published releases live is the user's decision, so the updater stays as it is until then.

**L10 - 2026-12-14** - The update check has a switch now, and it is off until the user turns it on (`608418d`).

- Why: the user chose to keep the feature and test the rest first. The check reads GitHub without a token, so it can only see a public repository, and this one is private. The URL constants stay where they are until the releases live somewhere the app can read; the switch is what keeps a check that could only fail out of the way.
- The rule is in the data layer (`shouldCheckForUpdate` takes the switch as its first word), so a disabled app asks nothing: not on launch, not by hand. The view model refuses the same way, so the screen does not even show the spinner.
- Turning the switch on looks for a release right away. Turning it off takes the notice away without recording a dismissal: the user did not send the release away, they turned the whole thing off.
- Settings shows the switch in the "App updates" section; the interval and the "Check now" button are greyed out while it is off.
- Verified RED first: the tests did not compile against the old code (the rule had no switch, the view model had no `onEnabledChange`). GREEN after the change: 26 suites, 268 tests, 0 failures (new: `a disabled update check never reaches the network`, `a disabled update check does not reach the network`, `turning the update check on looks for a release right away`, `turning the update check off hides the notice and remembers nothing`). `:app:compileDebugAndroidTestKotlin` and `:app:assembleDebug` build.
- Risk: none. The switch lives in the app's own preferences and is read by the app's own screens.

**L11 - 2026-12-15** - Native review of the updater range (`0ddf818..HEAD`, 25 files, 3042 lines): four lenses, a refuter and one bounded correction (`668abed`, 106 of the 200 correction lines).

- The refuter corroborated four severe findings: a cancelled download kept the socket open until the read timeout because the disconnect ran at job completion; turning the switch off left an in-flight check running and a late answer could reopen the notice; sending the notice away left a download running that could still open the installer; and both release endpoints point at the private repository.
- `668abed` fixes the first three: the check job is tracked, cancelled with the switch, and a cancelled check rethrows `CancellationException` instead of reporting a failure; `onDismiss`, `onCancelDownload` and the switch call `stopDownload()`, which cancels the job and deletes a Ready file; the download success path rechecks the notice before installing; the downloader disconnects with `invokeOnCompletion(onCancelling = true, invokeImmediately = true)` (opt-in to `InternalCoroutinesApi`). RED first (new tests did not compile), GREEN: 26 suites, 270 tests, 0 failures.
- The fourth finding (`R3-private-release-target`) is the user's decision: "lo de los repositorios lo puedes dejar para despues". The targeted validator kept the lineage stopped because that critical finding is unmet; the three corrected findings and the regression check passed. A new review transaction needs the public release source decision.
- Risk: none. The correction only touches the update notice's own coroutines and its tests.

**L12 - 2026-12-15** - Device phase (T11) on the M2101K6G (c3228f2a): `:app:connectedDebugAndroidTest` ran 55 tests over 11 classes with 0 failures, including the two real downloads (Opus and M4A), `ReleaseParsingTest`, the publisher and the settings store.

- Two failures showed up on the first run. `DatabaseMigrationTest` expected the `warning` column before `createdAt`, but version 3 to 4 appends it, so the upgrade path puts it last: fixed the expectation in `2cfe1f1` (test only). `GlassDockTest` failed once with `No compose hierarchies found` while the device was busy after the real downloads; it passed alone and in the full rerun.
- Risk: none. Test expectation and device run, no source change.

**L13 - 2026-12-15** - The repository is public and the updater was tested with a real release on the M2101K6G.

- `chore(release): bump version to 1.1` (`c62bff7`): `versionCode` 2, `versionName` 1.1. Branch `feat/download-options` and tag `v1.1` pushed; `gh release create v1.1` published `MusicLea-1.1.apk` (debug build, 136,373,688 bytes, content type `application/vnd.android.package-archive`, asset digest `sha256:a951bcb3069e34c679289696ce0ad175936005b071bb7a5642bd9067dbc72c78`). No signing material is configured (`MUSICLEA_STORE_*` absent), so the asset is the debug APK the installed 1.0 app can install over.
- Endpoints from the outside: `/releases/latest` answers 302 to `/releases/tag/v1.1`; the API answers `tag_name: v1.1`, body, size, digest and download URL.
- Device flow: with the phone on a VPN (`146.70.147.99`) the API answered 403 rate limit and the app showed "GitHub is rate limiting the requests. Try again later."; with the VPN off, turning the switch on showed the "Update available" dialog (MusicLea 1.1, installed 1.0, 136,4 MB, notes, Later / View release / Download), Download showed progress, the installer opened ("Installed version: 1.0 / To be installed: 1.1") and after Actualizar the package reports `versionCode=2`, `versionName=1.1`.
- The two-step check works as designed: redirect first (no API quota), API only when the published version is newer. Settings still carries the off-state copy that mentions the repository being private; it was left untouched.
- Risk: none for the release test (a test release was published as the user asked); the version bump is a 2-line change.
