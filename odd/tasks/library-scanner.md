# MusicLea — Library Scanner

Objective: make the Library tab show the music that actually exists on the device, imported from MediaStore into Room, with an explicit permission flow.
Branch: `main` · Delivery: GitHub Releases only (no Play Store) · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build check: `.\gradlew.bat :app:assembleDebug`

## Specs

**S1 — Permissions.** The manifest declares `READ_MEDIA_AUDIO` and `READ_EXTERNAL_STORAGE` with `android:maxSdkVersion="32"`. The Library tab requests `READ_MEDIA_AUDIO` on API 33+ and `READ_EXTERNAL_STORAGE` on API 31–32, picked by a pure function that takes the API level. Denial is not a dead end: the screen shows why the library is empty and offers a button that opens the app's system settings page.

**S2 — Scan.** A scanner reads `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`, keeps only rows where `IS_MUSIC != 0`, and maps `_ID`, `TITLE`, `ARTIST`, `ALBUM` and `DURATION` into the library. A null or blank title becomes `"Unknown title"`; a null, blank or `<unknown>` artist becomes `"Unknown artist"`; a null, blank or `<unknown>` album becomes `null`. The stored URI is `content://media/external/audio/media/<id>`, and a negative duration is stored as `0`.

**S3 — Snapshot.** Importing replaces the stored library in a single transaction. Scanning an unchanged device leaves the same rows; a track deleted from the device disappears from the library; no row is duplicated.

**S4 — Ordering.** The library is always presented ordered by title, case-insensitively, and that order is produced by the SQL query, not by the caller. Pinned by a DAO test.

**S5 — UI states.** The Library tab renders exactly one of: permission required, scanning, empty library, populated list with a track count, or scan error. A refresh action re-runs the scan on demand.

**S6 — Tests.** Pure mapping, permission resolution, snapshot semantics and the SQL ordering are each covered by a test that fails if the contract breaks.

**S7 — Health.** `:app:assembleDebug` and `:app:testDebugUnitTest` are green with zero compiler warnings, and the Room schema change is exported.

## Assumptions

- No network provider is introduced in this phase. The three provider chains stay out of scope until there are real providers to order; building the ordering machinery against zero implementations would be untested abstraction.
- MediaStore is the single source of truth for the local library. Arbitrary folder scanning is not in scope.

## Tasks

| ID | Spec | Route | Status | Commit |
|----|------|-------|--------|--------|
| T1 | S1 — permission resolution + manifest | inline | done | `5e8699f` |
| T2 | S2 — scanned-track mapping | inline | done | `5e8699f` |
| T3 | S3, S4 — DAO snapshot + scanner + repository | inline | done | `5e8699f` |
| T4 | S5 — ViewModel and Library screen states | inline | done | `d9b7a58` |
| T5 | S4, S6 — DAO contract test | inline | done | `d06bdbe` + device run |
| T6 | S7 — build, tests and schema evidence | inline | done | `d9b7a58` |

Route note: every task runs inline. The units are dependent (the screen consumes the chain the DAO defines), so no parallel-writer reason holds, and each unit is well under the size where a writer would pay for its own startup.

## Log

**L1 — 2026-11-14** — User request, verbatim: "de todas maneras esat el celular conectado"

**L2 — 2026-11-14** — Device still unreachable: Windows enumerates no Android USB device at all, and `adb devices` is empty after a daemon restart. Not a build problem; pending cable, USB mode or USB-debugging state on the phone.

**L3 — 2026-11-14** — Phase scope decision. The recorded next step was the provider-chain engine with priority, capabilities, fallback and circuit breaker. That was withdrawn for this phase: the engine would ship with zero providers, so every behaviour in it would be exercised by fakes alone, while the Library tab keeps showing a permanent empty state. The scanner is the prerequisite that makes the app real and closes the carried gap L14, where the DAO `ORDER BY` was never exercised by a test.

**L4 — 2026-11-14** — T2 observed RED then GREEN, as required for new behaviour: the mapper was written in its naive form first, its test ran, and 5 of 7 cases failed on the normalization rules (unknown title, unknown artist, the literal `<unknown>`, blank album, negative duration). After adding the normalization the same 7 cases passed.

**L5 — 2026-11-14** — T4 correction during development: two ViewModel tests asserted on `uiState.value` and failed with `expected:<Denied> but was:<Unknown>`, because `stateIn(WhileSubscribed)` does not start its upstream until a real subscriber attaches. The assertions now observe the flow with `first { … }`, which is also closer to how the screen consumes the state.

**L6 — 2026-11-14** — T6 evidence: `:app:assembleDebug`, `:app:testDebugUnitTest` and `:app:assembleDebugAndroidTest` green together, zero compiler warnings, `app-debug-androidTest.apk` produced. Real test counts from the XML reports: `MediaRowMapperTest` 7, `OfflineLibraryRepositoryTest` 6, `MediaPermissionsTest` 2, `LibraryViewModelTest` 4, `MusicLeaDestinationTest` 3 — 22 tests, 0 failures, 0 errors, 0 skipped. The Room schema is unchanged, so `app/schemas/.../1.json` needed no update and no migration is involved.

