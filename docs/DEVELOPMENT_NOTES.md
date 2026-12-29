# Development notes (formerly the root README)

This is the detailed engineering history that used to be the project README. The current README is `../README.md`. Statements about "never built" refer to the authoring environment at the time; see `../docs/TESTING.md` for the current verification status.

# Odin (formerly AURA AI)

Premium, provider-independent AI assistant for Android (Kotlin · Jetpack Compose · Room · Hilt).
No Odin account, no proprietary backend, no analytics. You bring your own API provider and key.

> **Status: 1.0.0 candidate (final polish) — feature-complete source, NOT built by Gradle.** There is no Android SDK and Gradle/Maven/Google hosts are blocked (HTTP 403) in the environment this was written in,
> so the Android code has **never been compiled or run on a device**, and no APK exists. Only the dependency-free logic was compiled and tested (210 tests executed and passing, 26 more need OkHttp/MockWebServer and were not run).
> Labels used in the docs: *implemented in source* · *functionally verified* (pure logic only) · *not verified on a device* · *unsupported by the chosen technology*.
> See `docs/FEATURE_CHECKLIST.md`, `docs/BUILD_REPORT.md`, `docs/TEST_REPORT.md`.

> **Dependency note:** Tesseract4Android is resolved from JitPack (declared in `settings.gradle.kts`, limited to its own group). See `docs/AUDIT_REPORT.md` for the audit, the root cause of the earlier "Could not find" error and Android Studio steps.

## Setup
1. Install Android Studio (Ladybug 2024.2+ or newer) with Android SDK 36 and JDK 17.
2. Open this folder (`File ▸ Open`) and let Gradle sync. The Gradle 8.14.3 wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`) is included.
3. Run the `app` configuration on a device/emulator (API 26+), or from a terminal:
   `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug`
4. Because no compiler has seen the Android code yet, expect to fix a few compile errors or unresolved dependency versions on the first sync (see `docs/BUILD_REPORT.md`).

## First use
Drawer ▸ **Providers** ▸ **+** ▸ pick a preset (or fill in manually) ▸ paste your key ▸ **Test connection** ▸ **Save** ▸
(optional) **Browse models** to choose a model ▸ back to chat ▸ send a message.

## Provider configuration guide
| Protocol (`provider_type`) | Base URL example                                                                                                                                                                                                              | Auth sent                                     | Notes                                                                                                                                                                                                                          |
|----------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `openai_compatible`        | `https://api.openai.com/v1`, `https://openrouter.ai/api/v1`, `https://api.groq.com/openai/v1`, `https://api.deepseek.com/v1`, `https://api.mistral.ai/v1`, `https://api.together.xyz/v1`, LM Studio `http://<LAN-IP>:1234/v1` | `Authorization: Bearer <key>`                 | Calls `POST {base}/chat/completions`, models via `GET {base}/models`. OpenRouter returns pricing/context/modalities.                                                                                                           |
| `anthropic`                | `https://api.anthropic.com/v1`                                                                                                                                                                                                | `x-api-key` + `anthropic-version: 2023-06-01` | `POST {base}/messages`; `max_tokens` defaults to 4096 (API requires it).                                                                                                                                                       |
| `gemini`                   | `https://generativelanguage.googleapis.com/v1beta`                                                                                                                                                                            | `x-goog-api-key`                              | `…/models/{model}:streamGenerateContent?alt=sse`.                                                                                                                                                                              |
| `ollama`                   | `http://<host>:11434`                                                                                                                                                                                                         | optional Bearer                               | `POST /api/chat` (NDJSON stream), models via `/api/tags`. On a phone, use the PC's LAN IP, not `localhost`.                                                                                                                    |
| `openai_responses`         | `https://api.openai.com/v1`                                                                                                                                                                                                   | Bearer                                        | `POST {base}/responses` (`input`, `instructions`), SSE `response.output_text.delta`.                                                                                                                                           |
| `custom`                   | any                                                                                                                                                                                                                           | none / bearer / header / query                | You define endpoint, method, JSON body template (`{{model}}`, `{{prompt}}`, `{{messages_json}}`, …), reply path (e.g. `choices[0].message.content`), optional stream path (SSE/NDJSON). No model list: test sends a real ping. |

