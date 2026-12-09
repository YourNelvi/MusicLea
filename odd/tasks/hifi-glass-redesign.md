# Hi-Fi Glass redesign — dock and command center

Branch `feat/download-options` · Delivery: one work unit per slice · Tests: `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`

Target: the user-supplied mock `Gemini_Generated_Image_i8ogmdi8ogmdi8og.jpg` (repo root) and the `hifi-glass-downloader-ui` skill. Stage A (palette, type scale, `GlassContainer`) is already committed as `676b851`.

## Specs

S1. **Dock Pill.** The bottom bar becomes one floating glass pill: three destinations in the order Home, Downloads, Library; the selected one is a lime circle with a dark glyph; the others are transparent with a light glyph; no text labels, only content descriptions. Downloads carries a badge with the active count while anything is running.

S2. **Backdrop.** The app sits on the obsidian base with two soft radial glows, violet behind the header and lime behind the lower third, both derived from the theme accents instead of new hex values.

S3. **Command center.** Home keeps exactly one input and one primary action: a glass field with a PASTE action that reads the clipboard, and a lime START DOWNLOAD button that is disabled while the field is empty.

S4. **Format grid.** The four real formats (Opus, M4A, MP3, FLAC) are four tiles in a two-by-two grid. Each tile shows the format in a marked weight and a technical subtitle in `labelSmall` monospace. The selected tile carries a lime border and lime text; the rest stay on the glass fill.

S5. **Quality.** Best, High and Medium stay as three compact pills under the grid. FLAC does not accept a ceiling, so the pills are disabled for it.

S6. **Audio only.** The mock's AUDIO / VIDEO toggle is not built: the product downloads audio and a switch that does nothing would lie. User decision, recorded in L1.

S7. **No invented size.** The mock's CTA shows "5.4 MB" before the download starts. The app does not know the size until the file exists, so the button carries the action only.

S8. **Language and tokens.** The interface stays in English like the rest of the app; the split is a separate request. Colours come from `MaterialTheme.colorScheme` wherever a token exists; only the glass fill and bevel stay inside `GlassContainer`, which is the design system's own component.

S9. **Preview card.** The mock shows the resolved title, artist, album and cover before the download. The card shows the title, the artist, the duration and the cover; the album line is not drawn, because `ResolvedSource` carries no album and publishing stamps the app's own tag, so an album row would invent metadata the way S7 forbids. The link resolves on its own once the field holds a valid `http(s)` link, debounced, and editing the link cancels the read in flight; a failed read draws no card and no error, because starting the download is what reports a bad link. The read goes through the repository and never writes a row. It is a task of its own and is not part of the first slice.

S10. **Checks.** `MusicLeaDestinationTest` pins the tab order; the JVM suite and the instrumented suite stay green; the dock, backdrop and grid are read on the device before the slice closes, because a colour or spacing mistake is invisible to every behavioural test.

## Tasks

| ID | Specs | Route | Status |
|----|-------|-------|--------|
| T1 | S1, S2, S10 | inline | done — dock, backdrop, destination order; 27/27 instrumented green |
| T2 | S3, S8 | inline | done — link console with PASTE, lime CTA; 35/35 instrumented green |
| T3 | S4, S5 | inline | done — two-by-two format grid, quality pills disabled on FLAC |
| T4 | S9 | inline | partial — 37/37 instrumented green; device read of the card pending (adb dropped after the run) |

## Log

L1. The user asked, verbatim: "puedes hacer que la app tenga este tipo de diseño" with a mock of a dark glass downloader: neon lime accents, floating dock with a badge, glass URL field with PEGAR, track preview card, AUDIO/VIDEO toggle, a 2x2 format grid with bitrates and a lime CTA showing the file size. Asked whether video enters scope, the user chose "Solo audio, arrancá (Recomendado)". The toggle is therefore out, and the size stays out because it cannot be known before the file exists.

