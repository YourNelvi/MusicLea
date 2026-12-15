# MusicLea — Platform sessions and separated video sections

Objective: implement the 2026-12-15 technical specification (`especificaci_n_t_cnica_descargador_multimedia_multiplataforma_para_android.md`): keep the app public-first, add isolated per-service cookie stores and optional sessions, and shape video as its own set of sections.
Branch: `feat/download-options` (base for this feature; pushed through `dfcb819`) · Delivery: GitHub Releases only · Test runner: `.\gradlew.bat :app:testDebugUnitTest` · Build: `.\gradlew.bat :app:assembleDebug` · Instrumented: `.\gradlew.bat :app:connectedDebugAndroidTest`

## Specs

**S1 — Public first.** The app opens and works without an account, registration or login screen: "La aplicación debe funcionar sin que el usuario tenga que crear una cuenta, registrarse ni iniciar sesión." Public links are analysed and downloaded without credentials; authentication is requested only when needed and the user can cancel it without blocking the rest of the app (§11.1, §18.1). No passwords are ever requested or stored; no credentials, cookies or tokens reach logs, errors, analytics or our servers (§12, §11.2).

**S2 — Isolated cookie stores per service.** `CookieStoreId` carries exactly these records and directory names: `YOUTUBE_MUSIC("youtube_music")`, `YOUTUBE("youtube")`, `FACEBOOK("facebook")`, `TIKTOK("tiktok")`, `INSTAGRAM("instagram")`, `PINTEREST("pinterest")`, `X("x")`, `REDDIT("reddit")`, `VIMEO("vimeo")`. Each store lives in private app storage at `cookies/<id>/cookies.txt`; "Nunca probar automáticamente cookies de otra plataforma como *fallback*." No global cookie file and no sharing between services (§11.3, §18.4). Removing or replacing one service's cookies never touches another service (§11.4, §15).

**S3 — Cookie import and Netscape validation.** Cookies enter only by a voluntary SAF picker (`ActivityResultContracts.OpenDocument`) and are never extracted from browsers silently. "El importador debe copiar primero a un archivo temporal del mismo directorio, validar formato y tamaño, y después sustituir el archivo de destino de forma atómica/segura con rollback ante fallos." The parser handles comments, `#HttpOnly_`, seven tab-separated columns, empty fields, domains, booleans and expiration; syntax validity does not prove a live session (§11.2, §11.5). An invalid file or a failed import keeps the previous jar intact; a file over the size ceiling is refused whole.

**S4 — YouTube Music preservation.** "se conservará intacto el sistema y almacenamiento actual de YouTube Music. No mover, renombrar, sobrescribir ni borrar su archivo hasta identificar su ubicación, formato y consumidores actuales, crear una copia privada y verificar una operación de prueba. YouTube y YouTube Music serán registros separados." The app's existing global jar (`files/cookies/cookies.txt`) stays byte-for-byte untouched and is never used as a fallback while per-service stores are introduced; YouTube Music and YouTube are separate stores (§11.2, §11.6, §18.2).

**S5 — Engine auth plumbing.** "El adaptador pasa la ruta correspondiente mediante `EngineAuthOptions(cookieFile = ...)` equivalente a `--cookies <ruta>` o la API oficial de la biblioteca, pasando argumentos separados sin concatenar comandos de shell. Si no hay sesión configurada, `cookieFile` será `null`." Service classification uses explicit rules for services that share an extractor and the extractor reported by the bundled yt-dlp where needed; it never assumes YouTube Music always returns a different extractor from YouTube (§11.6). The engine accepts only the routed service's jar, never another platform's.

**S6 — Authentication requirement detection.** The engine/app signals when content requires a session (`LOGIN_REQUIRED`, `AUTH_REQUIRED`, `AUTH_INVALID`, `AUTH_EXPIRED`, `AUTH_NOT_SUPPORTED`, `AUTH_CANCELED`, `PRIVATE_OR_UNAVAILABLE`, `NETWORK_ERROR`, etc.) with the user-facing messages in §13, without exposing private details. No authentication error may block the app's public functionality; details stay in an optional "Detalles" area without secrets (§11, §13, Step 3).

**S7 — OAuth only where real.** OAuth is kept strictly separate from cookies: Authorization Code with PKCE when applicable, validated `state`, configured redirect URI, no confidential client secret inside the APK, tokens protected with Android Keystore, refresh/revocation only when the provider allows it, minimum scopes; "OAuth solo se implemente cuando exista soporte real y oficial." Never forward an arbitrary OAuth token to yt-dlp (§11.2, §17.7, Step 4).

