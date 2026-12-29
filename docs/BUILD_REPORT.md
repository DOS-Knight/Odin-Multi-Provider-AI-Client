# Build report

## CURRENT (second audit pass)
**Build status: NOT built.** `./gradlew clean`, `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug` were **not run**: the sandbox has no Android SDK and connections to services.gradle.org, dl.google.com, Maven Central and jitpack.io are refused (HTTP 403). This is an environment failure; no project compile result exists.
What did run: `bash tools/verify-pure-logic.sh` -> 210 passed / 0 failed / 26 not run (see TEST_REPORT); XML well-formedness; every `R.string.*` resolves; brackets balance; all `com.aura.ai.*` imports resolve.
Dependency changes this pass: `tesseract4android` 4.7.0 -> **4.9.0** (JitPack, group-restricted); vendored-AAR fallback `app/libs/tesseract4android-4.9.0.aar`; lint now fails on errors (see `app/lint.xml`). Unverified: that JitPack serves 4.9.0 (the tag was moved once upstream, see AUDIT_REPORT), 16 KB alignment of the 32-bit libraries, and all Android API usage listed below.
Versions: 1.0.0-rc1 / versionCode 9.
Unchecked Android API use (first things to check on a real build): `Modifier.animateItem()`, `FlowRow`, `HorizontalPager`, `animateDpAsState`, extended icons, Room `@Query` returning `ConversationPreview`, Tesseract4Android `TessBaseAPI` (`init`, `setImage`, `utF8Text`, `stop`, `recycle`), ML Kit `TextRecognition.getClient`, `PdfRenderer`, `Files.move(ATOMIC_MOVE)`.

# HISTORICAL (superseded; kept for reference only)

# Build report (current: 1.0.0-rc1)

## 1.0.0-rc1 — what was actually attempted
* Re-probed the environment: `services.gradle.org`, `dl.google.com`, `repo.maven.apache.org`, `maven.google.com` all refused (HTTP 403 from the session proxy); no Android SDK, no `android.jar`, no cached AndroidX/ML Kit artifacts in `~/.gradle`. `./gradlew clean`, `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug` and lint were therefore **not run**. No APK exists. Gradle 8.14.3 is installed in `/opt/gradle-8.14.3`, but it cannot resolve plugins or dependencies offline.
* Run instead: `bash tools/verify-pure-logic.sh` (Kotlin compiler + JUnit shim): 160 passed, 0 failed, 26 not run (need OkHttp/MockWebServer).
* Static: bracket balance, `R.string` resolution, six-language parity (423 each; enforced by LocalizationTest), XML well-formedness.
* New dependencies (unresolved here): `com.google.mlkit:text-recognition:16.0.1`, `text-recognition-chinese:16.0.1`. If a version does not resolve, pick the current release from Google Maven.
* First thing to do on a real machine: `./gradlew clean :app:compileDebugKotlin`, fix compile errors in the files touched since 0.6.0 (see README "additions" sections), then `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`; commit `app/schemas/*.json` and then add Room migration instrumented tests.

## 0.9.0 — UI pass (static only)
**Build status: NOT built** (no Android SDK; Gradle/Google Maven blocked). Pure-logic tests: 146 passed, 0 failed (unchanged; no pure code changed). Static checks: bracket balance, string references, six-language key parity (411 each). No emulator or screenshots, so there is **no visual verification**; Compose code in this release has never been compiled. Run `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug` and fix any compile errors in the files listed in the README first.

## 0.8.0 — video frames, speech-start fix (static only)

**Build status: NOT built** (no Android SDK; `services.gradle.org` and `dl.google.com` return 403). Run `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug`, then commit the generated `app/schemas/*.json`.
Changed: `core/video/FramePlan.kt` (+ `VideoFramePlanTest`, 7 tests), `media/VideoFrames.kt`, `presentation/chat/VideoFramesDialog.kt`, `ChatViewModel` (video state), `ChatScreen` (attach entry), `AttachmentRepository.frameDraft/draftsDir`, `TtsController.speak` (service now starts after state is published), 8 new strings in six languages (406 each).
Not done: OCR, visual redesign of non-chat screens, new LaTeX environments, provider-management changes.


## 0.7.0 — organisation, backup, voice (static only)

