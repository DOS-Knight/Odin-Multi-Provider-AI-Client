# Screenshot capture guide

**Application screenshots must be real captures from the running Odin app.** The files in `docs/assets/screenshots/` are placeholders that say *REAL ODIN SCREENSHOT REQUIRED*. They are not screenshots and must not be presented as such.

## How to replace a placeholder
1. Capture the screen on a real device or emulator (power + volume-down, or Android Studio's Logcat/Device Manager screenshot tool).
2. Save it as PNG with the **exact filename** below.
3. Overwrite the placeholder in `docs/assets/screenshots/`.
4. Commit. The README gallery already references these names, so nothing else changes. Keep each file under about 1 MB (crop the status bar if you wish).

Use a **dummy provider and sample text**. Never capture a real API key, personal conversation or private file name. Dark theme is recommended for the gallery (the app's primary look).

| # | File | Screen | Suggested state | Should be visible | Orientation |
|---|---|---|---|---|---|
| 1 | `01-main-chat.png` | Chat | A short conversation with one user and one assistant message, one code block | Header with model pill, both bubbles on their sides, message actions | Portrait |
| 2 | `02-liquid-glass-composer.png` | Chat | Keyboard closed, a few words typed | The rounded glass composer: attach, text, dictate, send | Portrait (crop to the lower half if you like) |
| 3 | `03-ai-providers.png` | Drawer → Providers | Two or three providers with status chips; no keys shown | Provider cards, add button | Portrait |
| 4 | `04-model-management.png` | Provider → Browse models | List loaded, filter chips visible | Search field, Free/Images/Favourites/Recent chips, model rows | Portrait |
| 5 | `05-chat-history.png` | History | Several chats with previews, one favourite, a folder chip | Search, filter chips, date groups | Portrait |
| 6 | `06-bookmarks.png` | Bookmarks | At least two bookmarked messages | Cards with conversation title and role chip | Portrait |
| 7 | `07-settings.png` | Settings hub | Top of the list | Icon rows: appearance, language, AI, voice, data, about | Portrait |
| 8 | `08-about-github.png` | Settings → About | Scrolled to the creator card | "Created by Amir Ali Rezaei" and the GitHub Repository button | Portrait |
| 9 | `09-attachments.png` | Chat | Composer with an attached image or document chip | Attachment strip inside the composer | Portrait |
| 10 | `10-voice-interaction.png` | Voice recorder | A recording in progress or one saved recording | State chip, timer, level meter, controls | Portrait |

Recommended resolution: native device resolution, ideally 1080 × 2400 (about 9:20). Do not edit the UI. Optional: add a device frame **only** around a real capture.

Screens 1–10 all exist in the source. Whether they look as intended has not been confirmed on a device, which is one more reason to capture them yourself.
