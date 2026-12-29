# Odin (formerly AURA AI): change report

Base: the user's own repaired copy of AURA-AI-Audited-Final-3 (they fixed `Embedded` in Entities.kt and the correct `androidx.compose.ui.graphics.drawOutline` import in Liquid.kt; my earlier `drawscope.drawOutline` import was wrong).

## Changes
1. **Message alignment.** `MessageItem` is laid out with `LayoutDirection.Ltr` so the user's bubble is always physically right and the assistant's always left; text, Markdown, errors and bubbles re-provide the real app direction, so RTL text still renders and aligns RTL. The whole app is NOT forced LTR.
2. **Regenerate / error overlap.** Causes: `retry()` and generation never removed an old ERROR/interrupted assistant message, so it sat next to the new answer; `dropFrom` deleted by timestamp (`createdAt >= x`), which could also drop messages sharing a millisecond and did not delete attachment files of dropped messages. Fixes: `dropFrom` works by position, only on assistant messages, deletes attachment files; `generate()` first discards a stale non-complete assistant tail (`ConversationTail`); `startWith` claims `generating` synchronously so repeated taps cannot start two requests.
3. **Rebrand to Odin**: all six languages, app name, onboarding/language/About/chat title now use `app_name`. Package, applicationId, DB name, backup format id unchanged (data compatible). Internal theme/class names (`Aura*`) intentionally unchanged.
4. **About**: "Created by Amir Ali Rezaei", copyright updated, localized "GitHub Repository" pill with GitHub mark (vector in `design/BrandIcons.kt`), opens the repo in the external browser, no raw URL, content description set, toast if no browser.
5. **Performance (source-level, not profiled)**: long Markdown (>3000 chars, e.g. streaming) now parses on `Dispatchers.Default` with an LRU cache of parsed results; the previous result stays on screen until the new one is ready.
6. **Controls**: new compact icon-button mode (44dp target, 20dp glyph) for message actions and composer; default icon glyph 24 -> 22dp; send button 44 -> 40dp visual; default button height 52 -> 48dp.

## (First pass) Not done / not verified
- No Gradle build, lint, profiler or device run was possible here; no performance numbers exist. Nothing here is build-verified.
- Liquid Glass was inspected: it already reads animation phase in the draw phase, honours reduced motion, and animates only hero surfaces, so no visual rewrite was made.
- No broader Compose stability audit, DB-query/stream-write batching or memory profiling was performed. Streaming still writes to Room every 250 ms.
- Launcher icon and in-app logo still show the old "A" mark.

## Tests actually executed here
`bash tools/verify-pure-logic.sh`: 220 executed, 220 passed, 26 not executed (need OkHttp/MockWebServer). New: `ConversationTailTest` (10). `LocalizationTest` updated for the new creator line. `tools/static_check.py`: no real findings (2 known false positives).

---
# Second pass (final master mission)

Environment limit (applies to everything below): no Android SDK, no Gradle distribution and no network in the authoring environment. **No Gradle command was run, so there is no compile, lint, APK or profiler result.** Only `tools/verify-pure-logic.sh` (231 executed, 231 passed, 26 not executed) and `tools/static_check.py` (heuristic, 2 known false positives) were run. The logo geometry was rendered to PNG as SVG (`docs/odin-logo-preview.png`) and inspected; the Android vector drawables were only XML-parsed, never rendered by Android.