**Build status: NOT built.** `services.gradle.org` and `dl.google.com` still return 403 and there is no Android SDK, so `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug`, lint and Room's `MigrationTestHelper` could not run. **No APK exists.** Pure-logic suite: 139 passed, 0 failed (165 test methods exist; 26 need OkHttp/MockWebServer).

Changed: Room v4 (`FolderEntity`, `FolderDao`, `archived`/`folderId`, `MIGRATION_3_4`, DI); `ChatRepository`/`ChatViewModel` (archive, folders); History screen rewrite; backup format v2 (`BackupCodec`, `ImportPlanner`, `BackupRepository`); `LevelMeter` + recorder pause/resume/levels + `RecorderScreen`; `TtsController` audio focus + `preview`; `SpeechPlaybackService`, `ic_stat_speech`, manifest permissions/service; notification-permission request; 29 new strings × 6 languages (398 keys each); versionName 0.7.0 / versionCode 6.

Risks to check first on the first real build: Room KSP for `FolderDao` as an abstract class with an `open` `@Transaction` method; hand-written `folders` DDL vs Room's generated schema; `Notification.MediaStyle` / `MediaSession` framework APIs; `startForeground` with `FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK` and the API 34 permission; Hilt injection into the service; `AudioFocusRequest` use from a non-main thread; Compose `Canvas` imports in `RecorderScreen`.

