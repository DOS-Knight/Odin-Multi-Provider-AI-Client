# Installation

No prebuilt APK is published. Verification status of the build is in [TESTING.md](TESTING.md).

## Requirements
- To run: Android 8.0 (API 26) or newer.
- To build: Android Studio (recent stable) with Android SDK Platform 36, JDK 17, and internet access to Google Maven, Maven Central and JitPack.

## Open in Android Studio
1. `git clone https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client.git`
2. **File → Open** the cloned folder and let Gradle sync (Gradle 8.14.3 via the included wrapper).
3. Run the `app` configuration on a device or emulator.

## Command line
```bash
./gradlew :app:assembleDebug      # Windows: gradlew.bat :app:assembleDebug
```
The debug APK is written to `app/build/outputs/apk/debug/`.

## Tesseract4Android and JitPack
Persian/Arabic/Russian OCR uses Tesseract4Android 4.9.0, which is published on JitPack. `settings.gradle.kts` restricts JitPack to that library's group. If JitPack is unreachable, download `tesseract4android-4.9.0.aar`, place it in `app/libs/`, and the build uses it instead.

## OCR language data
Not bundled and never downloaded. To use Persian, Arabic or Russian OCR, import `fas.traineddata`, `ara.traineddata`, `rus.traineddata` from the OCR dialog. Check the licence of the data set you choose.

## First launch
Pick a language, then add a provider (Providers → +). You need your own API key, or a local Ollama / LM Studio server on your network.

## Release builds
`release` has R8 minification enabled (`app/proguard-rules.pro`). Lint errors fail the build (`app/lint.xml`). No signing configuration is committed; create your own keystore and keep it out of the repository.
