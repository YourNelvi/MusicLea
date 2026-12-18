# Cover art and download states

Branch `feat/download-options` · Delivery: one work unit · Tests: `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`

## Specs

S1. Every download shows the cover art of the source when the source has one, and a plain mark when
it does not.

S2. Every download says where it stands — waiting, downloading, saved or failed — with a mark of its
own, so the state is readable without reading the words.

S3. A running download shows a progress bar and the percentage it reached.

S4. A finished download shows the length of the track and the size of the file.

S5. A failed download shows the reason the engine gave.

S6. The active download on the home screen shows the same art and the same marks.

S7. The library's own cover art is a separate slice: the album id that MediaStore uses to address
a picture is not kept in the database, and adding it is a schema change with a migration.

## Tasks

| ID | Specs | Route | Status |
|----|-------|-------|--------|
| T1 | S2, S3, S4, S5 | inline | done — 14 JVM tests on the mapper |
| T2 | S1 | inline | done — Coil draws over the mark; the test APK builds |
| T3 | S6 | inline | done — the home card reads the same row |
| T4 | all | device | done — the 5 Compose tests pass on the Redmi Note 10 Pro, see L10 |

## Log

L1. The user chose to derive the design from Material 3, with no visual reference to copy.

L2. Measured while reading the code: Coil is already a dependency and is never used, and the
library screen lists 1863 tracks with no picture at all. The download list has the same problem, and
its states are only words, so a running download and a failed one look the same at a glance.

L3. Decided: the download art comes from the thumbnail the source already reports, which the
database keeps. The library's art needs the album id, which would mean a database migration, so
that is left for its own slice rather than smuggled into this one.

L4. Measured: Coil 3.6.3 declares `kotlin-stdlib` 2.4.10 and its classes carry Kotlin 2.4 metadata.
The project compiles with Kotlin 2.2.10, whose ceiling is metadata 2.3.0, so the dependency fails
the whole compile. Coil 3.3.0 declares `kotlin-stdlib` 2.2.0 and compiles clean, so the catalog pins
3.3.0 until the project moves Kotlin.

L5. Measured: an instrumented test method cannot keep a backticked name. D8 refuses a method whose
name holds spaces and commas (`cannot be represented in dex format`), and only the androidTest
sources are dexed, so the same names stay legal in the JVM tests and are camel case on the device.

L6. Decided: the art is drawn over the mark inside one box instead of using the composable's loading
and error slots. A missing, loading or broken image draws nothing, so the mark shows through, and
the list avoids subcomposition per row.

L7. Blocked, not solved: the five Compose tests in `DownloadsScreenTest` abort before their body with
`IllegalStateException: Exception handler was not found via a ServiceLoader`, thrown from
`kotlinx.coroutines.test.TestScopeImpl.enter` through the composition rule's `runTest`. Both built
APKs contain `META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler`, and the androidTest
runtime classpath resolves `kotlinx-coroutines-test` 1.10.2 alongside `kotlinx-coroutines-android`
1.10.2, so the entry is not missing from packaging and the versions are not split. The class is
marked `@Ignore` with that reason rather than deleted; solving it is the first task next session.

L8. Measured by hand on the Redmi Note 10 Pro (Android 16), one real Opus download: the home card
shows the `♪` mark and `Info` while queued, then the source thumbnail, `Downloading` and the
progress bar; the list shows the same art at 56dp and `jawed · 0:19 · 247.7 kB` with the
`CheckCircle` mark once saved, which matches the mapper's own expectation byte for byte. The empty
list shows the large mark. Release build with Coil: 100.1 MB, up 1.6 MB from 98.5 MB.

L9. Residue from these runs was removed: the two published test files were deleted through the
media provider, the phone's `/sdcard` screenshots and dumps were deleted, the app was left
uninstalled (the failed test run uninstalled it), and 19 scratch directories under `%TEMP%` were
removed. The user's own music folders were never touched.

L10. Root cause found, and it is not our packaging: Android 16 no longer lets the app classloader
see the test APK's service file. `platformExceptionHandlers` is built once, by the loader that
loads `kotlinx-coroutines-core` — the app's — so it sees only `AndroidExceptionPreHandler` from
`base.apk`. The test APK declares `ExceptionCollectorAsService`, and `TestScopeImpl.enter` checks
`ExceptionCollector` against that list, so the check fails before any test body. A probe printed
`resources=1` and `handlers=1` from the app loader while the test APK's entry was present, which
pins the classloader, not the packaging. Same versions, same device family and same failure are
reported upstream as Kotlin/kotlinx.coroutines#4782, still open; the maintainer could not reproduce
it on an emulator.

L11. Worked around in the test sources only: `seedCoroutinesTestExceptionCollector` replaces the
private static `platformExceptionHandlers` field with a copy that includes the collector from the
test APK. `ExceptionCollector.equals` accepts its service twin, so `contains` passes. The seeding
must run in `@BeforeClass`, not `@Before`: the Compose rule starts `runTest` inside its own
`apply()`, before the per-test callbacks. On a device where the lookup already works the helper
returns without touching the field. The five tests pass on the Redmi Note 10 Pro (Android 16);
`ServiceLoaderProbeTest` and every `%TEMP%` scratch directory were removed afterwards.
