# Testing and verification

Labels: **pure-logic** = Kotlin code with no Android/Room/OkHttp dependency, compiled and run with the Kotlin compiler and JUnit outside Gradle; **not verified** = never executed.

## What has actually been run
| Check | Result |
|---|---|
| `bash tools/verify-pure-logic.sh` | 244 executed, 244 passed, 26 not executed, 270 total (the 26 need OkHttp/MockWebServer) |
| `python3 tools/static_check.py app/src` | heuristic source checker (nested comments, common Compose imports, composable context); not a compiler; 2 known false positives |
| XML well-formedness and `R.string` references | checked by script |

## What has not been verified in this repository
`./gradlew :app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`, device or emulator runs, accessibility testing, profiling. The maintainer's earlier real builds passed `kspDebugKotlin` and exposed compile errors that were then fixed; no later full build result is recorded here. A green pure-logic run is **not** proof that the Android app compiles.

## Test suites (app/src/test)
Provider adapters (request/response parsing), SSE/NDJSON parsing, custom REST engine, free-only policy, Markdown and math, bidi text, localisation parity (six languages), backup codec, OCR planning and native-call guard, bounded copy, video frame planning, conversation tail and regenerate rules, stream throttle and overlay, composer rules, branding and repository URL.

## Running
```bash
bash tools/verify-pure-logic.sh         # needs a Kotlin compiler (e.g. from a Gradle distribution) and JUnit on the machine
./gradlew :app:testDebugUnitTest        # full unit test task, needs the Android SDK
```
`.github/workflows/android.yml` runs the Gradle tasks on demand (manual trigger) so you can record the first real result.