Audit scope: brace/paren balance of all 64 Kotlin files (one known false positive in MiniJson.kt from the checker's character-literal handling), all `R.string.*` resolve, six-language parity, XML well-formed. Not done: a full line-by-line compile audit, security/performance audit beyond what earlier phases covered.

## 0.6.0 — math, bookmarks, smarter scrolling (static only)

**Build status: NOT built** (no Android SDK; Gradle/Maven hosts return 403). Pure-logic suite: 125 passed, 0 failed. Android build, lint, instrumented tests and APK: **not executed, no APK exists.**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug`, then commit `app/schemas/*.json`.

New/changed: `core/text/MathParser.kt`; `presentation/common/MathView.kt`; `Markdown.kt` (Block.Math, Span.math); `MarkdownView.kt`; `SpeechText.kt` (math read from linear form); Room v3 (`BookmarkEntity`, `BookmarkRow`, `BookmarkDao`, `MIGRATION_2_3`, DI); `ChatViewModel` (bookmarks + jump); `BookmarksScreen.kt`; `ChatScreen.kt` (scroll-follow rules, jump-to-latest, bookmark action, overflow menu, drawer link); `AuraNav.kt` (route); 7 new strings × 6 languages (378 keys). versionName 0.6.0 / versionCode 5.

Risks to check first: Room KSP on `BookmarkRow` (`@Embedded` + aliased column), schema validation of the hand-written `bookmarks` DDL, `Icons.Default.Bookmarks/BookmarkBorder/KeyboardArrowDown` availability, `Modifier.drawBehind` brackets/radical in `MathView`, `derivedStateOf` scroll logic in `ChatContent`.

Audit scope this round: brace/paren balance of every touched file, every `R.string.*` resolves, six-language key parity, test-count reconciliation. A full line-by-line compile audit of all 62 source files was **not** repeated.

## 0.5.0 — review fixes, chat polish, syntax highlighting, speech player (static only)

**Build status: NOT built** (no Android SDK; services.gradle.org, dl.google.com and Maven Central return 403). Pure-logic suite: 106 passed, 0 failed.

Run on your machine, in this order: `./gradlew :app:compileDebugKotlin` → `./gradlew :app:testDebugUnitTest` → `./gradlew :app:assembleDebug`. Afterwards commit the generated `app/schemas/*.json`.

Changed:
- Live system-animation detection (`rememberSystemAnimationsOff`, ContentObserver) instead of a one-off read in Theme.
- Touch targets: switch rows (toggleable, 48dp), settings accent swatches and choices, chat model selector (whole title block), attachment chips, attachment-remove badge, send/stop (44dp visual, 48dp hit area). Keyboard focus ring added to `pressGlow`.
- Chat message list and composer limited to `maxContentWidth()` and centred; backgrounds stay full width.
- Network: `UrlPolicy` + `ChatClient.guard` refuse credentials over remote `http://`; `network_security_config.xml` forbids cleartext to well-known provider domains and allows it for LAN; Providers screen shows a warning; SSL redirects not followed.
- Room: MIGRATION_1_2 made idempotent (`PRAGMA table_info` checks). **Limitation:** no v1 schema JSON ever existed, so it is unverified and no migration test was written.
- `core/text/SyntaxHighlight.kt` + `MarkdownView` highlighted, selectable code blocks.
- `TtsController` rewritten around a flat list of paragraph items (pause, resume, previous, next, rate, pitch, voice) with a `playback` state flow; new `SpeechPlayer.kt`.
- Six languages: 10 new strings (371 keys each).
- versionName 0.5.0, versionCode 4.

Risks to check first on the first real build: `SpeechPlayer` icons (`Tune`, `RecordVoiceOver`, `SkipPrevious/Next` from material-icons-extended), `LinearProgressIndicator(progress = { })` overload, `Modifier.minimumInteractiveComponentSize()` placement, `TextToSpeech.voices` / `isNetworkConnectionRequired` use, `SelectionContainer` inside `LazyColumn` items.

Not done in 0.5.0 (see checklist): math rendering, OCR, video frames, folders, bookmarks, recording waveform/pause, background playback service, notification controls, audio focus, full redesign of the non-chat screens.

# Build report (v0.2.1, toolchain realignment)
## 0.2.1: Kotlin metadata mismatch fix
Cause: Kotlin/KSP/Compose-compiler were pinned at 2.0.21 while the resolved Compose runtime and kotlin-stdlib were built with Kotlin 2.2.x (metadata 2.2.0), so KSP failed in `:app:kspDebugKotlin`. Fix: everything now comes from `gradle/libs.versions.toml` and moves together.

| Item | Was | Now |
|---|---|---|
| Kotlin (android, compose-compiler, serialization plugins) | 2.0.21 | 2.2.20 |
| KSP | 2.0.21-1.0.28 | 2.2.20-2.0.4 (KSP2, built for Kotlin 2.2.20) |
| AGP | 8.7.3 | 8.11.1 (highest AGP Kotlin 2.2.20 officially supports) |
| Gradle | 8.10.2 | 8.14.3 |
| compileSdk | 35 | 36 (required by current AndroidX); targetSdk stays 35 |
| Compose BOM | 2024.10.01 | 2025.09.00 (Compose 1.9, Material3 1.4.0) |
| Hilt / hilt-navigation-compose | 2.52 / 1.2.0 | 2.58 (built on Kotlin/KSP 2.2.20) / 1.3.0 |
| Room | 2.6.1 | 2.8.4 |
| Navigation, lifecycle, activity, core | 2.8.4, 2.8.7, 1.9.3, 1.15.0 | 2.9.5, 2.9.4, 1.11.0, 1.17.0 |
| kotlinx-serialization / coroutines | 1.7.3 / 1.9.0 | 1.9.0 / 1.10.2 |
Also: `kotlinOptions {}` (an error in Kotlin 2.2) replaced by `kotlin { compilerOptions { jvmTarget } }`; `resourceConfigurations` replaced by `androidResources.localeFilters`.

**Not verified:** no Gradle run was possible here (services.gradle.org, Google Maven and Maven Central return 403 from this sandbox), so these coordinates were chosen from release notes found by web search, not resolved. A version that does not exist would show as "could not resolve" on sync. Hilt 2.58's own Gradle/AGP minimums were not checked; if it complains, 2.57.2 is the fallback.

# Previous report (v0.2.0)
* **APK: not built. Gradle sync: not run.** No Android SDK; Maven Central, Google Maven and the Gradle plugin portal are blocked (HTTP 403). No build was attempted beyond the pure-Kotlin compile below.
* Configured: AGP 8.7.3, Kotlin 2.0.21 (+Compose compiler, serialization, KSP 2.0.21-1.0.28), Hilt 2.52, Room 2.6.1, compileSdk/targetSdk 35, minSdk 26, JDK 17, Compose BOM 2024.10.01, pdfbox-android 2.0.27.0, exifinterface 1.3.7. Not resolved by Gradle.
* New in this version: CAMERA + RECORD_AUDIO permissions (both optional hardware), FileProvider `${applicationId}.files`, `<queries>` for speech/TTS, ProGuard rules for pdfbox.
* Missing from the repo: `gradle-wrapper.jar`/`gradlew` (Android Studio creates them), release signing, Inter/JetBrains Mono fonts.
* Expect compile errors on first sync in the ~4,500 lines of Android code that no compiler has seen (Compose, Room, Hilt, OkHttp, kotlinx-serialization usage), plus possible lint warnings for deprecated icons. Room's v1→v2 migration SQL and column defaults are unverified.

## 0.2.2 — compile-error audit (static only)

**Build status: `compileDebugKotlin`, `testDebugUnitTest` and `assembleDebug` were NOT run.** The sandbox has no Android SDK and blocks services.gradle.org, dl.google.com and Maven Central. Nothing here is a build result.

Fixed:
- `ChatScreen.kt`: missing `rememberSaveable` import; `items` parameter/local names shadowing LazyColumn `items`; `CircularProgressIndicator` progress lambda now null-safe.
- `ModelDetailScreen.kt`: missing `dp` import. `StartScreens.kt`: missing `Icon` import.
- `AuraNav.kt`: every screen call uses named arguments (a trailing lambda binds to the defaulted `vm` parameter); `ChatViewModel` is scoped to the CHAT back-stack entry.
- DAO `default()` renamed to `getDefaultAssistant()` (Java keyword); all call sites updated.
- `Voice.kt`: `SpeechInput.onError` recursed into itself (StackOverflow); `AudioPlayer` completion listener called `MediaPlayer.stop()` instead of its own `stop()`.
- Camera-permission denial now shows a message (`err_permission`, en + fa).
- Added `gradlew`, `gradlew.bat` and `gradle-wrapper.jar`, generated by the Gradle 8.14.3 `wrapper` task.

Verified here: 83/83 pure-logic tests (`tools/verify-pure-logic.sh`); all screen signatures vs call sites; string keys en/fa; XML well-formed.

Run on your machine: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug`

## 0.3.0 — languages + About (static only)

**Build status: still NOT built** (no SDK/Gradle access here). Pure-logic suite: 92 passed, 0 failed (`bash tools/verify-pure-logic.sh`).

- New: `core/i18n/AppLanguages.kt`, `core/text/SpeechLang.kt`, `presentation/start/LanguageSelectScreen.kt`, `tools/gen_strings.py`, `tools/i18n/{ru,zh,fr,ar}.txt`, `res/values-{ru,zh,fr,ar}/`.
- Changed: `SettingsStore` (languageChosen; existing installs count as chosen), `StartScreens` (StartTarget routing; seeding only after the language is chosen), `AuraNav` (LANGUAGE_PICK route), `Seeder` (built-ins in the chosen language), `SettingsScreen` (language list, six STT languages, About + 2AR), `Theme` (Dana also for Arabic), `Voice.kt` (per-paragraph TTS language), `locales_config.xml`, `localeFilters`.
- To add a language: add `tools/i18n/<code>.txt`, an entry in `LANGS` (gen_strings.py), `AppLanguages.all`, `locales_config.xml`, `localeFilters`; run `python3 tools/gen_strings.py`.
- Unverified: Compose/AppCompat behaviour of per-app locale on API < 33; TTS voice switching between segments on real engines; Dana glyph coverage for Arabic.

## 0.4.0 — design system + liquid glass (static only)

**Build status: NOT built** (no Android SDK / blocked Gradle). Pure-logic suite: 94 passed, 0 failed.

- New: `design/Liquid.kt`, `design/Dimens.kt`, `core/ui/WindowSize.kt`, `drawable/ic_launcher_{bg,monochrome}.xml`.
- Changed: `design/Theme.kt` (full type scale, shared liquid clock, system animations-off), `design/Components.kt` (press feedback, 48dp targets, field min height, `GlassCard(liquid=)`), `ScreenScaffold` (max content width), `AuraNav.kt` (transitions), Splash/Language/About (logo, liquid surfaces), `ic_launcher_foreground.xml`, adaptive icon, licenses list (Dana row).
- Risks to check first on the first real build: `SweepGradientShader.setLocalMatrix`, `PathParser().toPath()`, `NavHost` transition lambdas, `ContextCompat.registerReceiver` flags, `clickable(indication = null)` usage.
- Performance: the liquid clock is read only in the draw phase (no recomposition) and drives only the few surfaces that use `liquid`; measure on a low-end device before adding it to more surfaces.
