# Fonts and third-party licences

## Fonts actually bundled
| Font | File | Used for | Licence status |
|---|---|---|---|
| Dana Regular | `app/src/main/res/font/dana_regular.ttf` | Persian and Arabic UI text and Arabic-script runs inside any message | Supplied by the project owner. Dana is a commercial font from FontIran; its own metadata says a licence is needed from fontiran.com. **The owner must hold a licence that covers distributing it inside an app before any public release.** Only the Regular weight exists, so bold is synthesised by Android. |

## Fonts NOT bundled
Inter and JetBrains Mono are **not** in the project. Latin text uses the system sans-serif (`FontFamily.SansSerif`) and code uses the system monospace. To add Inter (SIL OFL 1.1) or JetBrains Mono (SIL OFL 1.1), put the `.ttf` files in `res/font`, swap `LatinFamily` / `CodeFamily` in `design/Theme.kt`, and ship the OFL text with the app. Chinese and Russian use the system fonts.

## Libraries with licence obligations
* **ML Kit text recognition** (`com.google.mlkit:text-recognition`, `-chinese`): used under the Google ML Kit terms of service; free, models are bundled in the APK (offline). Check Google's current terms before publishing.
* **Tesseract OCR / Tesseract4Android** (Apache-2.0): native OCR engine used for Persian, Arabic and Russian. **No language data is bundled.** `fas/ara/rus.traineddata` is supplied by the user (e.g. the Apache-2.0 `tessdata_fast` set from the Tesseract project; check its current licence), stored privately in the app and excluded from backups.
* **pdfbox-android** (Apache-2.0), **OkHttp** (Apache-2.0), AndroidX / Compose / Room / Hilt (Apache-2.0), **kotlinx** libraries (Apache-2.0). Include the Apache-2.0 notice in the distributed app.

## Glyph coverage
Dana covers Persian and Arabic letters, digits and common punctuation. Glyph coverage was inspected with fontTools during development; characters outside its coverage fall back to the system font.
