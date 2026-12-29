# AURA AI audit report (second audit, latest)

**Environment:** no Android SDK; services.gradle.org, dl.google.com, Maven Central and jitpack.io refuse connections (HTTP 403). None of `./gradlew clean`, `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug` could be run; there is no Gradle output to quote. What ran: `bash tools/verify-pure-logic.sh` -> **210 executed / 210 passed / 0 failed; 26 not executed** (need OkHttp/MockWebServer); total 236 `@Test`. Project: 88 Kotlin files (74 main + 14 test); the earlier "85 main sources" figure was wrong (85 was the total at that time, tests included).

## 1. Tesseract4Android
* Latest upstream release is **4.9.0** (Tesseract 5.5.1, adds `getConfidentText`); **4.8.0** added 16 KB page-size support. Project upgraded 4.7.0 -> 4.9.0 in `gradle/libs.versions.toml`. The `TessBaseAPI` package (`com.googlecode.tesseract.android`) and the calls used (`init(String,String)`, `setImage(Bitmap)`, `getUTF8Text`, `stop`, `recycle`) are not listed among breaking changes, but this was **not compiled**.
* Coordinate: `cz.adaptech.tesseract4android:tesseract4android:4.9.0`, repository `https://jitpack.io`, declared once in `settings.gradle.kts` as `exclusiveContent` (group-restricted; `FAIL_ON_PROJECT_REPOS` kept). Other projects use the same coordinate this way, but **resolution was not verified**.
* **JitPack risk (known):** another project reported Gradle failing with "Could not find com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.9.0" after the upstream tag 4.9.0 was moved (commit "Use custom build command for JitPack", Feb 2026) and JitPack's rebuild failed that day. Adding JitPack therefore does not guarantee resolution. Mitigations in the project: (a) the repository filter also admits JitPack's default group `com.github.adaptech-cz.Tesseract4Android` (alternative coordinate noted in the catalog); (b) **vendored fallback**: if `app/libs/tesseract4android-4.9.0.aar` exists it is used instead of JitPack (`app/build.gradle.kts`), so a JitPack outage cannot block a build (obtain the AAR from a successful build of the upstream tag and check its licence, Apache-2.0).
* **ABI / 16 KB:** no `abiFilters` are set, so all four ABIs ship. 64-bit libraries from 4.8.0+ are 16 KB aligned per the release notes; upstream issue #79 reports that the **32-bit** libraries of 4.9.0 (armeabi-v7a, x86) are still 4 KB aligned. Google Play's 16 KB rule applies to 64-bit devices, so this should not block Play, but it is unverified: check `lib/` in APK Analyzer. If you want to be strict, add `ndk { abiFilters += listOf("arm64-v8a", "x86_64") }` (drops 32-bit-only devices). ML Kit 16.0.1 is reported as 16 KB aligned by third parties; also unverified.
* R8: the previous keep rule named the Maven group (`cz.adaptech.tesseract4android`), which is not a Java package. Corrected to `-keep class com.googlecode.tesseract.android.** { *; }`, the package the code actually imports (`TessBaseAPI`); the JNI layer calls back into it by name.

## 2. OCR fixes (source, unverified on device)
| Problem | Cause | Fix |
|---|---|---|
| Tesseract cancel not prompt / unsafe | `invokeOnCompletion` on the coroutine Job ran when the Job completed, i.e. after the blocking native call; the call ran on `Dispatchers.Default`; the engine could be recycled while native code ran | `SerialWorker`: one dedicated thread creates, uses and recycles the `TessBaseAPI`. `awaitSettled` calls `stop()` the moment the caller is cancelled, then keeps waiting (non-cancellable) until the native call returned, then rethrows `CancellationException`. `close()` queues `recycle()` behind all submitted work. One instance per run, never reused after `stop()`; a `Mutex` allows one OCR run at a time. |
| ML Kit bitmap use-after-recycle | `suspendCancellableCoroutine` returned on cancellation while the Task kept running; caller's `finally` recycled the bitmap | `awaitSettled` for ML Kit too: the Task's completion listener only completes a deferred (cannot resume a cancelled continuation) and the caller is released only after the Task finished, then the recognizer is closed |
| PDF/image size limit bypass | limit checked only against the provider-reported size; `copyTo` unbounded | `BoundedCopy` counts real bytes, stops at the limit, checks cancellation between 64 KB chunks; partial files deleted; same for images (now staged and decoded from a file) and traineddata |
| PDF descriptor leak | `PdfRenderer.close()` does not close its descriptor | `ParcelFileDescriptor.use { }` around the renderer |
| Import not atomic | `renameTo` with delete fallback | `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`; `.part` deleted in `finally` |
| Language advertised without data | chips looked identical | chips show check (ready) or download (needs data) + legend; corrupted data gives a dedicated message |
Verified by pure tests: cancellation ordering, repeated cancel, double completion, serial execution, cleanup after in-flight call, byte limits (12 tests). Not verified: the Android wrappers themselves and OCR accuracy (no recognition test was run).
Import review: `fas`/`ara`/`rus.traineddata` map to Persian/Arabic/Russian (`OcrPlan`, tested); files live in `filesDir/tessdata`; Tesseract `init` receives `filesDir` (the parent of `tessdata`); name, empty and 150 MB limits validated; readiness checked before every run.

