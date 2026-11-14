# MusicLea — Foundation

Objective: turn the pristine Android Studio template into a buildable, navigable Compose app on the approved stack, with one tested vertical slice.
Branch: `main` · Delivery: GitHub Releases only (no Play Store) · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build check: `.\gradlew.bat :app:assembleDebug`

## Specs

**S1 — Identity.** Application ID and namespace are `com.musiclea.app`. Source directories mirror it (`app/src/main/java/com/musiclea/app/**`). The launcher activity still starts the app after the rename.

**S2 — Version control.** Git repository on branch `main`. The first commit contains the untouched template plus ignore hygiene, so every later change is reviewable as a diff. No commit is created while `:app:assembleDebug` is red.

**S3 — Approved stack.** The version catalog declares the planned stack as a single source of truth: Compose + Material 3, Navigation Compose, Koin, Room + KSP, DataStore, Coil, OkHttp, kotlinx.serialization, Media3, plus JUnit4, Turbine and MockK for tests. Only libraries used by the current phase are wired as dependencies; the rest stay catalog-only until their phase starts. Versions must be resolved from the real repositories, never invented.

**S4 — Build green.** `:app:assembleDebug` finishes with `BUILD SUCCESSFUL` after the rename and catalog changes.

**S5 — Theme.** Material 3 with dynamic color on Android 12+ (`Build.VERSION_CODES.S`), static fallback palette below that, correct light and dark handling.

**S6 — Navigation shell.** Single activity, four destinations: Home, Library, Downloads, Settings. Bottom bar on compact widths. Back from any tab returns to Home.

**S7 — Vertical slice.** One real path from the database to Compose, covered by a JVM unit test that runs with `:app:testDebugUnitTest`.

**S8 — Health rule.** Every commit is preceded by a green `:app:assembleDebug`. No silent red.

## Tasks

| ID | Spec | Route | Status | Commit |
|----|------|-------|--------|--------|
| T1 | S2 — git init + baseline commit | inline | done | `5ccbbae` |
| T2 | S1 — rename to `com.musiclea.app` | inline | done | `2243288` |
| T3 | S3 — catalog + dependencies | inline | done | `2243288` |
| T4 | S4 — green build validation | inline | done | `2243288` |
| T5 | S5 — theme with dynamic color | inline | done | `54941e6` |
| T6 | S6 — navigation shell | inline | done | `54941e6` |
| T7 | S7 — vertical slice + test | inline | done | `54941e6` |
| T8 | S6 — replace the Queue tab with Downloads | inline | done | `bd31ac2` |

Route note: every task runs inline. No writer delegation reason holds — single module, single understood change per task, no parallel independent units, parent context well under the backstop.

## Log

**L1 — 2026-11-14** — User request, verbatim: "oye mira vamos a iniciar con un proyecto bastante bueno"

**L2 — 2026-11-14** — User reference repos, verbatim: "no quiero que clones, por las licencias, quiero que hagas lo que ya hacen esas aplicaciones sabes, por aca dejo los dos repositorios:https://github.com/junkfood02/Seal y este: https://github.com/mornyeapp/Mornye" — Followed by: "primero analiza para que conversemos para que te poongas pilas con eso"

**L3 — 2026-11-14** — Analysis result: Seal (GPL-3.0, Kotlin/Compose, 126 files, one app module, Koin + Room + MMKV + Coil), Mornye (LGPL-3.0, Flutter + Rust, 807 Dart files + 9 Rust crates, 790 test files). Decision: no code is cloned or copied; only product concepts and architectural patterns transfer. Both projects prove single-module package-by-feature is sufficient at this scale, so the earlier multi-module Clean Architecture proposal is withdrawn.

**L4 — 2026-11-14** — Product decisions from user answers: ingest via own providers (not yt-dlp), split into three independent chains (metadata, lyrics, audio) with priority, capabilities and circuit breaker. Distribution outside Play Store. Application ID `com.musiclea.app`. Architecture: single module, package-by-feature.

**L5 — 2026-11-14** — User request, verbatim: "comienza"

**L6 — 2026-11-14** — Toolchain facts verified before writing code: Gradle 9.6.0, JDK 17.0.20.1 (Temurin), AGP 9.5.1, Kotlin 2.2.10, Compose BOM 2026.02.01. KSP for Kotlin 2.2.10 resolves to `2.2.10-2.0.2`; the `2.3.x` line targets Kotlin 2.3 and must not be used here.