**S8 — Settings → Cuentas y sesiones.** Each platform gets its own section with name, auth status (`Sin sesión configurada`, `Cuenta conectada`, `Cookies importadas`, `Sesión posiblemente caducada`, `Sesión no válida`, `Autenticación no compatible`), method (`NONE`, `COOKIES`, `OAUTH`), and only the actions that apply: Conectar cuenta (only when OAuth is really implemented), Importar/Reemplazar cookies, Desconectar cuenta, Eliminar cookies. Cookie values and tokens are never shown. Actions are isolated per platform (§11.4, §14, Step 5).

**S9 — Video as separate sections.** User directive (verbatim): "pero quiero que la parte de video lo separes por favor, por apartados distintos asi como esta en la pantalla de inicio". Video gets its own sections mirroring Home's AUDIO/VIDEO switch: separate Home video flow (link, analysis, video/quality formats), separate Settings video section, separate Downloads/queue view or filter, separate Video library, and separate `OutputType.AUDIO` / `OutputType.VIDEO` in domain/data with their own tests. Video publishes to a video collection, never the music collection.

**S10 — Security, validation and mandatory tests.** Only HTTP/HTTPS URLs; private/internal targets blocked if any remote service is used; URL and options passed as separate arguments, never concatenated shell commands; sanitise titles and file names; bound URL/metadata/download/temp sizes (§12). Mandatory tests include: open the app without login; public analysis/download without cookies or OAuth; a session-required platform does not block the rest; cancel auth and keep using public links; importing Instagram cookies does not affect TikTok/Facebook; YouTube Music storage remains intact; OAuth connect only on platforms that really support it; no credentials/cookies/tokens in Logcat/analytics/crash reports; disconnecting one account or deleting one service's cookies leaves the others; invalid import or interrupted import rolls back without losing the previous jar (§15). Platform matrix rows start "Por probar" and are only marked compatible after repeatable device tests; regression runs record app/yt-dlp/FFmpeg/Android versions and results without cookie/token data (§15).

**S11 — Media flow, queue and library scope.** Formats are shown only when the engine reports them; audio-only selection and quality are kept; video combined and separate audio/video tracks are supported with FFmpeg when required; subtitles only when requested and available; shared links from other apps are accepted only after confirmation; queue states are `QUEUED`, `INSPECTING`, `DOWNLOADING`, `POST_PROCESSING`, `COMPLETED`, `FAILED`, `CANCELED`; the library covers video and audio with open, share, delete and search; storage uses MediaStore/SAF, never public folders for cookies (§5, §6, §9, §14, §17).

## Tasks

| ID | Spec | Route | Status |
| --- | --- | --- | --- |
| T1 | S2 - `CookieStoreId`, explicit service routing and store status model | inline | done - `9e12a12` |
| T2 | S2, S3, S4 - multi-store `FileCookieStore`, Netscape parser, atomic import with rollback, legacy jar left untouched | inline | done - `3457758` |
| T3 | S5 - engine passes only the routed service jar | inline | done - `3457758` |
| T4 | S2, S8 - Settings cookie management per service (minimal per-service surface before the full Cuentas y sesiones UI) | inline | done - `3457758`, `d5b5806` |
| T5 | S10 - Step 2 verification, docs and feature log | inline | done |
| T6 | S6 - authentication requirement detection and error codes (Step 3) | inline | planned |
| T7 | S7 - OAuth PKCE + Keystore only where supported (Step 4) | inline | planned |
| T8 | S8 - Settings → Cuentas y sesiones (Step 5) | inline | planned |
| T9 | S9, S11 - video sections and video pipeline separated from audio | inline | planned |
| T10 | S10 - isolation, security and regression tests (Step 6) | inline | planned |

Route evidence: every task runs inline; no writer trigger applies (no two independent units of behavior with disjoint surfaces launched in parallel, no context backstop). The 400-line heuristic is advisory only.

## Log

**L1 - 2026-12-15** - User request verbatim: "ya esta fino, procede a revisar otro md que te deje para que te pongas en eso". The source spec is `especificaci_n_t_cnica_descargador_multimedia_multiplataforma_para_android.md` (Versión 1.1, 2026-12-15); it stays untracked and out of commits, like `documentacion_yt2.md`, `formulario_configuracion.md`, the session dump and the generated image.

