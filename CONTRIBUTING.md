# Contributing to Odin

Thanks for helping. Please open an issue first for anything larger than a small fix.

## Ground rules
- Keep existing features working; do not replace real implementations with placeholders.
- Never commit API keys, tokens, keystores, `local.properties` or personal data. If you find one, report it via [SECURITY.md](SECURITY.md).
- Do not claim something is tested or built unless you ran it.
- Application screenshots in docs must be real captures from the app.
- Keep the package name, application ID and Room history compatible; add migrations instead of destructive changes.

## Setup
See [docs/INSTALLATION.md](docs/INSTALLATION.md). Run before opening a PR:
```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
bash tools/verify-pure-logic.sh
python3 tools/static_check.py app/src
```
Say in the PR which of these you actually ran.

## Code style
Kotlin official style. Compose: hoist state, keep composables free of heavy work, use stable keys in lists. User-visible text goes in `res/values*/strings.xml` for all six languages (the localisation test checks parity); `tools/add_strings.py` and `tools/gen_strings.py` help.

## Pull requests
Small, focused, with a description of what changed and how you verified it. Use the PR template.