**L7 — 2026-11-14** — T5 is written but NOT executed. `TrackDaoTest` is the only test that exercises the real SQL `ORDER BY` and the transaction, and it is an instrumented test; with no device attached to adb it cannot run. Until it does, S4 and the transaction half of S3 rest on inspection alone. This is the one open verification item of the phase.

**L8 — 2026-11-14** — Independent verification of `be3a630..8ad0feb` returned two blockers, both in S6 rather than in behaviour, plus five advisories.

- Blocker 1: the ordering fixture was not discriminating. `[Apple, Apricot, banana, cherry]` sorts identically under `COLLATE NOCASE` and under plain BINARY collation, so the test would have stayed green if the collation were dropped. Fixed by adding `mango` and `Nectarine`, whose positions differ between the two collations.
- Blocker 2: the fake DAO replaced the whole list on `upsertAll`, so a repository that forgot `deleteAll` still passed every test. The fake now merges by primary key, like the real table.
- Real defect found by the verifier, not covered by the spec: a null cursor from MediaStore was treated as "no music", which would have wiped a populated library. It now raises an error, so the scan fails and the stored library survives.
- Correction batch also keeps the stored tracks visible when a refresh fails (header shows `Scan failed · N tracks`), and adds boundary cases for the mapper and the `isEmpty` predicate.

Mutation proof of blocker 2: substituting `upsertAll` for `replaceAll` in the repository makes both snapshot tests fail; restoring `replaceAll` returns 27 tests to green. The ordering fix cannot be proven on this machine because its test is instrumented and no device is attached.

**L9 — 2026-11-14** — Post-correction evidence: `:app:assembleDebug`, `:app:testDebugUnitTest` and `:app:assembleDebugAndroidTest` green, zero compiler warnings. 27 JVM tests, 0 failures: `MediaRowMapperTest` 10, `OfflineLibraryRepositoryTest` 7, `MediaPermissionsTest` 2, `LibraryViewModelTest` 5, `MusicLeaDestinationTest` 3. `TrackDaoTest` still pending a device.

**L10 — 2026-11-14** — RDD assessment of the phase slice (`be3a630..HEAD`, committed-only): risk `medium` (executable change in `app/build.gradle.kts`), 18 changed paths, 923 changed lines, `review_due: false` with reason `under_budget`. No native review started; the slice stays pending until a later commit reaches the budget.

**L11 — 2026-11-14** — Device connected (`c3228f2a`, Redmi Note 10 Pro, Android 16). First instrumented run FAILED for a reason that only hardware exposes: all three `TrackDaoTest` cases died with `IllegalStateException: Exception handler was not found via a ServiceLoader` raised inside `kotlinx.coroutines.test`. `runTest` cannot run from an instrumentation APK because its `ServiceLoader` entry ships in the app APK, not in the test APK. Switching the instrumented tests to `runBlocking` — no virtual time to gain here — fixed it and allowed dropping the `androidTestImplementation(kotlinx-coroutines-test)` dependency.

**L12 — 2026-11-14** — Instrumented evidence: `:app:connectedDebugAndroidTest` on M2101K6G, 4 tests, 0 failures, 0 errors — `ExampleInstrumentedTest` 1 and `TrackDaoTest` 3 (`observesTitlesInCaseInsensitiveAlphabeticalOrder`, `replaceAllDropsTracksTheDeviceNoLongerReports`, `replaceAllLeavesNoDuplicates`, 0.180s total). The `COLLATE NOCASE` ordering is now proven against real SQLite, with the discriminating `mango`/`Nectarine` fixture. The transaction in `replaceAll` is proven behaviourally. **This closes the gap carried as L14 in `foundation.md`.**

**L13 — 2026-11-14** — On-device verification of the whole app, screenshots taken throughout:
- `:app:installDebug` succeeded; cold launch reported `TotalTime: 1934`, `LaunchState: COLD`.
- Home rendered with the three provider cards and the four-tab bar on the dynamic dark scheme.
- Library rendered the permission pane ("Music access needed", "0 tracks") before any permission existed.
- Tapping "Allow access" raised the real system dialog, in Spanish because that is the device locale.
- Granting it produced a live library of **1863 tracks** read from MediaStore, ordered case-insensitively, with artist · album and duration.
- Force-stop and cold relaunch returned the same 1863 tracks, so the snapshot persists and is not wiped by a restart.
- Queue and Settings render as designed. `adb logcat -b crash` contains no entry for `com.musiclea.app`.

**L14 — 2026-11-14** — The Queue tab observed in L13 no longer exists. Playback left the scope, so S6 in `foundation.md` now names Downloads instead; `DownloadsScreen` shows an empty state. This slice's own specs and evidence are unaffected — the library scanner never touched that tab.
