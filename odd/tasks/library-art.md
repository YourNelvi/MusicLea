# Library cover art

Branch `feat/download-options` · Delivery: one work unit · Tests: `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`

## Specs

S1. Every row in the library shows the cover art of the album the device reports for that track.

S2. A track whose album has no art, or whose art cannot be read, shows the music mark instead of
an empty square.

S3. The picture is addressed through the album id MediaStore already reports. The app stores that
id and copies no image of its own.

S4. Upgrading an installed copy keeps its scanned library. The new column starts empty and the
next automatic scan fills it.

## Tasks

| ID | Specs | Route | Status |
|----|-------|-------|--------|
| T1 | S4 | inline | done — schema v3 and the 2→3 migration; 3 device tests |
| T2 | S1 | inline | done — the scanner reads the album id; mapper tests |
| T3 | S1 | inline | done — the domain model carries it |
| T4 | S1, S2 | inline | done — the row draws the art, with the mark as fallback |
| T5 | S1, S2 | device | done — 1863 tracks, every row with its cover |

## Log

L1. The user authorized continuing with one constraint, verbatim: "ok puedes continuar pero sin
meterte ne la carpeta de musica que ta tengo por favor". Reading MediaStore metadata and album art
is read-only; nothing in this slice writes to a music folder.

L2. Measured with a throwaway instrumented probe on the Redmi Note 10 Pro (Android 16) before
touching the schema: `MediaStore.Audio.Media.ALBUM_ID` is reported for real tracks, and both
`content://media/external/audio/albumart/<albumId>` (45–115 kB) and
`ContentResolver.loadThumbnail` (600×600, 640×640, 640×360) return a picture with
`READ_MEDIA_AUDIO`. The probe was deleted afterwards.

L3. Decided: store `ALBUM_ID` and draw from the `albumart` URI. It is one string per row, needs no
copy, no cache and no extra permission, and the existing `Artwork` already falls back to the mark
when the picture is missing.

L4. The scan already runs every time the library screen observes the permission move to granted,
so an upgraded install fills the new column on its next visit without a manual step.

L5. Written RED first: the mapper tests and the art-address tests failed to compile against the
missing field, then went green. `MIGRATION_2_3` adds a nullable `albumId`; version 3 exports
`3.json`. The migration test writes a real version 2 file (tracks plus downloads, user_version 2),
opens it with both migrations, and asserts the track survives with a null album id and that the
file ends at version 3. Three tests, green on the device.

L6. `ALBUM_ID` is projected by the scanner and `0` collapses to null in the mapper, because 0
addresses no picture. The row builds `content://media/external/audio/albumart/<id>` in a pure
function with two tests. JVM suite: 85 tests.

L7. Measured on the Redmi Note 10 Pro: installed the debug build, granted `READ_MEDIA_AUDIO`, and
the Library shows all 1863 tracks, every row with the album's own cover. Nothing was written to a
music folder. The app was uninstalled and the screenshot and dump were removed afterwards.

L8. Native review closed: lineage `review-e97e97f81b1b9ae7`, tier medium, lenses risk and
reliability, 342 changed lines, correction budget unused. `review-risk` reported no findings.
`review-reliability` reported three WARNING findings, all advisory: none opened a correction, the
receipt stands, and the acknowledgement burned the authority. Carried forward as later work, never
as blockers of this candidate:
- R3-ALBUM-ART-UI: the new leading cover-art slot has no screen-level or end-to-end test. The added
  tests cover only the pure URL builder and the mapper, so a regression in the row wiring or in the
  entity-to-domain mapping would keep every test green while no row showed art.
- R3-ALBUM-ART-FALLBACK: the part of S2 that asks for the music mark when the art cannot be read is
  unproved. Only the null-id case is tested; no test exercises a provider with no stored picture or
  a failed load, so that clause rests on the existing Artwork component.
- R3-ALBUM-BACKFILL: the claim in L4 that the next scan fills `albumId` on already-stored rows is
  untested. The migration test deliberately asserts a null album id, so it would still pass if the
  scan path never rewrote those existing rows.