## 3. Lint
`abortOnError=false` and `checkReleaseBuilds=false` did hide errors from every build. Now `abortOnError=true`, `checkReleaseBuilds=true`, warnings reported but not fatal, intentional exceptions only in `app/lint.xml` with reasons (cleartext for LAN servers). Lint has never run on this code, so the first run may report errors that now fail the build; fix them rather than relaxing the config.

## 4. Other fixes this pass
DataStore corruption now resets to defaults (and IO errors on read emit defaults) instead of crashing every settings read; provider error bodies are capped at 64 KB (`peekBody`) so a huge HTML error page cannot exhaust memory; `CancellationException` rethrown in `DataViewModel`; racy `!!` removed in `selectAssistant`; Settings navigation uses `Routes.*` constants; stale OCR comments corrected; test script made portable (see below).

## 5. Test script
`tools/verify-pure-logic.sh` finds Gradle libs via `GRADLE_LIB`, `GRADLE_HOME`, `gradle` on PATH, `/opt/gradle-*`, or `~/.gradle/wrapper/dists`; prints an actionable error (exit 2) if the Kotlin compiler, stdlib, coroutines jar or JDK is missing; compiles every test file except the two OkHttp suites; compares executed classes and per-class counts with the sources (exit 3), executed + not-run with total (exit 4) and passed with executed (exit 5). Tested here: success path, and the missing-Gradle error path.

## Status table
| Area | Status | Notes |
|---|---|---|
| Gradle and build | BLOCKED | not run; JitPack group fix + fallback in place |
| Dependencies | BLOCKED | no repository access; 4.9.0 existence confirmed from upstream release notes only |
| Kotlin source | PARTIAL | static checks only (imports, packages, brackets, string refs) |
| Database | PARTIAL | idempotent migrations, no destructive fallback; schemas never exported, no migration tests |
| AI providers | PARTIAL | 26 MockWebServer tests not run; error-body cap added |
| Chat and history | PARTIAL | not run |
| UI and navigation | PARTIAL | routes consistent; not rendered |
| Localization | PASS (static) | 527 keys per language file + 4 untranslatable creator keys in en; parity test passes |
| RTL/LTR | PARTIAL | not rendered |
| TTS / Speech recognition | PARTIAL | not run |
| OCR | FIXED (source) / PARTIAL | lifecycle bugs fixed and helpers tested; Android wrappers uncompiled; accuracy unmeasured |
| File processing | PARTIAL | limits enforced for OCR inputs; other formats not re-audited line by line |
| LaTeX and Markdown | PARTIAL | parser tested; layout unseen |
| Security | PARTIAL | unchanged posture; dependency CVEs not checkable |
| Performance | PARTIAL | not profiled |
| Tests | PARTIAL | 210/210 pure tests pass; 26 not run; no Room/ViewModel/UI tests |

## Remaining limitations
Nothing compiled or run on Android; JitPack availability unverified; 32-bit native alignment unverified; no Room schemas/migration tests; no OCR accuracy test; Dana licence; no release signing.

## Android Studio steps
Open `AURA-AI`, sync (needs Google Maven, Maven Central, JitPack, Gradle), then `./gradlew clean :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`, commit `app/schemas/*.json`, check `lib/` alignment in APK Analyzer, import `fas|ara|rus.traineddata` for those OCR languages.

## Real build attempt (user machine) and repair pass

The first real `./gradlew :app:assembleDebug` of AURA-AI-Audited-Final-2 passed `kspDebugKotlin` but FAILED `compileDebugKotlin` with 10 error groups:
1. AuraDatabase.kt: KDoc contained `app/schemas/*.json`; Kotlin block comments nest, so `/*` opened an unclosed comment (also caused the unresolved MIGRATION_* in AppModule.kt). Reworded.
2. Liquid.kt: missing `drawscope.drawOutline` import. Added.
3. BookmarksScreen.kt, ModelDetailScreen.kt: missing `material3.Icon` import. Added.
4. MemoryPromptScreens.kt: `categoryColor` read a composable getter; marked `@Composable` (all callers are composable).
5. AuraNav.kt: `slideIntoContainer`/`slideOutOfContainer` are members of `AnimatedContentTransitionScope`, not importable. Imports removed.
6. ProvidersScreen.kt: missing `ui.draw.clip` (and `foundation.background`) imports. Added.
7. SettingsScreen.kt (Typography Lab): composable `MaterialTheme.typography` read inside a plain local fun; hoisted into a `val` in the composable body.
8. RecorderScreen.kt: `LiveRegionMode.Off` does not exist; replaced by a conditional modifier using `Polite`.

Earlier "static checks" did not model nested comments, Compose imports or composable context. `tools/static_check.py` now does (heuristic, not a compiler). The project is still NOT confirmed to build; further errors may surface in later compiler phases.
