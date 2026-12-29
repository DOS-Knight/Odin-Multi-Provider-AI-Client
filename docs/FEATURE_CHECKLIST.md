# CURRENT status (newest tables first; everything from "Status after 1.0.0-rc1" down is HISTORICAL and partly outdated)

## Status after second audit
OCR cancellation, bitmap lifetime, real byte limits (PDF, image, traineddata), Tesseract 4.9.0, strict lint and the portable test script are implemented in source; the pure helpers are verified (12 new tests, 210 pass), the Android wrappers are not compiled. See AUDIT_REPORT.

## Status after final UI completion

198 pure-logic tests pass; 26 need OkHttp/MockWebServer; nothing in the Android layer was compiled or run. The older line "History, bookmarks, model detail, typography lab, onboarding use shared components only" is **outdated**.

| Item | Status |
|---|---|
| History: date groups, previews, search count, rename, archive/restore, folders, delete confirmation, current-chat state | Implemented in source; not verified on a device |
| Bookmarks: cards, search, role/date, open at message, remove | Implemented in source; not verified on a device |
| Model details: confirmed vs unknown values, local/free/paid chips, provider status (settings only), Use | Implemented in source; not verified on a device |
| Typography Lab: six scripts, numbers, code, math, size slider, direction demo, real font notes | Implemented in source; not verified on a device |
| Onboarding: 5 pages, skip/back/next, RTL pager | Implemented in source; not verified on a device |
| New strings (about 45 keys) in six languages, parity/placeholders | Functionally verified (LocalizationTest) |
| Conversation preview query (`observePreviews`) | Implemented in source; Room query never compiled or run |
| Dedicated loading state for History | Not implemented on purpose (Room emits immediately; a fake spinner would be misleading) |

## Status after final polish

Nothing in the Android layer was compiled or run (no SDK, blocked Gradle/Maven). 198 pure-logic tests pass; 26 need OkHttp/MockWebServer. Older tables below that say OCR, richer LaTeX or screen redesigns are "not implemented / partial" are **outdated**.

| Item | Status |
|---|---|
| Recorder redesign (states, timer, meter, controls, list, playback progress, transcribe progress/cancel) | Implemented in source; not verified on a device |
| Assistants redesign (cards, editor, validation, temperature, confirmations) | Implemented in source; not verified on a device |
| Memory redesign (overview, switch, cards, dialogs, confirmations) | Implemented in source; not verified on a device |
| Prompt library redesign (categories, search, favourites, preview, variables) | Implemented in source; not verified on a device |
| Data & Privacy redesign (storage bar, separate confirmed clean-ups, import/export) | Implemented in source; not verified on a device |
| About page (identity, creator, technology, licences, privacy) | Implemented in source; not verified on a device |
| LaTeX: align/aligned/cases/array/matrices/delimiters; unsupported → visible fallback | Parser functionally verified (pure-logic tests); layout not verified on a device |
| OCR Latin + Chinese (ML Kit) | Implemented in source; never compiled/run |
| OCR Persian/Arabic/Russian (Tesseract, user-imported traineddata) | Implemented in source; unverified; accuracy unmeasured |
| OCR Persian/Arabic/Russian via ML Kit | Unsupported by the technology |
| OCR planner/traineddata validation | Functionally verified (13 tests) |
| Six-language key parity/placeholders | Functionally verified (LocalizationTest) |
| History, bookmarks, model detail, typography lab, onboarding | Use shared header/dialog/field components only; no dedicated redesign |

# HISTORICAL — Status after 1.0.0-rc1

Nothing in the Android layer was compiled or run (no SDK, blocked Gradle/Maven). 160 pure-logic tests pass; 26 need OkHttp/MockWebServer. The OCR, video, drawer, composer, settings and provider UI are **implemented but unverified**. Items still **not done**: LaTeX `align`/`cases`, Persian/Arabic/Russian OCR (engine cannot), emulator verification, room migration instrumented tests (need generated schemas), per-screen redesign of recorder/assistants/memory/prompts/about beyond shared components.

| Item | Status |
|---|---|
| OCR for images and scanned PDFs with editable review | Implemented, not run |
| LocalizationTest (6 languages, real resources) | Done, 5 tests pass |

# Status after v0.9.0

| Item | Status |
|---|---|
| Design tokens, glass shadows/sheen, text-field states, shared dialog style, NavRow/IconTile/StatusChip/LoadingState | Implemented, never compiled or rendered |
| Settings hub, drawer, chat bubbles, provider list/form, model browser restyled | Implemented, never compiled or rendered |
| Recorder, assistants, memory, prompts, data/backup, about, history: only inherit shared dialog/field changes | Partial |
| OCR (ML Kit Latin + Chinese; Persian/Arabic/Russian unsupported by the engine) | Implemented, never compiled or run; planner tested |
| New LaTeX environments, emulator screenshots | Not done |

