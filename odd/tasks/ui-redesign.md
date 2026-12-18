# UI redesign under the media-ui-designer skill

> Superseded on 2026-12-07 by `odd/tasks/hifi-glass-redesign.md`, which follows the
> `hifi-glass-downloader-ui` skill. This document is kept as the record of the slice that was
> actually built then; see L7 for what the newer slice replaced.

Branch `feat/download-options` · Delivery: one work unit per slice · Tests: `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`

## Specs

S1. **Progressive disclosure.** "Toda configuración técnica (formatos Opus/MP4, bitrates,
resoluciones, rutas de guardado) debe ocultarse por defecto dentro de un `ModalBottomSheet` o
`DropdownMenu` bajo demanda." The format and quality of a download are reachable from the screen
that starts it, through one on-demand sheet, never as a permanent row of controls.

S2. **No unnecessary dividers.** "Cero Líneas Divisoras Innecesarias: Evita el uso de
`HorizontalDivider` para separar elementos de lista o tarjetas." No screen draws a divider; depth
comes from tonal containers.

S3. **Layered dark mode.** "No uses negro puro (`#000000`) como fondo base. Construye profundidad
visual escalando tonos oscuros (`surface` -> `surfaceContainer` -> `surfaceContainerHigh`)." Lists
sit on `surfaceContainerLow`, active or elevated content on `surfaceContainerHigh`.

S4. **Breathing.** "márgenes externos generosos (`16.dp` a `20.dp`) y separación entre bloques de
`12.dp` a `16.dp`". Screens keep 16-20 dp outer margins and 12-16 dp between blocks.

S5. **Single accent.** "Reserva `MaterialTheme.colorScheme.primary` exclusivamente para la acción
principal de cada vista". Primary fills only the one main action of a screen; secondary controls
use `onSurfaceVariant` or tonal containers.

S6. **Discrete download indicators.** "Superpón un `CircularProgressIndicator`
(`strokeWidth = 2.5.dp`) directamente sobre la miniatura o el botón de acción de la tarjeta mientras
descarga, transicionando con `AnimatedContent` a un ícono de verificación al finalizar." No thick
full-width bar and no long percentage text inside a list row.

S7. **Limited navigation.** "Mantén un máximo de 3 destinos en la barra de navegación inferior
(`Explorar/Enlaces`, `Biblioteca`, `Descargas`). Usa un `BadgedBox` minimalista en la pestaña de
descargas solo cuando existan tareas activas en cola." Settings stops being a destination and is
reached from the screen that starts downloads.

S8. **Typography contrast.** "Usa pesos marcados (`FontWeight.SemiBold` o `Bold`) en `titleMedium`
/ `titleLarge` ... contrastados con `labelMedium` en `colorScheme.onSurfaceVariant` para metadatos
técnicos".

S9. **Microinteractions.** "Aplica una ligera escala al presionar tarjetas o botones principales
usando `animateFloatAsState` ... Usa `AnimatedVisibility` y `animateContentSize()`".

S10. **Code rules.** "Utiliza siempre tokens de `MaterialTheme.colorScheme` y
`MaterialTheme.typography`; nunca hardcodees colores hexadecimales ni tamaños de fuente fijos dentro
de los `@Composable`" and "Incluye siempre un `@Preview(showBackground = true, uiMode =
Configuration.UI_MODE_NIGHT_YES)`" for each screen.

S11. The art extraction rule ("extrae el color dominante ... degradado radial sutil") applies to a
detail or playback screen. MusicLea has neither, so this slice does not add a Palette dependency;
recorded as an assumption rather than silently skipped.

## Tasks