**L7 — 2026-11-14** — User request, verbatim: "si necesitas ayuda con el github y todo eso puedo crear otro repositorio y esas cosas, enfocate en el codigo" — Remote hosting is deferred; work continues locally.

**L8 — 2026-11-14** — Baseline `:app:assembleDebug` on the untouched template: BUILD SUCCESSFUL in 2m 25s. AGP 9.5.1, Gradle 9.6.0 and JDK 17 are mutually compatible in this environment.

**L9 — 2026-11-14** — Blocked then resolved: KSP `2.2.10-2.0.2` failed configuration with "Using kotlin.sourceSets DSL to add Kotlin sources is not allowed with built-in Kotlin". KSP supports AGP 9 built-in Kotlin only from its 2.3.x line (release 2.3.10 fixes R-class resolution), and that line requires Kotlin 2.3 while this AGP compiles with Kotlin 2.2.10. Resolution: `android.disallowKotlinSourceSets=false`, the flag AGP itself documents, recorded as technical debt in `gradle.properties` with the removal condition.

**L10 — 2026-11-14** — T2–T7 verified: `:app:assembleDebug` and `:app:testDebugUnitTest` green with zero compiler warnings after fixing deprecated Koin `viewModel` DSL and `Icons.Filled.List`. Test report: `OfflineLibraryRepositoryTest` ran 3 tests, 0 failures, 0 skipped. Debug APK produced (33.5 MB). Room schema exported to `app/schemas/com.musiclea.app.data.local.MusicLeaDatabase/1.json` and committed.

**L11 — 2026-11-14** — Device verification unavailable: the Redmi Note 10 Pro (`c3228f2a`) dropped off adb between launch and install, so no on-device launch was observed. On-screen verification stays pending until the device is reconnected.

**L12 — 2026-11-14** — Independent verification of the whole feature diff (`5ccbbae..c7b5354`) by a fresh verifier: S1–S7 met, no blockers, S8 unverifiable because no surviving artifact proves the build state before commit `2243288`. Advisories raised: incomplete static palette roles, SQL ordering not exercised by the JVM test, catalog-only versions never resolved, builds observed UP-TO-DATE, and no runtime launch.

**L13 — 2026-11-14** — Correction batch after verification:
- Added the full surface container family, `surfaceDim`/`surfaceBright`, `inverse*`, `surfaceTint` and `outlineVariant` to both static schemes, so `NavigationBar` and `Card` no longer fall back to the default Material tokens when dynamic color is off.
- Added `MusicLeaDestinationTest` pinning the four routes, their order, the Home start destination and route uniqueness.
- Resolved the previously unverified androidTest versions by compiling `:app:assembleDebugAndroidTest`.
- Evidence: `:app:assembleDebug`, `:app:testDebugUnitTest` and `:app:assembleDebugAndroidTest` green together in 21s with real task execution; 6 tests, 0 failures, 0 errors; `app-debug-androidTest.apk` produced.

**L14 — 2026-11-14** — Known gap carried to the next phase: the JVM test proves the entity-to-domain mapping and the order the DAO emits, but it does not exercise the SQL `ORDER BY`, because the fake DAO supplies the ordering itself. Proving that requires an in-memory Room test with Robolectric or on-device instrumentation; it is deferred to the library scanner phase, where the DAO contract becomes load-bearing.

**L15 — 2026-11-14** — L14 is closed. `TrackDaoTest` runs in memory on the device and asserts the SQL `ORDER BY title COLLATE NOCASE ASC` with a fixture whose order differs under plain BINARY collation. Evidence: `:app:connectedDebugAndroidTest` on `c3228f2a`, 3 DAO tests, 0 failures. Recorded in `odd/tasks/library-scanner.md` L12.

**L16 — 2026-11-14** — Scope correction, user request verbatim: "lo que yo quiero es una app apra descargar musica no para reproducirla por ahora, osea no quiero un reproductor ya que tengo uno dedicado." and "quiero que descargue musica asi como mornye". Consequence: playback leaves the scope, so S6's Queue destination becomes Downloads and `QueueScreen` is replaced by `DownloadsScreen` (empty state only; the download engine is not part of this slice). Evidence: `MusicLeaDestinationTest` failed first with `expected:<[home, library, downloads, settings]> but was:<[home, library, queue, settings]>`, then passed; the full `:app:testDebugUnitTest` suite is green. Commit `bd31ac2`.