# Status after v0.8.0

| Item | Status |
|---|---|
| Video frame extraction (picker, metadata, even frames, preview/selection, image drafts) | Implemented, not run: planner tested (7 tests); MediaMetadataRetriever code and dialog never compiled or run |
| Direct video understanding | Not implemented (frames only; audio ignored) |
| Speech service start race | Fixed, not run on a device |
| OCR (images, scanned PDFs) | Not implemented (dependency cannot be resolved/tested here) |
| Premium redesign of non-chat screens, new LaTeX environments, provider-management changes | Not done in 0.8.0 |

# Status after v0.7.0

Nothing was compiled by Gradle or run on a device. Tested = pure-Kotlin logic only (139 tests run, 26 more exist but need OkHttp/MockWebServer).

| Item | Status |
|---|---|
| Test-count reconciliation (165 total = 139 run + 26 not run) with an automatic check in the script | Done |
| Folders: create, rename, delete (conversations kept), move, view contents | Implemented, not compiled/run |
| Archive / restore / separate view / search in archive, persisted in Room | Implemented, not compiled/run |
| Room v4 + migration 3→4 | Written; SQL checked in plain SQLite only; **not** verified through Room |
| Backup v2: folders, archive state, bookmarks; v1 still readable; duplicate/conflict handling | **Tested** (pure logic, 10 tests); repository glue not compiled/run |
| Restore into an existing installation (SKIP / COPY, no overwrite) | Logic **tested**; database transaction not run |
| Recording level meter from real microphone amplitude | Scale/history **tested**; drawing and recorder not run |
| Recording pause / resume / discard | Implemented, not compiled/run |
| Background read-aloud: foreground service, media notification, media session (headset/Bluetooth buttons) | Implemented, not compiled/run |
| Audio focus (loss stops, transient loss pauses/resumes) | Implemented, not compiled/run |
| Current-paragraph indication in the player | Implemented, not compiled/run |
| OCR (images, scanned PDFs) | Not implemented: needs a dependency that could not be resolved or tested here |
| Video frame extraction | Not implemented |
| Visual redesign of drawer/providers/settings/assistants/memory/prompts/dialogs/sheets | Not done |
| Extra LaTeX coverage | Not done |
| Security/performance audit beyond earlier phases | Not done |
| Android build, lint, Room migration test, APK | **Not possible here; not run; no APK** |

---
# Status after v0.6.0 (newest; overrides everything below)

Nothing was compiled by Gradle or run on a device. Tested = pure-Kotlin logic only (125 tests).

| Item | Status |
|---|---|
| Math: parser for a LaTeX subset (fractions, scripts, roots, greek, operators, matrices) | **Tested** (10 + 7 + 2 tests) |
| Math: display layout in Compose (stacked fractions, radicals, matrices, LTR, scrollable, accessibility text) | Implemented, not compiled/run |
| Math: inline as linear Unicode; unsupported syntax shown as code, never faked | Implemented (inline conversion tested), UI not compiled/run |
| Math: full LaTeX (align, cases, arrays, \\over, etc.) | Not implemented |
| Bookmarks: table, migration 2→3, DAO, toggle, list screen, jump to message | Implemented, not compiled/run; SQL checked in plain SQLite only |
| Bookmarks in JSON backup | Not implemented |
| Streaming scroll: follow only when at bottom, jump-to-latest button | Implemented, not compiled/run |
| Message actions: copy, speak, edit, regenerate, bookmark direct; share/delete in overflow | Implemented, not compiled/run |
| Search over message contents | Already present (conversation search matches message text) |
| Folders, archive/restore | Not implemented |
| OCR, video frames, richer document previews | Not implemented |
| Background playback service, media notification, audio focus, recording waveform/pause | Not implemented |
| Application-wide visual redesign (drawer, history, providers, settings, assistants, memory, prompts, recorder, dialogs, sheets) | Not done beyond earlier touch-target/width fixes |
| Real Android build, lint, APK | **Not possible in this environment; not run** |

---
# Status after v0.5.0 (newest; overrides older tables below)

Nothing here was compiled by Gradle or run on a device. Tested = pure-Kotlin logic only (106 tests).

