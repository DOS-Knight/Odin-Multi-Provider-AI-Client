# Architecture

![Odin architecture](assets/odin-architecture.png)

Single Gradle module (`:app`), Clean Architecture layering with MVVM, Hilt for dependency injection. The Kotlin package is `com.aura.ai` (historical name, kept for compatibility).

## Layers
| Package | Responsibility |
|---|---|
| `presentation/` | Compose screens and ViewModels (chat, history, providers, models, settings, library, voice, data, start, nav). State is exposed as `StateFlow` and collected with `collectAsStateWithLifecycle`. |
| `design/` | Theme tokens and palettes (`Theme.kt`), the Liquid Glass system and logo (`Liquid.kt`), shared components (`Components.kt`), brand icon (`BrandIcons.kt`). |
| `domain/model/` | Pure Kotlin models: `ProviderConfig`, `ProviderType`, `ChatRequest`, `ModelInfo`, `FreePolicy`. |
| `data/remote/` | `ChatClient` (OkHttp + Flow), one `ProviderAdapter` per protocol, `SseParser`, the custom-REST engine. |
| `data/local/` | Room database (schema v4, exported to `app/schemas`), entities, DAOs, additive idempotent migrations 1→2→3→4. |
| `data/prefs/` | DataStore settings, with a corruption handler that falls back to defaults. |
| `data/repo/` | `ChatRepository`, `ProviderRepository`, `ModelRepository`. |
| `core/` | Markdown and math, bidi text, Keystore crypto, error mapping, bounded file copy, OCR planning/native-call guard, video frame planning, chat rules (`ConversationTail`, `Throttle`, `StreamOverlay`, `ComposerRules`). |
| `media/` | Attachments, OCR engines (ML Kit, Tesseract), TTS, recorder. |
| `di/` | Hilt modules. |

## Chat request flow
1. `ChatViewModel.send` stores the user message first (`ChatRepository.addUserMessage`).
2. `ChatRepository.generate` removes any stale failed assistant tail, checks the Free-only policy, inserts a streaming placeholder row and streams via `ChatClient`.
3. While streaming, the visible text comes from an in-memory draft refreshed about every 80 ms; Room is checkpointed about every 2 s and written finally on completion, cancellation or error.
4. A reply left in the streaming state by a process kill is marked interrupted at next launch and keeps its last checkpointed text.
5. Regenerate drops the failed or old assistant message by position (never a user message), then generates again; a repeated tap cannot start a second request.

## UI direction
Message rows are laid out left-to-right so the user's bubble is always physically on the right and the assistant's on the left; the content inside re-provides the real layout direction so Persian and Arabic text render and align right-to-left.

## Security and data
API keys: Android Keystore AES-256-GCM before storage in Room, never logged. Backups exclude keys and attachment files. Room stores attachment metadata only; files live in app-private storage.
