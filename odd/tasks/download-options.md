# Download formats and qualities

Branch `feat/download-options` · Delivery: single commit chain · Tests: `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest`

## Specs

S1. Settings offers four formats — Opus, M4A, MP3, FLAC — with Opus preselected.

S2. Opus is delivered as Ogg `.opus`, repackaged without re-encoding. The native WebM wrapper is
rejected by the system media collection, so the container has to change or the file never appears
in the library.

S3. M4A is delivered exactly as the source streams it. MP3 and FLAC do not exist in the sources and
are produced by converting the source audio, so they can never sound better than the original.

S4. Quality caps what is kept: Best keeps whatever the source sends (the sources top out around
160 kbps), High caps at about 160 kbps, Medium at about 96 kbps. For converted formats the cap is
the encoder target; for native formats it filters the source.

S5. FLAC ignores the quality choice, because lossless keeps every sample, and the interface disables
the control for it.

S6. Finished files carry embedded tags so the artist survives the media scan, and embedded cover
art where the container can hold it (M4A, MP3, FLAC — not Ogg Opus).

S7. The choices are kept across launches and apply to downloads started afterwards.

S8. ffmpeg is bundled with the app: every conversion and every tag write goes through it.

## Tasks

| ID | Specs | Route | Status |
|----|-------|-------|--------|
| T1 | S1, S5, S7 | inline | done |
| T2 | S2, S3, S4, S8 | inline | done |
| T3 | S6 | inline | done |
| T4 | all | inline | done — 67 JVM tests green |
| T5 | all | device | done — 9 instrumented tests green, four formats verified |
| T6 | S6 | inline | done — the publisher source no longer carries control bytes |

## Log

L1. "tambien quiero que la atenga opciones de descarga asi como el mornye, que puedes descargar en
flac, yo mayormente uso formato opus pero otros pueden usar las que mas prefieran o sean compatibles
entre si, tambien quiero el soporte para calidades. ya que yo utilizo opus en su maxima calidad"

L2. Measured on the device before writing code: YouTube streams Opus at 106 kbps (format 251) and
60 kbps (250), AAC at 130 kbps (140). There is no FLAC in the source; FLAC is a 5.5x transcode.

L3. Measured: MediaProvider refuses `audio/webm` with `Unsupported MIME type audio/webm`, so the
first Opus plan (deliver the WebM untouched) could never reach the library. Repackaging the same
audio into Ogg costs 5 KB of wrapper (253,351 → 247,745 bytes) and is accepted as `audio/ogg`.

L4. Measured: the quality ceilings select what they promise. `abr<=160` resolves to 251 (106 kbps)
for Opus and to 140 (129.8 kbps) for M4A; `abr<=96` resolves to 250 (60 kbps).

L5. Measured: MP3 (711,704 B) and FLAC (1,689,503 B) both index with `artist=jawed`, so the bundled
ffmpeg does include the MP3 encoder and the tag writer.

L6. Decided: Opus gets no cover art. Ogg artwork needs a tag writer the bundled engine does not
ship, and a failed postprocessor would fail the whole download.

L7. Known behaviour: downloading the same title twice lets MediaStore rename the second file with a
` (1)` suffix. That is the system's collision policy, not an app defect.

L8. The publisher wrote its illegal character class with the control characters in it literally, so
the source carried a NUL byte. Git called the file binary and every diff of it was a byte count
instead of a change. The class now spells the range with escapes; the class it matches is the same.

L9. Native risk assessment of the three commits against `c469d5b`: medium, `under_budget`, so no
review was due. An extra independent verifier was attempted and could not start because the runtime
has no free capacity left; the verification that did run is the one recorded here.