| Item | Status |
|---|---|
| Docs updated (README, TEST/BUILD reports, this checklist) | Done |
| Live system-animation detection | Implemented, not compiled/run |
| Touch-target audit (settings, switches, chat controls, chips, remove badge) | Implemented for the listed controls, not compiled/run; other screens not exhaustively re-audited |
| Chat max-width (messages + composer) | Implemented, not compiled/run |
| Room migration review | Idempotent migration written; **unverified** (no v1 schema); no migration test |
| Cleartext/remote credential policy | Policy logic **tested** (UrlPolicy); network config + UI warning implemented, not compiled/run |
| Syntax highlighting (tokenizer) | **Tested** (7 tests); Compose wiring not compiled/run. Lexical, not a parser |
| Selectable assistant text, code copy, language label | Implemented, not compiled/run |
| Chat redesign | **Partial**: assistant header, selectable text, width, targets, speech player. No full visual rebuild, no new empty/loading states |
| Math (LaTeX) rendering | Not implemented (no verified offline renderer; nothing faked) |
| Speech mini-player: pause/resume, prev/next paragraph, progress, speed, pitch, voice picker | Implemented, not compiled/run. Resume restarts the paragraph |
| Background playback, notification controls, audio focus | Not implemented |
| Recording waveform, pause/resume recording | Not implemented |
| Redesign of drawer, history, providers, settings, assistants, memory, prompts, recorder, dialogs, sheets | Not done beyond the fixes above |
| Folders, bookmarks, OCR, video frames, better document previews | Not implemented |
| Per-screen visual QA, light theme, six languages, RTL | Not done (cannot run the app) |

---
# Feature completion checklist (honest). Sections are cumulative; newer sections override older rows.

**T** = implemented, compiled and tested here (pure-Kotlin logic only) · **U** = implemented but NOT compiled or tested · **P** = partial · **N** = not implemented.

| Area | State | Notes |
|---|---|---|
| Build / APK | N | No SDK; never built. |
| Bidi, Markdown parser, SSE, Free-only policy, error mapping | **T** | Original 41 tests. |
| MiniJson, Custom REST engine, DocExtract/DocPacker, ImageMath, PromptComposer/Template, AutoModel, BackupCodec/ImportPlanner, SpeechText | **T** | 42 more tests (83 total). |
| P1 Splash, onboarding, chat, drawer, history + search | U | |
| P1 Provider manager, add/edit (auth mode, headers), model browser (filters, favorites), model details | U | |
| P1 Settings hub: general, appearance, typography (size + line spacing), language, AI, voice, data, about | U | |
| P2 Gallery, camera, multiple images, previews, vision sending (downscaled JPEG) | U | Not sent to models explicitly lacking image input. Max 8 images per request. |
| P2 PDF text + page references | U | pdfbox-android; scanned PDFs rejected (no OCR). Page viewer shows extracted text, not rendered pages. |
| P2 TXT/CSV/JSON/XML/HTML, DOCX, XLSX | U (logic T) | Regex XML for DOCX/XLSX: formatting ignored. |
| P2 Metadata persistence, progress, cancel, errors | U | Files in app storage; Room has metadata only. |
| P3 Recorder + playback, dictation, TTS, auto-speak, permissions | U | Android APIs; TTS needs an installed voice (Persian may be missing, reported clearly). |
| P3 Audio file / recording transcription | U | Only via an OpenAI-style transcription endpoint; no native audio to chat models. |
| P4 Assistants CRUD, 7 built-in, per-assistant provider/model | U | Built-ins editable, not deletable. |
| P4 Memory view/add/edit/delete/disable | U | |
| P5 Prompt library | U | Categories, search, favorites, CRUD, variables, insert. |
| P6 OpenAI Responses | U | Adapter + tests written, not run. |
| P6 Custom REST | U (engine T) | Method, endpoint, auth none/bearer/header/query, headers, body template, JSON path, SSE/NDJSON streaming. |
| P7 Auto Model | U (logic T) | Strict Free-only; unknown capabilities never assumed. |
| P8 Export/import (all, one conversation, Markdown) | U (codec T) | Single transaction. Attachment files not in backups. Keys never exported. |
| P9 Dana, RTL/LTR, glass, themes, accents | U / P | Glass is not real blur; Inter/JetBrains Mono not bundled. |
| Room v1→v2 migration | U | Hand-written, unverified. |
| Video frame analysis | N | |
| OCR for scanned PDFs / images | N | |
| Syntax highlighting, math rendering | N | |
| Conversation folders, dedicated conversation-details screen | N | |
| Bottom-sheet component | N | Dialogs/menus used. |

---
# "Ultra Premium 2.0" brief — status after v0.3.0

Nothing below was compiled or run on a device (no Android SDK / blocked Gradle in the build sandbox). "Implemented" means written and statically checked; only the pure-Kotlin logic (92 tests) was actually executed.