## Acceptance checklist
| # | Item | Status |
|---|---|---|
| 1-2 | User right / AI left, physically | IMPLEMENTED BUT NOT VERIFIED (message row laid out LTR; guarded by a source-level test, not a UI test) |
| 3-4 | Persian/Arabic RTL text, LTR for others | IMPLEMENTED BUT NOT VERIFIED (content re-provides the app direction; AuraText uses content direction) |
| 5 | Odin name in all required places | IMPLEMENTED BUT NOT VERIFIED (all 6 string files, titles use `app_name`; test pins it) |
| 6 | Gungnir-inspired logo | IMPLEMENTED BUT NOT VERIFIED on device (SVG preview inspected) |
| 7 | Adaptive launcher icon (fg/bg/monochrome, safe zone 21..87) | IMPLEMENTED BUT NOT VERIFIED (never rendered by Android or a launcher) |
| 8 | Splash branding | IMPLEMENTED BUT NOT VERIFIED (Android 12+ splash attrs in values-v31; layer-list window background below) |
| 9 | "Created by Amir Ali Rezaei" | IMPLEMENTED BUT NOT VERIFIED (string pinned by test) |
| 10-11 | GitHub Repository element, exact URL, icons, accessibility | IMPLEMENTED BUT NOT VERIFIED (URL pinned in `Links.REPOSITORY` and tested; tap behaviour never run) |
| 12 | No obsolete 2AR | IMPLEMENTED AND VERIFIED by test over all six string files (code + docs scanned manually) |
| 13 | Regenerate / error overlap | IMPLEMENTED BUT NOT VERIFIED (pure rules unit-tested; Room/UI flow not run) |
| 14 | No accidental deletion | IMPLEMENTED BUT NOT VERIFIED (positional delete; rows deleted before their files) |
| 15 | Liquid Glass on main screen | IMPLEMENTED BUT NOT VERIFIED (see below) |
| 16 | Controls consistently sized | PARTIAL: chat, composer, About, tokens done; other screens not re-audited one by one |
| 17 | Compose performance audit | PARTIAL: chat list/streaming/markdown/thumbnails/glass shadows addressed; other screens not audited |
| 18 | Streaming/database optimization | IMPLEMENTED BUT NOT VERIFIED |
| 19 | Memory and CPU audit | PARTIAL: thumbnail and markdown caches bounded; no profiler run, no measurements |
| 20 | Existing features preserved | IMPLEMENTED BUT NOT VERIFIED (no feature removed; nothing was run) |
| 21 | Tests executed | IMPLEMENTED AND VERIFIED: 231/231 pure tests |
| 22 | Real Gradle build | NOT IMPLEMENTED: no SDK/Gradle/network here |
| 23 | Lint | NOT IMPLEMENTED: same reason |
| 24 | Full ZIP | IMPLEMENTED AND VERIFIED (zip integrity checked) |

## What was done
- **Streaming pipeline**: the visible text now streams from memory every 80 ms (`ChatRepository.draft`, overlaid in `ChatViewModel.messages`); Room is only checkpointed every 2 s while streaming (was every 250 ms) and written on completion, cancel and error. A process kill loses at most ~2 s of text; the existing recovery turns a left-over STREAMING row into an INTERRUPTED error that keeps the partial text. The overlay applies only while the row is STREAMING, so a final DB state is never hidden. Stale errors are discarded before a new request (no duplicate assistant rows).
- **Chat list**: no elevation shadow on each message (`glassFlat`), thumbnail LRU cache (8 MB), long Markdown parsed off the main thread with an LRU cache, stable keys were already present.
- **Liquid Glass**: chat background now has a very slow drifting glow (draw-phase only; static automatically under reduced motion, power-saver and low-RAM), a glass gradient header, user bubble with lit edge instead of a coloured shadow.
- **Odin identity**: new spear-and-ring mark everywhere the old "A" appeared (launcher foreground/background/monochrome, in-app `AuraLogo`, splash).
- **Attachments**: files are removed only for rows actually deleted, after the row delete succeeds; files are per-message copies, so nothing shared is removed.

## Known remaining
- Everything needs a real Android Studio build, lint run and device check (launcher themed-icon, splash on Android 12+ and older, RTL layout, streaming feel).
- Other screens (settings, providers, recorder, history dialogs) were not individually re-audited for sizing or recomposition.
- No profiling data exists; no performance claim here is measured.
- Internal names still say `Aura` (theme, composables, `aura.db`) on purpose, to protect data and keep the diff small.

---
# Third pass (v3)

Environment limit, unchanged: **no Android SDK, Gradle or network here, so no Gradle command was run** (no compile, resource processing, unit-test-on-Android, lint, APK, device or profiler result exists). Run here: `tools/verify-pure-logic.sh` = 244 executed, 244 passed, 26 not executed (need OkHttp/MockWebServer), 270 total; `tools/static_check.py` = 2 known false positives; all resource XML parses; every `R.string` used exists. These do not prove the Android project compiles.

## Composer redesign (Compose, never rendered)
- One compact rounded container (`Radius.composer`, 26dp, not a pill) with `glassField`: translucent glass, lit top edge, hairline border that warms to the accent colour while focused; no shadow, no blur, never an opaque panel.
- Single row: attach, text field (1 to 6 lines, grows naturally, buttons stay on the bottom edge), dictate, send/stop. Attachment/processing strip sits inside the same container. Outer padding 12/8dp (was 12 all round + 8 inner), buttons 44dp targets with 20dp glyphs, send button 34dp disc. All attach options (gallery, camera, document, audio, video, OCR, voice recorder) and dictation remain.
- Send/Stop/enabled rules moved to `ComposerRules` (unit-tested).