Auth mode per provider (default / bearer / custom header / none) is configurable for the built-in protocols too.

Arbitrary websites are not automatically compatible: a provider needs a documented HTTP API and a supported auth scheme.
Custom headers go one per line as `Name: value`. Plain HTTP is allowed only for localhost / private-network addresses (LAN Ollama, LM Studio). Saving or sending credentials to a public host over `http://` is refused (`core/net/UrlPolicy.kt`, `network_security_config.xml`); use `https://` for anything remote.

**Model IDs are never guessed.** Presets leave the model blank; pick one from the live model list or type it.
**Free-only mode** (Settings) blocks a request unless the model is confirmed free (price 0 reported by the provider, or `:free` suffix)
or the provider is local (Ollama / private-LAN host). Unknown price = blocked. There is no hidden-paid fallback.

**Security:** API keys are encrypted with an Android-Keystore AES-256-GCM key before being written to Room and are never logged
(no HTTP logging interceptor is installed). A key typed into any client app cannot be guaranteed unreadable to someone with enough access to the device.

## Architecture
```
presentation/  Compose screens + ViewModels (chat, providers, models, settings, nav)
design/        tokens, Premium Dark / Light palettes, glass modifier, components
domain/model/  ProviderConfig, ChatRequest, ModelInfo, FreePolicy (pure Kotlin)
data/remote/   ProviderAdapter (OpenAI-compat, Anthropic, Gemini, Ollama), SseParser, ChatClient (OkHttp + Flow)
data/local/    Room entities/DAOs (conversations, messages, providers) – schema v4 (`exportSchema = true`; run one build and commit `app/schemas/*.json`)
data/repo/     ChatRepository, ProviderRepository, ModelRepository
data/prefs/    DataStore settings
core/          text (BidiText, Markdown), error (AuraException, HttpErrorMapper), security (CryptoManager)
di/            Hilt module
```
Single Gradle module (`:app`) on purpose. Request flow: `ChatViewModel.send` → `ChatRepository.addUserMessage` (persisted first) →
`generate` (free-only check, placeholder assistant row, stream via `ChatClient`, throttled DB writes) → UI observes Room.
Cancelling stops the HTTP call and keeps the partial text. Failures are stored on the assistant message; earlier history is never touched.
A response left "streaming" by process death is marked interrupted on next launch.

## Fonts
Persian: **Dana Regular** (your file, `res/font/dana_regular.ttf`) – used for Arabic-script runs; only Regular exists, bold is synthesized by Android.
**Inter and JetBrains Mono are NOT bundled** (no network access when this was written): system sans-serif/monospace are used.
To fix: add `inter_*.ttf` / `jetbrains_mono_*.ttf` to `res/font/` and change `LatinFamily` / `CodeFamily` in `design/Theme.kt`.

## Bilingual text
Direction is per paragraph (Unicode first-strong). Code is forced LTR. URLs/e-mails/endpoints/model IDs inside RTL text are wrapped in
Unicode LRI…PDI isolates. Strings are never reversed. Language switch (System + English, فارسی, Русский, 中文, Français, العربية) in Settings; first launch shows a language picker.


## Features (all unbuilt; see the checklist for exact status)
* Splash, onboarding, drawer, history with search, settings hub (appearance, typography incl. line spacing, language, AI, voice, data & privacy, about).
* Attachments: gallery, camera, documents, audio file. Images are downscaled and sent to models not known to lack image input; PDF (pdfbox-android, per-page text with page navigation; scanned PDFs are rejected, no OCR), TXT/CSV/JSON/XML/HTML, DOCX, XLSX. Files live in app storage, Room stores metadata only. Upload progress and cancel. Document text is truncated with an explicit notice at 60k characters.
* Voice: recorder with playback, dictation (Android SpeechRecognizer), read-aloud (TextToSpeech, Markdown stripped, code skipped), audio transcription through an OpenAI-style `/audio/transcriptions` provider you choose.
* Assistants (7 built-in, custom CRUD, per-assistant provider/model/temperature), memory (add/edit/delete/disable, global switch), prompt library (categories, search, favorites, `{{variables}}`, insert into chat).
* Auto Model: uses only known capabilities; Free-only stays strict; latency only from real measurements.
* Backup: export everything / one conversation (JSON) / Markdown; import with validation, skip-or-copy duplicates, single transaction. Backups never contain API keys or attachment files.

## Second audit additions (implemented in source; not built)
* **OCR cancellation and lifetime:** Tesseract runs on its own single thread that creates, uses and recycles the `TessBaseAPI`; cancelling calls `stop()` at once and the caller is released only after the native call has returned (`core/ocr/NativeCall.kt`, tested). ML Kit tasks are awaited to completion even after cancellation, so a bitmap is never recycled while in use. One OCR run at a time.
* **Real size limits:** PDFs and images are staged through a byte-counting copy (`core/io/BoundedCopy.kt`, tested) that stops at `MAX_PDF_BYTES` / `MAX_IMAGE_BYTES` even when the provider reports no size, deletes partial files and honors cancellation; trained import uses the same limit and an atomic move.
* **Tesseract4Android 4.9.0** from JitPack (group-restricted); optional vendored AAR in `app/libs/`. Lint errors now fail the build (`app/lint.xml`). `tools/verify-pure-logic.sh` is portable and fails on count mismatches. DataStore corruption falls back to defaults. See `docs/AUDIT_REPORT.md`.

## Final UI completion (implemented in source; not built, not seen on a device)
* **History:** dedicated screen (`presentation/chat/HistoryScreen.kt`): search with clear button and result count, All / Favorites / folder / Archived chips, date groups (Today, Yesterday, Previous 7 days, Older), cards with last-message preview, folder, model and date, an accent bar plus "Open" chip for the current chat, favourite star, menu (rename, move to folder, archive/restore, delete), delete confirmation, folder create/rename/delete, empty states per context. Previews come from one new read-only Room query (`MessageDao.observePreviews`, no schema change). There is no separate loading state: Room emits quickly and an artificial one would be fake.
* **Bookmarks:** cards with conversation title, message text, role chip, date and remove button; search by message text or conversation title with a count; opens the conversation at the message. Bookmarks of deleted messages/conversations disappear via the existing foreign-key cascade.
* **Model details:** identity header, LTR monospace model id, free / paid / unknown and "runs locally" chips, provider status from saved settings only (enabled, key stored; the real connection is not probed), specification rows where a reported value has a check mark and a missing one is dimmed italic "Not reported" with a question mark, image-input capability from provider-listed modalities only, favourite and Use actions.
* **Typography Lab:** samples for Persian, English, Arabic, Russian, Chinese, mixed Persian/English, numbers and punctuation, endpoints, code and math (rendered by the real Markdown/LaTeX view); preview-only size slider; automatic vs forced LTR vs forced RTL demonstration; each sample states the font actually used (Dana for Arabic-script runs, system fonts otherwise; Inter and JetBrains Mono are not bundled).
* **Onboarding:** five pages (provider, chat and files, voice, assistants/prompts/memory, privacy) with an animated ring illustration (static when "remove animations" is on), step counter, Skip, Back and Next, RTL-aware pager. Nothing connects to anything; finishing without a provider still opens the add-provider screen as before, and no paid provider is required.

## Final polish additions (implemented in source; not built, not seen on a device)
* **Recorder:** state chip (ready / recording / paused), large timer, level meter, round controls (discard with confirmation, start/stop, pause/resume), per-recording cards with play/pause, seek bar and position, transcription progress with cancel, delete confirmation, privacy note (audio leaves the device only when you tap Transcribe).
* **Assistants:** Custom / Built-in sections, cards with icon badge, Default chip and provider·model line; editor with sections, inline validation, temperature slider (or provider default), max-tokens validation; delete confirmation.
* **Memory:** overview with master switch, "how memory works" explanation, cards with per-item switch, add/edit dialog, delete and clear-all confirmations, empty state.
* **Prompt library:** category colors, search, favourites section, category chips, preview dialog, create/edit dialog with detected variables, variable-fill dialog with live preview, delete confirmation.
* **Data & Privacy:** storage bar with legend, export/import cards, three clearly separated, individually confirmed cleanup actions (cache = temporary files only; attachments = files only, text stays; API keys = keys only, providers stay), result cards, busy state. Real operations unchanged.
* **About:** identity card, creator card (exact English, LTR attribution), technology, diagnostics, privacy, third-party licenses (incl. ML Kit, Tesseract).
* **Math:** `align/aligned/split/eqnarray/gather/gathered/equation`, `cases`, `array` (l/c/r columns), matrix family incl. `smallmatrix`, `\left…\right` scalable delimiters, `\binom`, `\pmod`, over/underline, `\tag`, alignment `&`, multi-line `\\`. Unsupported constructs (`\hline`, array column rules, unknown environments/commands) are reported and the raw LaTeX is shown as code instead of faking a rendering. Code spans/blocks are never parsed as math.
* **OCR languages:** ML Kit (bundled): **Latin-script (English, French, …) and Chinese**. ML Kit cannot read Arabic script or Cyrillic. **Persian, Arabic, Russian** go through Tesseract (Tesseract4Android) and need `fas/ara/rus.traineddata` that *you* import (from the OCR dialog). Nothing is bundled or downloaded, so the APK stays small. This path is implemented in source only: untested, accuracy unmeasured, weaker than ML Kit on photos and handwriting. Multipage PDFs are rendered one page at a time (≤ 20 pages), with progress and cancel; the editable review dialog is kept.

---
## Release history (superseded by the sections above)

## 1.0.0-rc1 additions
* **OCR (on-device, free, offline):** Attach ▸ *Extract text (OCR)* takes an image or a (scanned) PDF, renders PDF pages one at a time (`PdfRenderer`, ≤ 20 pages, ≤ 3x scale), recognizes them with ML Kit's bundled models, and shows an **editable review** with page markers before anything is added to the message. Cancellable, progress shown, temp copies deleted, errors never contain recognized text. **Supported scripts: Latin (English, French and similar) and Chinese. Persian, Arabic and Russian are NOT supported by ML Kit's text recognizer and the app says so in the dialog; no Persian/Arabic OCR is claimed.** Language/page/size planning is pure Kotlin (`core/ocr/OcrPlan.kt`, 9 tests); the ML Kit/PdfRenderer code has never been compiled or run, and its recognition quality is unmeasured.
* **Chat:** header gets a hairline and a model pill; messages animate into place (`animateItem`); the send button lifts when active. All sub-screens share one header (hairline, heading semantics).
* **Tests:** `LocalizationTest` parses the real string resources (six languages: key parity, blank values, format placeholders, creator attribution not translated).
* **Docs:** `docs/FONTS_AND_LICENSES.md`.

## v0.9.0 additions (UI pass; static review only, never rendered)
* **Design system:** new `AuraColors` tokens (opaque `surface` for dialogs/menus, `warning`, `sheen`, `shadow`, `disabled`, `scrim`) with separate light and dark values; Material shapes set app-wide; `Modifier.glass` now has a themed soft shadow in both themes and a static top-edge sheen (no per-frame cost); `AuraTextField` gained focus ring, inline error, supporting text, disabled state and trailing slot. New shared components: `IconTile`, `NavRow`, `StatusChip`, `LoadingState`, `AuraDialog`.
* **Screens touched:** all AlertDialogs (chat, history, folders, memory, prompts, assistants, providers, data, video frames) now use the shared dialog surface; Settings hub (icon rows); drawer (brand header, clearable search, selected-chat indicator, icon menu items, compact tiles for library/tools/settings); chat bubbles (tailed user bubble, RTL-aware, responsive width; assistant avatar header); provider list (icon tile, pill badges) and provider form (Connection / Model / Advanced sections, inline required-field errors, test result chip); model browser (loading state, FREE status chip, 48dp use button).
* (Superseded by the final polish section above; emulator screenshot review is still not done.)

## v0.8.0 additions
* **Video frame extraction (not video understanding).** Attach ▸ *Video (extract frames)* opens a system file picker, reads metadata with `MediaMetadataRetriever` (duration, size, rotation), validates it (video MIME, ≤ 500 MB, ≤ 60 min), and extracts 3/6/9/12 evenly spaced still frames (midsegment timestamps, never the first/last black frame). Frames are scaled to ≤ 1024 px on the long side (rotation applied), saved as JPEG in the app cache, shown as a selectable grid, and the chosen ones become ordinary image attachments. The video is never loaded into memory, copied or uploaded; the audio track is ignored. Only models that accept images can use the frames. Planning/validation logic is pure Kotlin (`core/video/FramePlan.kt`, 7 tests); the Android extraction and dialog have never run on a device.
* **Fix:** read-aloud could stop itself immediately in a race (the foreground service started before playback state was published). The state is now published first.
* (Historical: OCR was added in 1.0.0-rc1 and extended in the final polish; see above.)

## v0.7.0 additions
* **Folders and archive** (Room schema v4, migration 3→4 adds `archived`, `folderId` and a `folders` table; existing chats stay active and unfiled). History ▸ folder chips, *Archived* view, per-chat menu (move to folder, archive/restore, delete), new/rename/delete folder. Deleting a folder **never** deletes its conversations (they become unfiled, in one transaction). Search covers titles and message text in both active and archived chats. Archiving the open chat starts a fresh chat.
* **Backup format v2** now includes folders, archive state and bookmarks (still no API keys). v1 files are still readable. Import never overwrites: SKIP leaves existing rows alone, COPY remaps ids (folders, conversations, messages, bookmarks); dangling folder references are dropped; a bookmark is restored only if its message exists afterward.
* **Recorder:** a real input-level meter (log-scaled `MediaRecorder` amplitude history, nothing animated when idle), pause / resume / discard.
* **Background read-aloud:** `SpeechPlaybackService` (foreground service, type `mediaPlayback`) with a media notification (previous, pause/resume, next, stop), a `MediaSession` for headset/Bluetooth buttons, and audio focus handling in `TtsController` (permanent loss stops, transient loss pauses and resumes). The notification shows progress only, never message text. Android 13+ asks for notification permission the first time you read aloud; if declined, reading still works. Swiping the app away stops playback. The in-app player shows the current paragraph.

## v0.6.0 additions
* **Math (LaTeX subset):** `core/text/MathParser.kt` parses `$$…$$`, `\[…\]` (display) and `$…$`, `\(…\)` (inline). Display math is laid out with real stacked fractions, radicals, stacked scripts, greek/operators and aligned matrices (`presentation/common/MathView.kt`, always LTR, scrollable, with a screen-reader description). Inline math is typeset as linear Unicode (x², (a+b)/2, √(x)). Syntax outside the supported subset (e.g. `align`, `\begin{cases}`) is **not** faked: the raw LaTeX is shown as code. Currency such as "$5 and $10" is not treated as math. Math is read aloud from its linear form.
* **Bookmarks:** new Room table `bookmarks` (schema v3, migration 2→3 only adds the table). Bookmark/unbookmark under any message; Drawer ▸ Bookmarks lists them and opens the conversation scrolled to the message. Bookmarks are not included in JSON backups yet.
* **Chat scrolling:** streaming follows only while you are at the bottom; a *Jump to latest* button appears otherwise. Share/Delete moved into a per-message overflow menu so the action row fits narrow phones.

## v0.5.0 additions
* Live detection of the system "remove animations" setting (no restart needed); remote-HTTP credential guard; idempotent Room migration.
* Chat: centred max-width column and composer on large screens, 48dp touch targets for the model selector, attachment chips/remove and send/stop, selectable assistant text.
* Code blocks: real lexical syntax highlighting (`core/text/SyntaxHighlight.kt`, tested) for C-like languages, Python/shell/YAML-style, SQL, JSON, HTML/XML and CSS; language label and copy button.
* Read-aloud mini-player above the composer: pause/resume, previous/next paragraph, progress, speed, pitch and voice picker (`presentation/chat/SpeechPlayer.kt`).

## Known gaps
Genuine limits: nothing was compiled or run on a device; no APK exists; Room migrations, lint and instrumented tests were never run. ML Kit cannot read Persian/Arabic/Russian (unsupported by that technology); the Tesseract route for them is unverified, needs user-imported language data and has limited accuracy on photos/handwriting. LaTeX is a subset (no `\hline`, array column rules, or arbitrary macros). Direct video understanding is not implemented (frames only). Dana needs a license from fontiran.com; Inter/JetBrains Mono are not bundled. No emulator/visual review of any screen has been done.