| Part | Status |
|---|---|
| 3.1 First-launch language picker (6 languages in native script, RTL/LTR preview, applies immediately, persisted, shown before onboarding; existing installs skip it) | Implemented, not compiled |
| 3.2 Runtime language switching (Settings → Language, 6 languages + system) | Implemented, not compiled |
| 3.3 Direction/fonts: RTL for fa/ar via Android locale; Dana for fa/ar; Chinese/Cyrillic use system fonts; code stays LTR | Implemented, not compiled |
| 3.4 Complete localisation: 359 strings × fa/en/ru/zh/fr/ar; generator checks keys and placeholders | Implemented; key/placeholder parity verified by script. Translation quality has had no native-speaker review |
| 4.4 Per-paragraph TTS language detection + per-language voice, visible error when a voice is missing | Implemented (detector tested: pure logic); engine behaviour not run on a device |
| 5 STT language choices for all six languages | Implemented, not compiled; depends on the device recogniser |
| 10 Creator section (now "Created by Amir Ali Rezaei" + GitHub link) in About (English-only text, LTR, gradient mark, logo, version, description, licences, privacy, copyright line) | Implemented, not compiled |
| 2.x Design system rework, real blur, light/dark token overhaul, Inter / JetBrains Mono fonts | Not implemented (fonts are not bundled and not invented) |
| 4.1–4.3, 4.5 Floating speech player, paragraph navigation, voice picker, pitch, background service / media controls | Not implemented (existing: read-aloud button, speed, stop) |
| 5 Waveform, pause/resume recording | Not implemented (existing recorder/dictation preserved) |
| 6 Chat redesign, message bookmarking, select-text, streaming optimisation pass | Not implemented |
| 7 Syntax highlighting, LaTeX, table rendering improvements | Not implemented |
| 8 Navigation drawer redesign, history date grouping | Not implemented |
| 9 Settings: glass/blur intensity, haptics, per-section extras | Not implemented |
| 12 OCR, video frames | Not implemented (no OCR/video dependency; nothing simulated) |
| 13 Folders, bookmarks, avatars, etc. | Not implemented |
| 17 Tests: language registry, direction, speech-language detection | Added and executed (pure logic). Localisation/Room-migration/instrumented tests not written |

---
# "Final Premium UI/UX" brief — status after v0.4.0

Nothing here was compiled or run on a device (no Android SDK / Gradle access in the build sandbox). Pure-logic tests: 94 executed and passed.

| Item | Status |
|---|---|
| Liquid glass: drifting light pools, moving specular sheen, travelling edge highlight (`design/Liquid.kt`), used on the logo, About hero + creator cards, selected language card | Implemented, not compiled/run. This is a **visual approximation** (gradients, layered translucency, shader-matrix rotation), **not** real backdrop blur or refraction |
| Low-power / reduced-motion fallback: one shared clock; static lit glass under reduced motion, system "remove animations", power-saver, low-RAM | Implemented, not compiled/run |
| Touch feedback: press scale + light blooming from the touch point on cards, buttons, icon buttons | Implemented, not compiled/run |
| Design tokens: `Dimens` (48dp touch, 52dp buttons/fields, icon sizes), full 15-role type scale in every language's font, window classes + readable max content width on tablets/foldables | Implemented, not compiled/run; window-class logic tested |
| Screen transitions (fade + short slide in reading direction, mirrored for RTL; instant when reduced) | Implemented, not compiled/run |
| AURA AI logo (in-app `AuraLogo`) matching the launcher icon; adaptive launcher icon with gradient background, foreground and Android 13 monochrome layer | Implemented; icon geometry rendered and inspected as a raster, Android rendering not checked |
| Dana font verified with fontTools: full standard Arabic, Persian letters/digits, Arabic punctuation and diacritics covered; no Latin accents, Cyrillic or Han (system fallback is used for those) | Verified |
| Dana license | **Needs your action**: the font file's own metadata says a license must be obtained from fontiran.com. Confirm you hold one before distributing the app |
| Inter / JetBrains Mono | Not bundled (not available offline); system sans-serif/monospace are used. Nothing claims otherwise |
| Floating mini-player, expanded player, pitch, previous/next paragraph, voice picker, background playback/notification, audio focus | Not implemented |
| Recording waveform, pause/resume recording | Not implemented |
| Chat redesign, syntax highlighting, LaTeX, select text, bookmarks, folders | Not implemented |
| OCR, video frame extraction, better document previews | Not implemented |
| Drawer/history/search redesign; dialog and bottom-sheet restyle | Not implemented |
| Chat/composer max width on tablets | Not implemented (settings-style screens are width-limited; chat is not) |
| Per-screen visual QA in light theme and all six languages | Not done (cannot run the app) |