## Controls and Liquid Glass across screens
- `AuraIconButton`: standard 48dp/22dp glyph for top-bar actions; `compact` 44dp/20dp for in-row actions. Applied to all in-row actions on Chat, History, Bookmarks, Providers, Assistants, Memory/Prompts, Model browser, Recorder, Speech player and code-block copy.
- One shared top bar surface `glassHeader()` (chat and every `ScreenScaffold` screen); dialogs use the same 24dp radius and hairline edge as cards; all 11 dropdown menus go through `AuraMenu` (same surface and radius).
- Chat background glow drifts only on the chat screen and only when the liquid clock exists (off under reduced motion, power-saver, low-RAM). No new infinite animations were added.

## Performance (code-level; nothing measured)
- Streaming: v2 pipeline kept (80 ms in-memory UI, 2 s checkpoint). The overlay decision is now a tested pure rule (`StreamOverlay`).
- Chat screen: `enabled`/`effective` provider derivation is `remember`ed (the screen recomposes about 12x/s while streaming); `contentType` added to the message list.
- Already correct and left alone: Room flows run off the main thread, thumbnails decode on IO (now LRU-cached), long Markdown parses on Default (LRU-cached), history/prompts/model lists already use `remember` with keys, OCR/PDF/video/audio work already runs on IO/Default with cancellation.
- Not done: windowed loading of very long conversations (the full list is held in memory), a composite `(conversationId, createdAt)` message index (needs a Room schema/migration change that could not be generated or tested here), baseline profiles, startup/CPU/battery/memory profiling.

## Branding
Spear-and-ring mark unchanged from v2. Removed the outdated purple `ic_launcher_background` colour; window/splash backgrounds unified on `odin_splash_bg`. No old "A" artwork or `2AR` string remains (tests scan the six string files; code/docs searched).

## Acceptance checklist (v3)
| # | Item | Status |
|---|---|---|
| 1 | User messages physically right, AI left | IMPLEMENTED BUT NOT VERIFIED (source-level guard test only) |
| 2 | Persian/Arabic RTL text, LTR for en/ru/fr/zh | IMPLEMENTED BUT NOT VERIFIED |
| 3 | Odin name everywhere required | IMPLEMENTED BUT NOT VERIFIED (strings pinned by test; rendering not seen) |
| 4 | Odin logo, adaptive icon, monochrome, splash | IMPLEMENTED BUT NOT VERIFIED (never rendered by Android) |
| 5 | "Created by Amir Ali Rezaei" | IMPLEMENTED AND VERIFIED for the string (test); display NOT VERIFIED |
| 6 | GitHub Repository element, icons, exact URL | URL constant IMPLEMENTED AND VERIFIED by test; element/tap IMPLEMENTED BUT NOT VERIFIED |
| 7 | No 2AR/AURA in strings | IMPLEMENTED AND VERIFIED by test |
| 8 | Regenerate/error-overlap rules | IMPLEMENTED AND VERIFIED for the pure rules (`ConversationTail` tests); Room/UI flow NOT VERIFIED |
| 9 | Safe position-based deletion, orphan files only | IMPLEMENTED BUT NOT VERIFIED |
| 10 | Streaming 80 ms UI / 2 s persistence / final save | Throttle and overlay rules IMPLEMENTED AND VERIFIED by tests; end-to-end IMPLEMENTED BUT NOT VERIFIED |
| 11 | Crash recovery keeps latest checkpoint | IMPLEMENTED BUT NOT VERIFIED (existing `recoverInterrupted`, not run) |
| 12 | Composer redesign | IMPLEMENTED BUT NOT VERIFIED |
| 13 | Liquid Glass consistency (header, dialogs, menus, glow) | IMPLEMENTED BUT NOT VERIFIED |
| 14 | Controls consistent on all screens | IMPLEMENTED BUT NOT VERIFIED (token-based; toolbar vs in-row split) |
| 15 | Compose/background/memory audit | IMPLEMENTED BUT NOT VERIFIED (code-level only; items listed under "Not done" are NOT IMPLEMENTED: need a real profiler/Room schema build) |
| 16 | All existing features preserved | IMPLEMENTED BUT NOT VERIFIED (none removed; nothing run) |
| 17 | Pure-logic tests | IMPLEMENTED AND VERIFIED: 244/244 |
| 18 | Kotlin/Compose compile, resources, Android unit tests | NOT IMPLEMENTED: no SDK/Gradle/network in the authoring environment |
| 19 | Lint | NOT IMPLEMENTED: same reason |
| 20 | APK | NOT IMPLEMENTED: same reason |
| 21 | Device testing / profiling | NOT IMPLEMENTED: no device or profiler |
| 22 | Complete ZIP delivered | IMPLEMENTED AND VERIFIED (integrity checked) |