**L2 - 2026-12-15** - User correction verbatim: "pero quiero que la parte de video lo separes por favor, por apartados distintos asi como esta en la pantalla de inicio".

**L3 - 2026-12-15** - User approval verbatim: "procede".

**L4 - 2026-12-15** - Inspection before the first write (Step 1 of the spec):
- Current app: Kotlin + Compose, `minSdk 31`, target 37, Koin, Room v4, SharedPreferences; `ui / domain / data / di / platform`. Public-first already: Home opens with no login; 26 JVM suites / 270 tests green; 55 instrumented tests green on M2101K6G; two real anonymous downloads (Opus and M4A) proved the public path.
- Current cookies: one global `FileCookieStore` at `filesDir/cookies/cookies.txt`, imported via SAF from Settings, validated as 7-column Netscape lines, replaced through `cookies.txt.tmp` + `Files.move(REPLACE_EXISTING)`, excluded from backup by `backup_rules.xml` and `data_extraction_rules.xml`, passed as `--cookies` to every resolve/playlist/download request. There is no YouTube Music-specific store or setting; the global jar is the only existing cookie storage.
- Plan: leave `files/cookies/cookies.txt` untouched and ignored by code (no fallback); create `cookies/<service>/cookies.txt` per `CookieStoreId`; route each URL to its service (explicit YouTube Music vs YouTube rule); parse and validate strictly; import atomically with rollback; update the minimal Settings section so each service has its own import/remove.
- Video: Home already shows the AUDIO/VIDEO switch, but VIDEO is a placeholder; the pipeline is audio-only. Video will be split into the separate sections the user asked for in upcoming tasks.
- Untracked user files remain untracked: `Gemini_Generated_Image_i8ogmdi8ogmdi8og.jpg`, `documentacion_yt2.md`, `especificaci_n_t_cnica_descargador_multimedia_multiplataforma_para_android.md`, `formulario_configuracion.md`, `session-0ebde4a5-874d-4b04-b87d-a4c1d6a6228c.md`.

**L5 - 2026-12-15** - Step 2 implementation landed in `9e12a12` (routing model and tests) and `3457758` (per-service jars, Netscape import/rollback, routed engine arguments and per-service Settings UI). Observed before the review: focused suites green, the full JVM suite green (27 suites / 291 tests, no failures or errors), `:app:compileDebugAndroidTestKotlin` green and `:app:assembleDebug` green. The pre-existing global `files/cookies/cookies.txt` is still untouched and is not read or used as a fallback.

**L6 - 2026-12-15** - Native review `review-0988b83de5cadd6b` ran with risk, resilience, readability and reliability lenses after user consent. Risk found nothing. Resilience reported CRITICAL `R4-1`: `SettingsScreen` held `importTarget` in plain `remember`, so activity recreation while the document picker was open dropped the selected file silently; the refuter corroborated it. The bounded correction is commit `d5b5806`: `importTarget` now uses `rememberSaveable`. The targeted validator confirmed both the original criterion and no correction regression; `:app:testDebugUnitTest` stayed green. Review was approved and acknowledged with authority burned for target `sha256:0e32fea063a0e2d8b299d85e4f6db9abb9c4c56b743f85c54b13b0947d643ddf`.

**L7 - 2026-12-15** - Approved advisory findings stay as separate later work, not a reason to reopen this candidate: rollback restore failures are swallowed while the backup is deleted (`R2-1`, `R3-002`); `clear` resets its cache/deletes the backup on a failed target delete and `onClearCookies` ignores the Boolean result (`R3-003`, `R2-6`); KDoc/naming precision (`R2-2`, `R2-3`); `importedAtEpochMillis` currently reports filesystem modification time (`R2-4`); duplicated service-row default mapping (`R2-5`); exact `MAX_JAR_BYTES` boundary untested (`R3-004`). These warnings are tracked for the remaining Paso 6 isolation/regression work, where any new source change gets its own assessment.

**L8 - 2026-12-15** - OpenCode relay note: a first-contact lens relay permanently reserves its `opencode-dispatch/<sha256(revision NUL target NUL lens)>` slot, so a completed-but-unsubmitted reviewer Task cannot be relaunched (`lens_already_in_progress`). The three completed reviewer JSON objects were recovered from their OpenCode child sessions and admitted with the exact collect-token `review capture-result --input` bindings; preflight and capture both succeeded. No review state was edited by hand.