L2. **2026-12-07 — T1.** The Material `NavigationBar` is gone: `GlassDock` draws one 62 dp glass pill with three circular places, the selected one filled lime, using a spring colour animation, and the Downloads badge now carries the active count in the secondary accent so it survives sitting on the lime circle. `StudioBackdrop` puts the obsidian base and two radial lights behind the whole window, and the scaffold paints nothing so they reach the status and navigation bars. Destination order became Home, Downloads, Library — the order of the work — which turned `MusicLeaDestinationTest` red first. The dock size maths is exact: 62 dp with 6 dp padding leaves the 50 dp row that holds the 44 dp indicator. `GlassDockTest` covers the three content descriptions, the absence of text labels, the count badge, its absence at zero, and the tap callback. The first device read caught a defect no test could see: the selected indicator was a weighted cell clipped to a circle, which draws a stadium, not a circle; the indicator is now a fixed 44 dp circle centred inside the cell, and the second read on Home confirmed it. On the M2101K6G the whole suite ran 27 tests, 0 failures, 0 skipped. The first run failed 4 dock tests on the known Android 17 `ServiceLoader` gap and one `DownloadsScreenTest` case on a slow host launch; seeding the coroutines collector fixed the dock tests and the host case passed on the next run, with an empty crash buffer.

L3. **2026-12-07 — T2 and T3.** Home became the command center. The link field is a glass console that lights its border while focused, with a lime PASTE button inside it; `readClipboardText` trims the copied link and returns null on an empty clipboard, and `HomeScreenTest` covers the read plus the PASTE callback. The setup sheet is gone: the four real containers sit on the screen as a two-by-two grid, each with a monospace subtitle saying whether it keeps or rebuilds the source, and the selected tile carries the lime border and lime text. Best, High and Medium sit under the grid as compact pills carrying a small `QUALITY` label, disabled as a row on FLAC because a lossless file has no ceiling to choose; the row keeps its place instead of disappearing so the button does not move under the thumb. `DownloadSetupSheet` was deleted because nothing opened it any more, while `DownloadOptionsChooser` stays for Settings. `GlassContainer` grew the `selected` state the tiles and pills use, and the field reuses it for focus. The instrumented suite ran 35 tests, 0 failures, 0 skipped, and the device read on Home confirmed the console, the grid, the pills and the disabled CTA.

L4. **2026-12-08 — T4 decision and document debt.** The user said, verbatim: "continua, pero el md de diseño si deberias dejarlo". Two consequences. First, `diseño.md` stays: the original Material 3 brief is tracked at the repository root instead of being deleted, and the supersession is recorded in `odd/tasks/ui-redesign.md` (its title and S1/S3/S7 no longer describe the app) and in `download-engine.md` L14 (L3 still read as if ffmpeg were absent, which stopped being true when MP3 and FLAC conversion landed). Second, T4 proceeds on the mock's behaviour: the link resolves by itself once the field holds a valid `http(s)` link, debounced, instead of waiting for a tap that the mock does not have. The card carries title, artist, duration and cover, and no album, because the source reports none and publishing writes the app's own tag. If the debounced read turns out to bother the user on a slow network, switching it to an explicit action is a change to `HomeViewModel` only.

L5. **2026-12-09 — T4 code.** `DownloadRepository.preview(url)` was added as a read-only port method: it trims the link, returns null when `isSupportedUrl` rejects it, and otherwise delegates to `DownloadEngine.resolve`, which already read the source without downloading anything. `OfflineDownloadRepository` implements it without touching the table, so a preview cannot leave a `QUEUED` row behind. `HomeViewModel` keeps the card in its own `MutableStateFlow`, debounces the read by 600 ms, drops the card the moment the link changes so a title never appears under a different link, rethrows `CancellationException` instead of swallowing it, and clears the card when the download starts because the running download card becomes the truth. `HomeScreen` draws `TrackPreviewCard` between the console and the format grid: 64 dp cover, title on two lines, artist and duration on one, and a `0:19`-style clock reused from `formatDuration`. Tests: six `HomeViewModelTest` cases (read, non-link, edit drops the old card, failed read leaves no rejection, start clears the card, rejection keeps it), two `OfflineDownloadRepositoryTest` cases (a preview writes no row; a non-link is not read) and two `HomeScreenTest` cases (the track is drawn; nothing is drawn while unread). The JVM suite is green at 18 suites / 125 tests / 0 failures / 0 skipped and the debug APK builds. On 2026-12-09 the phone was connected and the whole instrumented suite ran 37 tests, 0 failures, 0 errors, 0 skipped, with `HomeScreenTest` at 10/10; the APK was reinstalled and the app launched, but adb dropped the device right after the first screenshot. Windows still listed the Redmi Note 10 Pro as a USB device while `adb devices` was empty, so the cable was fine and the phone needed USB debugging re-enabled or re-authorized. The visual read of the card is the only check still pending, so T4 stays partial.

