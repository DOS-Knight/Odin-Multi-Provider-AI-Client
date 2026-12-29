# Test report

## CURRENT (second audit pass): the only numbers that count
Command: `bash tools/verify-pure-logic.sh` (Kotlin compiler bundled with Gradle + a JUnit shim; **not** a Gradle build).
Result: **210 executed, 210 passed, 0 failed.** `app/src/test` contains **236** `@Test` methods in 14 files; the other **26** (ProviderAdaptersTest 18, AdvancedAdaptersTest 8) need OkHttp/MockWebServer and were **not executed**. The script now fails (non-zero exit) if any class or per-class count differs from the sources, if executed + not-run != total, or if a Gradle/Kotlin install cannot be found.
New in this pass: NativeCallTest (7: cancellation waits for native work, repeated cancel, double completion, serial worker, cleanup ordering) and BoundedCopyTest (5: real byte limit on unknown size, exact-limit, cancellation between chunks).
Project size (counted from the ZIP): 88 Kotlin files = 74 in `app/src/main` + 14 in `app/src/test`; no `androidTest`.
**Not executed (environment):** `./gradlew test`, `:app:testDebugUnitTest`, lint, Room/migration tests, instrumented/UI tests, any device check, OCR recognition accuracy. Pure tests do not prove that Compose, Room, Hilt, Android APIs or native libraries compile or work. The Tesseract/ML Kit wrappers in `Ocr.kt` are Android code and are exercised only through the pure helpers they use.

# HISTORICAL (superseded; kept for reference only)

# Test report (1.0.0-rc1)

Run: `bash tools/verify-pure-logic.sh` → **160 passed, 0 failed**. `app/src/test` has 186 `@Test` methods: 160 run, 26 not run (ProviderAdaptersTest 18 + AdvancedAdaptersTest 8 need OkHttp/MockWebServer). New: OcrPlanTest (9), VideoFramePlanTest (7), LocalizationTest (5; reads the real `res/values*/strings.xml`).
**Not executed / not possible here:** Gradle unit-test task, Room database and migration tests (need Android + generated schemas), instrumented/UI tests, lint, any on-device or emulator check (dark/light, Persian RTL, screenshots), OCR recognition quality, TTS/STT/foreground-service behaviour, PDF rendering.

v0.9.0: same 146 passing pure-logic tests (172 total, 26 need OkHttp/MockWebServer); no new tests (UI-only changes, not unit-testable here). The v0.8.0 notes follow.

v0.8.0 run of `bash tools/verify-pure-logic.sh`: **146 passed, 0 failed**; `app/src/test` has 172 `@Test` methods = 146 run + 26 not run (need OkHttp/MockWebServer). New class: VideoFramePlanTest (7). The Android video extractor/dialog, the speech-start fix, and everything else Android-specific are untested. The older v0.7.0 section follows.

## Environment limits (exact)
No Android SDK; Maven, Google Maven, the plugin portal and services.gradle.org refuse connections from the sandbox (HTTP 403). Gradle sync, compilation of any Android/Compose/Room/Hilt/OkHttp code, Android unit tests, instrumented/UI tests, an emulator and any real provider call were **impossible and not performed**. Passing pure-Kotlin tests do not prove the Android app compiles.

## Actually run
Gradle 8.14.3's bundled Kotlin compiler compiled the dependency-free files and a JUnit shim ran the tests: `bash tools/verify-pure-logic.sh`.

Result: **139 passed, 0 failed.** Classes: BidiText, SseParser, FreePolicy, ErrorMapping, Markdown, MiniJson, CustomRest, DocExtract, DocPacker, ImageMath, Prompt, AutoModel, Backup, SpeechText, AppLanguages, SpeechLang, WindowSize, UrlPolicy (new in 0.5.0, 5 tests), SyntaxHighlight (0.5.0, 7 tests), MathParser (new in 0.6.0, 10 tests: fractions, scripts incl. Unicode script tables, roots, greek/operators, matrices, \\left/\\right, unsupported syntax reported, malformed input never throws), MarkdownMath (7 tests: display/inline math, currency not math, math inside code blocks, unterminated math) SpeechMath (2 tests), BackupOrganization (new in 0.7.0, 10 tests: folders/archive/bookmarks round trip, v1 files still decode, SKIP never overwrites, COPY remaps folder/conversation/message/bookmark, dangling folder dropped, bookmark of an existing message kept, bookmark without message dropped, no duplicate bookmark, no secrets) and LevelMeter (4 tests: dBFS scale, monotonic, bounded history).

**Count reconciliation (corrected in 0.7.0; the 0.6.0 report quoted a stale "132" that predated the math tests):** `app/src/test` contains 165 `@Test` methods. 26 (ProviderAdaptersTest 18, AdvancedAdaptersTest 8) need OkHttp/MockWebServer and are **not run** here; the other 139 are run, each class exactly once. `tools/verify-pure-logic.sh` now prints a per-class count, refuses duplicate class arguments and ends with a `reconcile:` line (total, not run, expected run) that must equal `passed+failed`. The shim's assertions take no message argument.

Also run: string-key and placeholder parity across the six languages (`tools/gen_strings.py`, 371 keys), every `R.string.*` reference resolves, brace/paren balance of changed files, XML well-formedness.

## Written but NOT executed
`ProviderAdaptersTest.kt`, `AdvancedAdaptersTest.kt` (need OkHttp, kotlinx-serialization, MockWebServer).

## Also checked (not unit tests)
The 2→3 (bookmarks) and 3→4 (archive/folders) migration SQL was executed in plain SQLite, twice (idempotency), including a cascade-delete check and a check that existing rows keep their values. This is *not* a Room migration test.

## Not covered at all
Math layout (MathView), bookmarks/folders/archive UI, the speech service, notification, media session and audio focus, recorder pause and level bars, navigation, Room DAOs and migrations (no v1 schema exists to test against), DataStore, Keystore, ViewModels, all Compose UI, the speech player and `TtsController` on a real engine, RTL rendering on a device, camera/gallery/recording/STT on hardware, PDF/image processing with real libraries, real provider calls, performance of the liquid-glass effects.
