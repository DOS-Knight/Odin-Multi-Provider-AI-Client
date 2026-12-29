# AI providers

Odin has one adapter per wire protocol (`data/remote/ProviderAdapter.kt`, `AdvancedAdapters.kt`, `CustomRest.kt`). Presets only pre-fill the name, protocol and base URL; **model IDs are never guessed**. Pick a model from the live list (`Browse models`) or type it.

Authentication is configurable per provider: default for the protocol, Bearer, a custom header name, or none. Extra headers go one per line as `Name: value`. Plain `http://` is allowed only for localhost and private-network hosts.

| | OpenAI-compatible | OpenAI Responses | Anthropic | Gemini | Ollama | Custom REST |
|---|---|---|---|---|---|---|
| Chat endpoint | `POST {base}/chat/completions` | `POST {base}/responses` | `POST {base}/messages` | `{base}/models/{model}:streamGenerateContent?alt=sse` | `POST {base}/api/chat` | URL, method and JSON body template you define |
| Default credential | `Authorization: Bearer` | `Authorization: Bearer` | `x-api-key` + `anthropic-version: 2023-06-01` | `x-goog-api-key` | optional Bearer | none, Bearer, header or query, your choice |
| Model list | `GET {base}/models` | via the provider's models endpoint | provider models endpoint | provider models endpoint | `GET {base}/api/tags` | **none**: Test sends a real ping |
| Streaming | SSE | SSE (`response.output_text.delta`) | SSE | SSE | NDJSON | only when a stream path is set (SSE or NDJSON) |

## Per-provider notes
**OpenAI-compatible.** Works with any service that implements `/chat/completions` (examples with presets: OpenAI, OpenRouter, Groq, DeepSeek, Mistral, Together AI; LM Studio on your LAN). Capabilities such as pricing, context length and image input are only shown when the provider's model list reports them (OpenRouter does). Compatibility is not guaranteed for services that deviate from the OpenAI format.

**OpenAI Responses.** Uses `input` and `instructions`. Available only for services that implement the Responses API.

**Anthropic.** `max_tokens` is required by the API; Odin defaults it to 4096 unless the assistant or provider sets another value.

**Gemini.** Key is sent in the `x-goog-api-key` header. Base URL `https://generativelanguage.googleapis.com/v1beta`.

**Ollama.** Run Ollama on your computer and use its **LAN IP** (not `localhost`, which on a phone means the phone) and port 11434. Your phone must reach the computer; Ollama must be configured to listen on the network. Local models count as free for Free-only mode.

**Custom REST.** For documented HTTP APIs that are not OpenAI-shaped. You set endpoint, method, headers, a JSON body template (placeholders such as `{{model}}`, `{{prompt}}`, `{{messages_json}}`), the JSON path of the reply (for example `choices[0].message.content`) and optionally a stream path. Arbitrary websites are not automatically compatible.

## Free-only mode
When on, a request is sent only if the model is confirmed free (provider-reported price of 0 or a `:free` suffix) or the provider is local (Ollama or a private-LAN host). An unknown price is treated as **not** free. There is no silent fallback to a paid model.

## What is not verified
No provider has been tested live from this repository's records. Adapters are covered by request-building and parsing unit tests; 26 of those tests need OkHttp/MockWebServer and have not been run. Image input, audio transcription and model-list parsing depend on what each service actually returns.
