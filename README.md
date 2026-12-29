<div align="center" style="text-align:center;">
<img src="docs/assets/banner.png" alt="Simple AI Text Analyzer Banner" width="100%">

<br>

# ✦ ODIN

### Multi-Provider AI Client for Android

*One polished chat experience for every AI provider you use, with your own keys, on your own device.*

<br>

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20%28API%2026%29-3DDC84?logo=android&logoColor=white)
![Kotlin 2.2.20](https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.0--rc1-8FE0FF)
![Device tested](https://img.shields.io/badge/physical%20device-tested%20by%20developer-2EA043)
![Languages](https://img.shields.io/badge/languages-6-3D7BFF)

**[Features](#-complete-feature-overview)** ·
**[Providers](#-supported-ai-providers-and-protocols)** ·
**[Screenshots](#-screenshot-gallery)** ·
**[Install](#-installation)** ·
**[Security](#-security-and-privacy)** ·
**[Testing](#-testing-and-verification)**

</div>

---

## 📖 Introduction

**Odin** is a customizable, multi-provider AI client for Android. It has no backend and no account: you add the AI providers you already use (OpenRouter, OpenAI, Anthropic, Google Gemini, Groq, DeepSeek, Mistral, Together AI, Ollama, LM Studio, or any custom HTTP API), supply your own API keys, and chat with all of them from one consistent interface.

Around the chat it adds the tools of a mature assistant app: streaming replies, searchable history with folders and archive, bookmarks, assistants and a prompt library, memory, file attachments with local text extraction and OCR, voice input and read-aloud, and a Liquid Glass-inspired interface in six languages with full right-to-left support.

Odin is written in Kotlin with Jetpack Compose. This README was written from an audit of the project source; each claim below is tied to code that exists in the repository.

## 📑 Table of contents

1. [Core principles](#-core-principles)
2. [Complete feature overview](#-complete-feature-overview)
3. [Chat experience](#-advanced-chat-experience)
4. [Supported AI providers and protocols](#-supported-ai-providers-and-protocols)
5. [Model management](#-model-management-and-selection)
6. [Assistants and prompts](#-assistants-and-prompts)
7. [Attachments and file handling](#-attachments-and-file-handling)
8. [OCR and document processing](#-ocr-and-document-processing)
9. [Voice and audio](#-voice-and-audio)
10. [Memory and personalization](#-memory-and-personalization)
11. [User interface and design system](#-user-interface-and-design-system)
12. [Localization](#-localization)
13. [Screenshot gallery](#-screenshot-gallery)
14. [Architecture](#-architecture)
15. [Technology stack](#-technology-stack)
16. [Project structure](#-project-structure)
17. [Requirements, installation and build](#-requirements)
18. [Initial setup and provider configuration](#-initial-setup)
19. [Data storage](#-data-storage)
20. [Security and privacy](#-security-and-privacy)
21. [Testing and verification](#-testing-and-verification)
22. [Known limitations](#-known-limitations)
23. [Roadmap](#-roadmap)
24. [Troubleshooting](#-troubleshooting)
25. [Contributing](#-contributing)
26. [License](#-license)
27. [Developer and credits](#-developer-and-credits)

---

## 🧭 Core principles

| Principle                   | What it means in Odin                                                                                         |
|-----------------------------|---------------------------------------------------------------------------------------------------------------|
| **Bring your own provider** | Odin ships no model and no backend. Requests go from your device directly to the provider you configure.      |
| **Local-first**             | Conversations, memory, prompts, assistants and settings are stored on the device (Room and DataStore).        |
| **No account, no tracking** | There is no sign-in, analytics or telemetry code path in the app.                                             |
| **Honest capabilities**     | Model details show only what the provider reports. Unknown values are shown as *not reported*, never guessed. |
| **Cost control**            | *Free models only* mode refuses to send a request unless the model is confirmed free or runs locally.         |
| **Language-neutral layout** | Message bubbles keep their physical sides in every language; text inside adapts to its own direction.         |

---

## ✨ Complete feature overview

| Area                      | Highlights                                                                                                        |
|---------------------------|-------------------------------------------------------------------------------------------------------------------|
| 💬 **Chat**               | Streaming replies, stop, regenerate, retry, edit and resend, copy, share, bookmarks, per-chat system instructions |
| 🗂️ **Conversations**     | History with search, date grouping, favourites, folders, archive, rename, delete, export                          |
| 🔌 **Providers**          | 6 protocols, 10 presets, custom REST, per-provider auth, live connection test                                     |
| 🧠 **Models**             | Live model lists, details, favourites, recents, *Auto Model*, *Free-only* mode                                    |
| 🎭 **Assistants**         | 7 built-in roles, custom assistants with their own model settings, default assistant                              |
| 📚 **Prompts and memory** | Prompt library with `{{variables}}`, device-local memory added to the system prompt                               |
| 📎 **Attachments**        | Images, camera, PDF, text/CSV/JSON/XML/HTML, DOCX, XLSX, audio, video frames                                      |
| 🔍 **OCR**                | On-device ML Kit (Latin, Chinese) and Tesseract (Persian, Arabic, Russian)                                        |
| 🎙️ **Voice**             | Dictation, read-aloud with a playback controller, recorder, audio transcription                                   |
| 🎨 **Design**             | Liquid Glass-inspired surfaces, dark/light/system themes, 5 accents, typography controls                          |
| 🌍 **Languages**          | Persian, English, Russian, Chinese (Simplified), French, Arabic, with RTL support                                 |
| 💾 **Data**               | Export/import (no API keys), Markdown export, selective cleanup, storage overview                                 |
| 🔐 **Security**           | API keys encrypted with Android Keystore AES-256-GCM, HTTPS enforcement for public hosts                          |

---

## 💬 Advanced chat experience

| Capability                       | What it does                                                                                                                                                                              | Why it is useful                                          |
|----------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------|
| **Streaming responses**          | Text appears as the provider generates it (SSE, or NDJSON for Ollama). The visible text refreshes about every 80 ms from memory; the database is checkpointed about every 2 s.            | Fast feedback without constant disk writes.               |
| **Stop generation**              | The send button becomes *Stop* while a reply is generating. Partial text is kept.                                                                                                         | Cancel long or wrong answers without losing what arrived. |
| **Multiple conversations**       | Create new chats at any time; the last open chat is restored on launch.                                                                                                                   | Keep topics separate.                                     |
| **Edit and resend**              | Edit one of your messages; the conversation after it is replaced by a fresh answer.                                                                                                       | Fix a prompt without starting over.                       |
| **Regenerate / Retry**           | Regenerate the last reply, or retry after an error. The old failed reply is removed by position and a user message is never dropped. A repeated tap cannot start a second request.        | Safe recovery from provider errors.                       |
| **Interrupted replies**          | If the app is closed mid-reply, the reply keeps its last checkpointed text and is marked interrupted on next launch.                                                                      | No silent loss of partial answers.                        |
| **Copy and share**               | Copy any message; share a message or a whole conversation.                                                                                                                                | Move answers into other apps.                             |
| **Bookmarks**                    | Bookmark individual messages; a Bookmarks screen lists them with search and jumps back to the source chat.                                                                                | Keep important answers findable.                          |
| **System instructions per chat** | Optional instructions sent with every request in that chat.                                                                                                                               | Set tone or role for one conversation.                    |
| **Markdown rendering**           | Headings, paragraphs, ordered/unordered lists, quotes, tables, rules, bold, italic, inline code, links.                                                                                   | Readable structured answers.                              |
| **Code blocks**                  | Dedicated block with a copy button and lightweight syntax highlighting for C-like languages, Python/shell/YAML-style (hash comment) languages, SQL, JSON, HTML/XML and CSS.               | Copy-ready, easy-to-read code.                            |
| **Math**                         | LaTeX subset typeset natively: fractions, scripts, roots, Greek letters, sums/integrals/limits, matrices, delimiters. Unsupported input is shown as source code rather than mis-rendered. | Readable formulas without a web view.                     |
| **Text direction**               | Each message resolves its own direction (bidi-safe handling for mixed Persian/English text); bubbles stay on fixed physical sides.                                                        | Correct mixed-language rendering.                         |
| **Error and loading states**     | Typed errors (network, timeout, auth, rate limit, model not found, bad request, server, empty reply, unsupported input, Free-only block) with readable messages and a retry action.       | Failures are explained, not generic.                      |
| **Jump to latest**               | A button appears when you scroll away from the newest message.                                                                                                                            | Navigate long chats.                                      |

### 🗂️ Conversation management

- **History** groups chats by *Today, Yesterday, Previous 7 days, Older*, with full-text search across titles and messages and a result count.
- **Favourites** pin conversations of interest; **Folders** let you create, rename and delete folders and move chats into them (deleting a folder keeps its chats, which become unfiled).
- **Archive** hides chats from the drawer; restore them from the menu.
- **Rename** titles, **delete** with confirmation, and **export** a conversation (see [Data storage](#-data-storage)).

---

## 🔌 Supported AI providers and protocols

Odin separates **protocols** (how requests are formed and parsed) from **presets** (a name, protocol and base URL filled in for you).

### Protocols

| Protocol              | Chat endpoint                                               | Default authentication                         | Streaming                                        | Model list                                        |
|-----------------------|-------------------------------------------------------------|------------------------------------------------|--------------------------------------------------|---------------------------------------------------|
| **OpenAI-compatible** | `POST {base}/chat/completions`                              | `Authorization: Bearer`                        | SSE                                              | `GET {base}/models`                               |
| **OpenAI Responses**  | `POST {base}/responses`                                     | `Authorization: Bearer`                        | SSE (`response.output_text.delta`)               | Provider models endpoint                          |
| **Anthropic**         | `POST {base}/messages`                                      | `x-api-key` + `anthropic-version: 2023-06-01`  | SSE                                              | Provider models endpoint                          |
| **Google Gemini**     | `…/models/{model}:streamGenerateContent?alt=sse`            | `x-goog-api-key`                               | SSE                                              | Provider models endpoint                          |
| **Ollama**            | `POST {base}/api/chat`                                      | Optional Bearer                                | NDJSON                                           | `GET {base}/api/tags`                             |
| **Custom REST**       | Endpoint, method, headers and JSON body template you define | None, Bearer, custom header or query parameter | Only if you define a stream path (SSE or NDJSON) | None: *Test connection* sends a real test message |

Anthropic requests use a `max_tokens` default of 4096 unless the assistant or provider sets another value.

### Presets

| Preset        | Protocol          | Base URL                                                     |
|---------------|-------------------|--------------------------------------------------------------|
| OpenRouter    | OpenAI-compatible | `https://openrouter.ai/api/v1`                               |
| OpenAI        | OpenAI-compatible | `https://api.openai.com/v1`                                  |
| Anthropic     | Anthropic         | `https://api.anthropic.com/v1`                               |
| Google Gemini | Gemini            | `https://generativelanguage.googleapis.com/v1beta`           |
| Groq          | OpenAI-compatible | `https://api.groq.com/openai/v1`                             |
| DeepSeek      | OpenAI-compatible | `https://api.deepseek.com/v1`                                |
| Mistral       | OpenAI-compatible | `https://api.mistral.ai/v1`                                  |
| Together AI   | OpenAI-compatible | `https://api.together.xyz/v1`                                |
| Ollama        | Ollama            | `http://192.168.1.10:11434` (example LAN address, edit it)   |
| LM Studio     | OpenAI-compatible | `http://192.168.1.10:1234/v1` (example LAN address, edit it) |

Presets never fill in a model ID. You choose a model from the provider's live list or type an ID. **Any service that implements the OpenAI chat format can be added with the OpenAI-compatible protocol even if it has no preset**; compatibility with services that deviate from the format is not guaranteed.

### Provider management

- Add, edit, **duplicate**, enable/disable, delete, and **set a default** provider.
- Fields: name, protocol, base URL, API key, default model ID, timeout, optional temperature and max output tokens, authentication mode (default, bearer, custom header, query parameter for custom REST, none), and custom headers (one `Name: value` per line).
- **Test connection** lists models where the protocol supports it, or sends a test message for custom REST.
- **Provider switching** is available from the model chip in the chat header; a conversation remembers its provider and model.
- Plain `http://` is accepted only for localhost and private-network hosts (a warning is shown); sending credentials over HTTP to public hosts is refused.

> **Not every provider supports every feature.** Image input, context length, pricing and transcription depend on the specific provider and model. Odin displays what the provider reports and does not assume the rest. See [`docs/PROVIDERS.md`](docs/PROVIDERS.md) for per-provider notes.

---

## 🧠 Model management and selection

| Feature                          | Behaviour                                                                                                                                                                                                                                                                                                                                                                                                     |
|----------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Model browser**                | Live list from the provider with search, refresh and filter chips: *All, Free, Images, Favorites, Recent*. Manual model-ID entry when a list is unavailable.                                                                                                                                                                                                                                                  |
| **Model details**                | Provider-reported specification: context length, input/output prices (per 1M tokens), input and output modalities, capabilities; provider status (enabled, key stored) and a *Runs locally* marker. Missing values show *Not reported*.                                                                                                                                                                       |
| **Favourites and recents**       | Star models; recently used models are tracked per provider.                                                                                                                                                                                                                                                                                                                                                   |
| **Auto Model**                   | Optionally chooses a model per message from your enabled providers using **known** capabilities: it requires image support for messages with images, a context window large enough for the conversation, and respects Free-only mode. Tie-break preference: *Cheapest*, *Balanced*, or *Largest context*, using favourites and measured first-token time. If nothing qualifies it says why and sends nothing. |
| **Free models only**             | A global switch. A request is sent only if the model is confirmed free (reported price of zero or a `:free` model suffix), or the provider is Ollama / a localhost or private-network address. **Unknown price is treated as not free.** There is no silent fallback to a paid model.                                                                                                                         |
| **Per-assistant model settings** | An assistant can override provider, temperature and max tokens.                                                                                                                                                                                                                                                                                                                                               |

---

## 🎭 Assistants and prompts

**Assistants** set a role and style for a conversation.

- **Seven built-in assistants:** General, Writing, Code, Research, Translator, Tutor, Documents.
- **Custom assistants:** name, icon, description, system prompt, optional provider override, temperature (or provider default) and max tokens, with a character counter.
- Tap an assistant to start a new chat with it; star one to make it the **default**.

**Prompt library** stores reusable prompts with a title, category and favourite flag.

- Five starter prompts (email, explain, review code, summarize, translate).
- **Variables**: write `{{topic}}` in a prompt; Odin detects them, asks you to fill them in, and shows a result preview before inserting into the composer.
- Search by title, text or category; favourites list.

---

## 📎 Attachments and file handling

Attach from the composer's **+** menu: **Gallery, Camera, Document, Audio file, Video (extract frames), Extract text (OCR)**.

| Input                                                                                                               | What Odin does                                                                                                                                             | What is sent to the provider                                                                                                                                         |
|---------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Images / camera**                                                                                                 | Decoded on the device, EXIF rotation applied, downscaled to at most 1280 px on the long side, re-encoded as JPEG. Thumbnails are cached for the chat list. | The image, as an image input. **Requires a model that accepts images**; otherwise a clear error is shown. At most 8 images are included in the context of a request. |
| **PDF**                                                                                                             | Text extracted page by page on the device (PDFBox). Page boundaries are preserved. Up to 25 MB.                                                            | The extracted **text**, not the PDF. Scanned PDFs with no text layer are rejected; use OCR for those.                                                                |
| **TXT, CSV, JSON, XML, HTML** (and many source/config formats such as `md`, `yaml`, `log`, `kt`, `py`, `js`, `sql`) | Decoded locally (UTF-8 with fallback); HTML is reduced to readable text. Up to 10 MB.                                                                      | The extracted **text**.                                                                                                                                              |
| **DOCX, XLSX**                                                                                                      | Text is read from the Office file locally. Up to 25 MB.                                                                                                    | The extracted **text**.                                                                                                                                              |
| **Audio** (`m4a, mp3, wav, ogg, opus, flac, aac, webm`)                                                             | Uploaded to the transcription provider you chose in Voice settings, which must be OpenAI-style (`/audio/transcriptions`). Up to 25 MB.                     | The **transcript text**; the audio goes only to the transcription provider.                                                                                          |
| **Video**                                                                                                           | You choose 1 to 12 frames (default 6); stills are taken on the device (max 1024 px). Videos up to 500 MB / 60 min.                                         | The selected **frames as images**. The video itself is not sent and its audio is not heard.                                                                          |

Extracted document text is limited by a context budget of 60,000 characters per request. Attachment files are kept in app-private storage; the database stores only metadata.

> Never assume a provider accepts every format: images need an image-capable model, and Odin sends documents as text so they work with any text model.

---

## 🔍 OCR and document processing

Text recognition runs **entirely on the device**; nothing is uploaded.

| Script                     | Engine                              | Language data                                 |
|----------------------------|-------------------------------------|-----------------------------------------------|
| Latin (English, French, …) | Google ML Kit                       | Bundled with the app                          |
| Chinese                    | Google ML Kit                       | Bundled with the app                          |
| Persian                    | Tesseract (Tesseract4Android 4.9.0) | **Not bundled**: you import `fas.traineddata` |
| Arabic                     | Tesseract                           | **Not bundled**: you import `ara.traineddata` |
| Russian                    | Tesseract                           | **Not bundled**: you import `rus.traineddata` |

- Works on **images and PDFs** (including scanned ones). PDFs are rendered page by page; up to **20 pages** per run, with a notice when truncated.
- Pick the script, review and **edit the recognized text**, then add it to your message.
- The OCR dialog shows which languages are ready and which need data. Import files once (for example from the official `tessdata_fast` collection) and remove them later from the same dialog. Files up to 150 MB are accepted and stay on the device; Odin never downloads them for you.
- Tesseract is best on clean printed text; photos and handwriting are often misread, so always review the result.

---

## 🎙️ Voice and audio

| Feature              | How it works                                                                                                                                                                                                                                                                                                                                              |
|----------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Dictation**        | Uses Android's speech recognizer to fill the composer. Recognition language is selectable. Requires the microphone permission and a recognizer on the device.                                                                                                                                                                                             |
| **Read aloud (TTS)** | Reads replies with Android text-to-speech, paragraph by paragraph. Code blocks are skipped. Playback runs in a foreground media service with a controller: play/pause, previous/next paragraph, speed, pitch, voice selection, progress. Optional **auto-speak** for every finished reply, and adjustable speech rate. A *Test voice* button is provided. |
| **Voice recorder**   | Records AAC (`.m4a`) with pause, resume, discard and a live input-level meter. Recordings are saved on the device and listed with playback and delete.                                                                                                                                                                                                    |
| **Transcription**    | Choose a provider and model in Voice settings. Recordings and imported audio files are transcribed through an OpenAI-style `/audio/transcriptions` endpoint **only when you tap Transcribe**; the text is added to your message.                                                                                                                          |

**Permissions used:** `RECORD_AUDIO` (dictation and recording), `CAMERA` (photo capture), `POST_NOTIFICATIONS` and foreground-service media playback (read-aloud controller), plus `INTERNET`. Permissions are requested when a feature needs them; a denial shows a message and does not crash the app.

---

## 🧩 Memory and personalization

- **Memory** is a list of facts you add yourself (for example a name or preferences). Each item can be enabled or disabled; the screen shows total and active counts.
- When *Use memory* is on, enabled items are appended to the system prompt of **every chat**. Nothing is inferred or learned automatically.
- Memory items are stored on the device, are included in backups you export, and **are sent to your AI provider with your messages**, so avoid storing secrets there. Switching memory off sends nothing.
- **Personalization:** theme, accent color, text size, line spacing, reduced motion, interface language, default assistant, preferred provider/model, Auto Model and Free-only switches, speech settings, and cost preference are saved in DataStore.

---

## 🎨 User interface and design system

Odin has a Liquid Glass-inspired design language implemented in Compose (`design/`).

- **Glass surfaces:** translucent, bordered panels with soft highlights on the header, composer, menus, dialogs and cards, over an ambient dark/light background.
- **Compact chat composer:** a rounded glass field with attach, text, dictate and send/stop controls (44 dp touch targets, a 34 dp send disc).
- **Themes:** System, Dark, Light. **Accent colors:** Violet, Blue, Teal, Rose, Amber.
- **Motion:** subtle animations; **Reduce motion** stops looping animations.
- **Typography:** text-size and line-spacing sliders and a **Typography lab** that previews Persian, English, Arabic, Russian, Chinese, mixed-direction text, numbers, code and math, with automatic or forced LTR/RTL direction.
- **Fonts:** Persian and Arabic use the bundled **Dana Regular** (a third-party typeface). Latin, Cyrillic and Chinese use the system sans-serif, and code uses the system monospace. Inter and JetBrains Mono are **not** bundled.
- **RTL and LTR:** the interface mirrors for Persian and Arabic. **Message alignment is independent of the text language:** your messages are always on the physical right and the assistant's on the left, while the text inside each bubble follows its own direction.
- **Navigation:** chat with a drawer (conversation list, search, new chat), full-screen History (with folders and archive) and Bookmarks, a Settings hub with sub-screens, and Back handling throughout.
- **First launch:** splash screen, **language picker** with a live direction preview, and a five-page **onboarding** (providers, chat and files, voice, assistants/prompts/memory, privacy).
- **Responsive layout:** window-size helpers adapt content width on larger screens.
- **Accessibility:** content descriptions on icon buttons, a live-region announcement of recorder state, and reduced-motion support. A full accessibility audit has not been performed.
- **Brand:** a spear piercing an open ring with an ice-blue eye, used for the launcher icon (adaptive and monochrome), splash, and in-app logo.

---

## 🌍 Localization

Six interface languages are implemented, each with a full string resource set (the project's localization test checks that every language defines the same keys):

| Language                   | Direction |
|----------------------------|-----------|
| Persian (فارسی)            | RTL       |
| English                    | LTR       |
| Russian (Русский)          | LTR       |
| Chinese, Simplified (简体中文) | LTR       |
| French (Français)          | LTR       |
| Arabic (العربية)           | RTL       |

Choose a language at first launch or in **Settings → Language**, or follow the system language; unsupported system languages fall back to English. **Japanese is not implemented.** Translations were prepared by the project and have not been reviewed by native-speaking editors.

---

🖼️ Screenshot Gallery

Explore ODIN's interface through real application screenshots. The gallery is organized by feature, with consistent image sizing and clear descriptions.

«Screenshot specifications: Portrait orientation · 1080 × 2400 px · 9:20 aspect ratio · Dark theme · Sample data only · No real API keys.»

💬 Chat & Conversations

<table>
<tr>
<td align="center" width="50%">
<img src="docs/assets/screenshots/01-main-chat.png" width="220" alt="ODIN main chat interface"/>
<br/>
<strong>01 — Main Chat</strong>
<br/>
<sub>Chat interface with message bubbles, formatted responses and code blocks.</sub>
</td>
<td align="center" width="50%">
<img src="docs/assets/screenshots/02-liquid-glass-composer.png" width="220" alt="ODIN liquid glass message composer"/>
<br/>
<strong>02 — Message Composer</strong>
<br/>
<sub>Liquid Glass-inspired composer with attachment, voice input and send controls.</sub>
</td>
</tr>
<tr>
<td align="center" width="50%">
<img src="docs/assets/screenshots/09-attachments.png" width="220" alt="ODIN attachment interface"/>
<br/>
<strong>03 — Attachments</strong>
<br/>
<sub>File attachment previews and supported content displayed in the composer.</sub>
</td>
<td align="center" width="50%">
<img src="docs/assets/screenshots/10-voice-interaction.png" width="220" alt="ODIN voice interaction"/>
<br/>
<strong>04 — Voice Interaction</strong>
<br/>
<sub>Voice recording interface with recording controls and audio level visualization.</sub>
</td>
</tr>
</table>🔌 AI Providers & Models

<table>
<tr>
<td align="center" width="50%">
<img src="docs/assets/screenshots/03-ai-providers.png" width="220" alt="ODIN AI provider management"/>
<br/>
<strong>05 — Provider Management</strong>
<br/>
<sub>Configured AI providers, connection status and provider management.</sub>
</td>
<td align="center" width="50%">
<img src="docs/assets/screenshots/04-model-management.png" width="220" alt="ODIN model browser"/>
<br/>
<strong>06 — Model Browser</strong>
<br/>
<sub>Browse and manage available models with filtering and selection controls.</sub>
</td>
</tr>
</table>🗂️ Chat Library & Organization

<table>
<tr>
<td align="center" width="50%">
<img src="docs/assets/screenshots/05-chat-history.png" width="220" alt="ODIN chat history"/>
<br/>
<strong>07 — Chat History</strong>
<br/>
<sub>Search conversations and organize chats using groups and folders.</sub>
</td>
<td align="center" width="50%">
<img src="docs/assets/screenshots/06-bookmarks.png" width="220" alt="ODIN bookmarks"/>
<br/>
<strong>08 — Bookmarks</strong>
<br/>
<sub>Keep important messages accessible through the bookmarks collection.</sub>
</td>
</tr>
</table>⚙️ Settings & Application Information

<table>
<tr>
<td align="center" width="50%">
<img src="docs/assets/screenshots/07-settings.png" width="220" alt="ODIN settings"/>
<br/>
<strong>09 — Settings</strong>
<br/>
<sub>Application preferences, appearance and configuration options.</sub>
</td>
<td align="center" width="50%">
<img src="docs/assets/screenshots/08-about-github.png" width="220" alt="ODIN about and GitHub screen"/>
<br/>
<strong>10 — About ODIN</strong>
<br/>
<sub>Application information, developer attribution and GitHub repository access.</sub>
</td>
</tr>
</table>---

Adding screenshots: Place the original screenshots in "docs/assets/screenshots/" using the filenames shown above. The gallery will display them automatically once the corresponding image files are added.

For the complete screenshot capture checklist and recommended screen content, see "docs/SCREENSHOTS.md" (docs/SCREENSHOTS.md).


---

## 🏗️ Architecture

![Odin architecture](docs/assets/odin-architecture.png)

Single `:app` module, Clean Architecture layering with MVVM and Hilt dependency injection.

| Layer        | Package                                                               | Role                                                                        |
|--------------|-----------------------------------------------------------------------|-----------------------------------------------------------------------------|
| Presentation | `presentation/`                                                       | Compose screens and ViewModels exposing `StateFlow`                         |
| Design       | `design/`                                                             | Theme tokens, Liquid Glass system, shared components, logo                  |
| Domain       | `domain/model/`                                                       | Pure models: providers, requests, models, Free-only policy, prompt composer |
| Data         | `data/repo`, `data/remote`, `data/local`, `data/prefs`, `data/backup` | Repositories, OkHttp/Flow adapters, Room, DataStore, backup codec           |
| Core         | `core/`                                                               | Markdown, math, bidi text, crypto, errors, OCR/video planning, chat rules   |
| Media        | `media/`                                                              | Attachments, OCR engines, speech, recorder, video frames                    |
| DI           | `di/`                                                                 | Hilt modules                                                                |

**Chat flow:** `ChatViewModel` → `ChatRepository` stores the user message, checks the Free-only policy, inserts a streaming placeholder and streams through `ChatClient` and the provider adapter → in-memory draft for the UI, Room checkpoints → final state saved. More in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

---

## 🧰 Technology stack

Versions are read from `gradle/libs.versions.toml` and `app/build.gradle.kts`.

| Area        | Technology                                                                     |
|-------------|--------------------------------------------------------------------------------|
| Language    | Kotlin 2.2.20 (JVM target 17)                                                  |
| UI          | Jetpack Compose (BOM 2025.09.00), Material 3, Navigation Compose 2.9.5         |
| DI          | Hilt 2.58                                                                      |
| Persistence | Room 2.8.4 (schema v4, exported to `app/schemas`), DataStore Preferences 1.1.7 |
| Networking  | OkHttp 4.12.0, kotlinx.serialization, kotlinx.coroutines / Flow                |
| Documents   | pdfbox-android 2.0.27.0, ExifInterface                                         |
| OCR         | ML Kit text recognition (Latin and Chinese) 16.0.1, Tesseract4Android 4.9.0    |
| Security    | Android Keystore (AES-256-GCM)                                                 |
| Build       | Gradle 8.14.3, Android Gradle Plugin 8.11.1, KSP 2.2.20-2.0.4                  |
| Tests       | JUnit, MockWebServer, coroutines-test                                          |

---

## 📁 Project structure

```text
Odin/
├── app/
│   ├── schemas/                      Room schema exports
│   └── src/main/
│       ├── java/com/aura/ai/
│       │   ├── presentation/         chat, providers, models, settings, library, data, voice, start, nav
│       │   ├── design/               Theme, Liquid, Components, BrandIcons, Dimens
│       │   ├── domain/model/         pure Kotlin models and policies
│       │   ├── data/                 repo, remote, local, prefs, backup
│       │   ├── core/                 text, ocr, doc, video, security, net, chat, i18n, error
│       │   ├── media/                attachments, OCR, voice, speech service, video frames
│       │   └── di/                   Hilt modules
│       └── res/                      drawables, font, xml, values + values-{fa,ru,zh,fr,ar}
├── docs/                             architecture, providers, installation and other guides
├── tools/                            pure-logic verifier, static checker, string and asset scripts
├── gradle/                           version catalog and wrapper
└── settings.gradle.kts
```

The Kotlin package and application ID remain `com.aura.ai`, the project's original name. They are kept deliberately so existing installs, the database and backups stay compatible. The product name shown to users is **Odin**.

---

## 📋 Requirements

| Item                  | Value                                                            |
|-----------------------|------------------------------------------------------------------|
| Minimum Android       | 8.0 (API 26)                                                     |
| Target / compile SDK  | 35 / 36                                                          |
| JDK                   | 17                                                               |
| Gradle                | 8.14.3 (via the included wrapper)                                |
| Android Gradle Plugin | 8.11.1                                                           |
| IDE                   | A recent stable Android Studio with Android SDK Platform 36      |
| Network during build  | Google Maven, Maven Central, and JitPack (for Tesseract4Android) |

## 📲 Installation

No prebuilt APK is attached to this repository; build the app from source.

```bash
git clone https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client.git
cd Odin-Multi-Provider-AI-Client
```

Open the folder in Android Studio (**File → Open**), let Gradle sync, then run the `app` configuration on a device or emulator.

## 🔨 Build instructions

**Windows (PowerShell or cmd)**

```bat
gradlew.bat :app:assembleDebug
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:lintDebug
```

**macOS / Linux**

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. Install it with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

**JitPack / Tesseract.** Tesseract4Android 4.9.0 is only published on JitPack; `settings.gradle.kts` limits JitPack to that library. If JitPack is unreachable, place `tesseract4android-4.9.0.aar` in `app/libs/` and the build uses it.

**Release builds** enable R8 minification (`app/proguard-rules.pro`) and strict lint (`app/lint.xml`). No signing configuration is included; use your own keystore and never commit it.

---

## 🚀 Initial setup

1. Launch Odin and choose a **language**.
2. Read the short **onboarding**, or skip it.
3. Open **Providers → +**, pick a **preset** (or *Custom*), and fill in your key.
4. Tap **Test connection**, then **Browse models** and choose a model.
5. Return to chat and send a message.

### Provider configuration

| Provider                                                 | What you need                                                                                                                                                |
|----------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| OpenRouter, OpenAI, Groq, DeepSeek, Mistral, Together AI | Account and API key from the provider; use the preset, then pick a model                                                                                     |
| Anthropic                                                | Anthropic API key (sent as `x-api-key`)                                                                                                                      |
| Google Gemini                                            | Gemini API key (sent as `x-goog-api-key`)                                                                                                                    |
| Ollama                                                   | Ollama running on a computer on your network and reachable at its **LAN IP** (not `localhost`, which means the phone itself); optional key if you protect it |
| LM Studio                                                | LM Studio's local server enabled and reachable at its LAN IP; no key normally                                                                                |
| Custom REST                                              | Endpoint, method, auth, JSON body template (`{{model}}`, `{{prompt}}`, `{{messages_json}}`), reply text path, optional stream path                           |

### API key configuration

Enter the key in the provider form. It is encrypted before it is stored (see below) and is shown only as masked input. You can remove all stored keys at once from **Settings → Data & privacy**.

---

## 💾 Data storage

| Data                                                                                                                        | Where                                                                                       |
|-----------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------|
| Conversations, messages, bookmarks, folders, assistants, memory, prompts, providers, attachment metadata, model preferences | Room database (`aura.db`, schema v4, additive migrations 1→2→3→4, no destructive migration) |
| Settings (theme, accent, language choice, switches, speech, Auto Model, Free-only, last chat, onboarding state)             | DataStore                                                                                   |
| Attachment files and recordings                                                                                             | App-private storage                                                                         |
| API keys                                                                                                                    | Encrypted values in the provider records                                                    |

**Export and import**

- Export everything as a JSON backup, export one conversation, or export a conversation as **Markdown**.
- Backups contain conversations, providers (**without API keys**), assistants, memory and prompts. **Attachment files are not included**.
- Import validates the whole file first and changes nothing if it is invalid. Existing data is never overwritten; choose to *skip duplicates* or *import them as copies*.

**Selective cleanup (Settings → Data & privacy)**: a storage breakdown (database, attachments, recordings, cache), *Clear cache*, *Delete attachments* and *Remove all API keys*, each behind a confirmation (chats are deleted individually from History or the drawer, and memory has its own *Clear all*). `allowBackup` is disabled, so Android's automatic cloud backup does not copy app data.

---

## 🔐 Security and privacy

- **Keys at rest:** each API key is encrypted with **AES-256-GCM** using a key held in the **Android Keystore**, before it is written to the database. Keys are not logged, not shown in the UI after entry, and never included in backups or exports.
- **In transit:** requests use HTTPS for public hosts. Plain HTTP is allowed only for localhost and private-network addresses, with a warning, and credentials are refused over HTTP to public hosts. Cleartext is also hard-denied in the network security config for well-known API domains.
- **No tracking:** Odin has no account, analytics or telemetry.
- **What leaves your device:** only what you send. Message text, enabled memory, extracted document text, selected images or video frames, and (only when you tap Transcribe) audio go to the provider **you** configured.
- **Provider responsibility:** how a provider stores, logs, trains on or retains your data is governed by that provider's own terms and privacy policy, not by Odin.
- **Limits:** a key entered into any client app cannot be guaranteed inaccessible to someone with sufficient access to an unlocked or compromised device. Odin does not claim anonymity or absolute security. Local data is stored in app-private storage but is not separately encrypted by Odin.

Report vulnerabilities as described in [`SECURITY.md`](SECURITY.md).

---

## ✅ Testing and verification

Each statement is labeled by who or what verified it.

| Status                                                    | Item                                                                                                                                                                                                                                                                                                                                                                        |
|-----------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| ✅ **Verified by the developer**                           | The app was built, installed on a **physical Android device**, launched and used. The developer reports that the application and its features work correctly.                                                                                                                                                                                                               |
| ✅ **Verified by automated run (this README's audit)**     | `tools/verify-pure-logic.sh`: **244 of 270 unit tests executed and passed** (0 failed). These cover provider request/response building, SSE/NDJSON parsing, Free-only policy, Markdown and math parsing, bidi text, backup codec, OCR and video planning, conversation tail and regenerate rules, stream throttling, composer rules, localisation key parity, and branding. |
| ✅ **Verified by automated run**                           | `tools/static_check.py`: heuristic source check completed, 2 known false positives (reported, not hidden). Secrets scan: no API keys, tokens or private keys found; no `local.properties`, keystores or `.env` files present.                                                                                                                                               |
| 🔎 **Verified by source inspection**                      | Feature inventory in this README, provider endpoints and headers, permissions, versions, supported file types and limits.                                                                                                                                                                                                                                                   |
| ⏳ **Not independently verified in the audit environment** | A Gradle build, lint run and APK assembly (the audit environment has no Android SDK or package network access); the 26 tests that need OkHttp/MockWebServer; behaviour on a device (relies on the developer's testing above); live calls to each provider.                                                                                                                  |

Run the full suite yourself with `./gradlew :app:testDebugUnitTest`. No CI badge is shown because no CI result is published.

---

## ⚠️ Known limitations

- **Providers differ.** Image input, pricing, context length and transcription depend on the provider and model; Odin shows only reported values.
- **Scanned PDFs** have no extractable text and are rejected by the PDF attachment path; use **OCR** for them. OCR reads at most 20 pages per run.
- **Tesseract languages** (Persian, Arabic, Russian) need language data that you import. Handwriting and photographed text are often misread.
- **Video:** only selected frames are sent; audio and motion are not analyzed.
- **Audio transcription** requires an OpenAI-style `/audio/transcriptions` endpoint and a provider that offers it.
- **Custom REST** has no model list and works only with APIs you describe correctly.
- **Memory** is manual and is sent to the provider with every message while enabled.
- **Math** covers a practical LaTeX subset; anything else is shown as source.
- **Fonts:** Inter and JetBrains Mono are not bundled; system fonts are used for non-Persian/Arabic text.
- **Languages:** Japanese is not implemented; translations have not had a native-speaker review.
- **Backups** exclude API keys and attachment files; keys must be re-entered after restoring on a new device.
- The sample greeting shown in the language picker still reads "AURA" (the project's former name).

---

## 🗺️ Roadmap

Ideas under consideration, with no dates or commitments:

- Windowed loading for very long conversations
- Baseline profile and further performance profiling
- Instrumented and Compose UI tests
- A tagged release with a signed APK
- Optional bundled Inter and JetBrains Mono fonts
- Additional interface languages

See [`docs/ROADMAP.md`](docs/ROADMAP.md).

---

## 🛠️ Troubleshooting

| Problem                                         | What to try                                                                                                                                                                 |
|-------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| *Can't reach the server*                        | Check the base URL and your connection. For Ollama / LM Studio use the computer's LAN IP, make sure the phone is on the same network and the server listens on the network. |
| *Provider rejected your API key*                | Re-enter the key; check the provider account and that the key matches the selected protocol.                                                                                |
| *Model or endpoint not found*                   | Refresh the model list or correct the model ID and base URL (many providers need `/v1` in the base URL).                                                                    |
| *Free-only mode blocked this request*           | The model is paid or its price is not reported. Choose a model with the **Free** badge, use a local server, or turn the mode off.                                           |
| *This model doesn't support that kind of input* | Pick a model whose details list image input, or remove the image.                                                                                                           |
| *Plain HTTP refused*                            | Use `https://` for public servers; HTTP is allowed only on localhost and private networks.                                                                                  |
| *OCR language needs a file*                     | Import the matching `.traineddata` file in the OCR dialog.                                                                                                                  |
| *No text-to-speech voice*                       | Install a voice for the language in Android's text-to-speech settings.                                                                                                      |
| *Speech recognition unavailable*                | Install or enable a speech recognition service on the device.                                                                                                               |
| *Gradle cannot resolve Tesseract*               | Check JitPack access or place `tesseract4android-4.9.0.aar` in `app/libs/`.                                                                                                 |

---

## 🤝 Contributing

Issues and pull requests are welcome. Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) first, keep changes focused, never commit keys or keystores, and state which checks you actually ran. Issue and pull request templates are provided in `.github/`.

## 📜 License

Odin and its original assets (logo, icon and artwork) are the work of **Amir Ali Rezaei**, who holds the rights to the project. The license terms that apply to the repository are those published with it by the author; this README does not add to or change them.

Third-party libraries keep their own licenses (listed inside the app under *About → Open-source licenses* and in [`docs/FONTS_AND_LICENSES.md`](docs/FONTS_AND_LICENSES.md)). The **Dana** typeface is a third-party font by FontIran.

## 👤 Developer and credits

**Created by Amir Ali Rezaei**
GitHub: [@DOS-Knight](https://github.com/DOS-Knight)

Built with Kotlin, Jetpack Compose, Hilt, Room, OkHttp, ML Kit, Tesseract4Android, pdfbox-android, and the AndroidX libraries.

## 💬 Support and contact

- Bug reports and feature requests: [GitHub Issues](https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client/issues)
- Security reports: see [`SECURITY.md`](SECURITY.md)
- Repository: [github.com/DOS-Knight/Odin-Multi-Provider-AI-Client](https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client)

<div align="center">

<sub>ODIN, Multi-Provider AI Client · Created by Amir Ali Rezaei</sub>

</div>