| ID | Specs | Route | Status |
|----|-------|-------|--------|
| T1 | S3, S5, S8, S10 | inline | done — `Shape.kt` (8/12/16/24/28), `Type.kt` rebuilt with a shared title weight, dynamic colour path deleted from `Theme.kt`, `shapes = MusicLeaShapes` |
| T2 | S2, S3, S6, S9 | inline | done — `ScreenHeader`, `TonalRow`/`TonalSection` with press scale, `DownloadArtwork` (ring over the picture, badges), `DownloadOptions` chooser + sheet; `DownloadStateMark` deleted |
| T3 | S1, S7 | inline | done — three destinations, `BadgedBox` on Downloads, `SETTINGS_ROUTE` outside the bar, `AppViewModel` for the active count, `HomeViewModel` reads and writes `DownloadSettings` |
| T4 | S2, S3, S4, S8 | inline | done — Home (link, one button, setup line, current download card), Library (one tonal sheet, `ScreenHeader` with count), Downloads (tonal cards, raised while running, empty state) |
| T5 | S2, S3, S10 | inline | done — Settings pushed with a back arrow, five tonal sections, shared `DownloadOptionsChooser`, no dividers |
| T6 | S6, S10 | inline | done — `downloadRow` RUNNING detail is just `"Downloading"`; night previews on all four screens; `MusicLeaDestinationTest`, `DownloadPresentationTest` and `DownloadsScreenTest` updated |

## Log

L1. The user delivered a design skill and asked, verbatim: "ahi te deje un .md que es uan skill
para el diseño, re haz el diseño basandote en eso". The skill is `media-ui-designer`, a Jetpack
Compose / Material 3 skill for music and downloader apps, so "el diseño" is the app's interface,
not the launcher icon finished in the previous slice.

L2. Audit of the current screens against the skill: `HorizontalDivider` in Library, Downloads and
four times in Settings; library and download rows are bare `ListItem`s with no tonal container; the
download row draws a full-width `LinearProgressIndicator` plus a percentage line; the bottom bar
carries four destinations; the theme enables dynamic color by default, so the brand palette is
replaced by the wallpaper's; no screen has a preview; `HomeViewModel` has no access to
`DownloadSettings`, so the format is only reachable from a tab.

L3. Verification of the slice. `:app:compileDebugKotlin` green; `:app:testDebugUnitTest` 13 suites,
88 tests, 0 failures; `DownloadsScreenTest` + `LibraryArtRenderingTest` 8/8 green on the device.
Every screen was then looked at on a real 1080x2400 device in both schemes, not only previewed.

L4. Two defects the screenshots caught, both fixed before the slice closed. `ListItem` fills itself
with an opaque `surface`, so inside a tonal section it punched darker rectangles through the block
and left a bright hairline in every gap; `sectionItemColors()` now passes
`containerColor = Color.Transparent`. And the ring for a running download was drawn on a disc of
`surfaceContainerHighest` at 62% of the thumbnail, which in the light scheme was the same tone as
the tile behind it, so the indicator read as a detached spinner. The disc is gone: the picture is
dimmed by a 40% scrim and the ring is drawn over the whole thumbnail in white, which is what S6
asks for and the only version that stays legible over a real cover.

L5. Assumption kept from planning: `AudioFormat`/`AudioQuality` stay enums with `label()` helpers in
the component, because the sheet, the Home summary line and Settings must say the same words; the
domain layer keeps no user-facing strings.

L6. Risk gate for the slice, from `d856a51` to the last commit: `gentle-ai review assess` reports
`medium` (one reason: `executable_change` in `DownloadsScreenTest`) with `review_due: false` and
`review_due_reason: under_budget`, so no native review was started and the reviewed boundary stays
at `d856a51` while this slice is pending. Verification stood on the change's own checks: 88 JVM
tests, 8 instrumented tests, and the four screens read on the device in both schemes.

L7. **2026-12-08 — supersession record, no rework of the history above.** The `media-ui-designer`
skill this document was written against was deleted at the user's request and replaced by the
project skill `.opencode/skills/hifi-glass-downloader-ui/SKILL.md`; the user's original Material 3
brief survives as `diseño.md` at the repository root, which the user asked to keep on 2026-12-08
("continua, pero el md de diseño si deberias dejarlo"). Three specs here no longer describe the
app. S1 (progressive disclosure through one on-demand sheet) is replaced by the command center:
`DownloadSetupSheet` was deleted and the format grid and quality pills live on Home. S3 (depth by
stacking `surface` tones) is replaced by the obsidian base plus two radial glows in
`StudioBackdrop`, with glass fills instead of tonal stacking on the chrome. S7 still holds in
spirit — three places, badge only while something runs, Settings pushed over Home — but the bar is
now the floating `GlassDock`, ordered Home, Downloads, Library, with no text labels. S2, S4, S6,
S8, S9 and S10 still hold and the newer slice reuses their components (`ScreenHeader`, `TonalRow`,
`DownloadArtwork`, the type scale).

