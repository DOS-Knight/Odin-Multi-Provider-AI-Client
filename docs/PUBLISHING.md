# Publishing guide

Nothing here has been run for you: no repository was created or pushed. Do these steps yourself. **Before the first public push, read the Dana font and licence notes in `docs/ASSET_GUIDE.md`.**

## 0. Pre-flight
```bash
git --version
python3 tools/static_check.py app/src
grep -rIlE "sk-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,}|ghp_[0-9A-Za-z]{30,}|BEGIN (RSA |EC )?PRIVATE KEY" . --exclude-dir=.git || echo "no matches"
```
Confirm no `local.properties`, `*.jks`, `*.keystore` or `.env` files exist in the folder.

## 1. New, empty remote
Create `Odin-Multi-Provider-AI-Client` under `DOS-Knight` on GitHub **without** a README or licence, then:
```bash
git init -b main
git add .
git status            # review the list: no secrets, no build folders
git commit -m "Initial public release candidate of Odin"
git remote add origin https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client.git
git push -u origin main
```

## 2. Remote already has content
Never force-push. Fetch and look first:
```bash
git init -b main
git remote add origin https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client.git
git fetch origin
git log --oneline origin/main | head
```
Then integrate on a branch and open a pull request:
```bash
git checkout -b github-professional origin/main   # start from the remote history
# copy or merge the new files over, review with: git diff
git add -A && git commit -m "Add professional documentation and assets"
git push -u origin github-professional
```

## 3. Later README or doc updates
```bash
git add README.md docs
git commit -m "Update documentation"
git push
```

## 4. Social preview
Repository → **Settings** → **General** → **Social preview** → **Edit** → upload `docs/assets/odin-social-preview.png`.

## 5. Real screenshots
Overwrite the ten files in `docs/assets/screenshots/` (see `docs/SCREENSHOTS.md`), then `git add docs/assets/screenshots && git commit -m "Add real screenshots" && git push`.

## 6. Profile README
1. On GitHub create a **public** repository named exactly `DOS-Knight` (same as your username).
2. Copy `profile/README.md` to the root of that repository as `README.md`, commit and push. GitHub shows it on your profile.

## 7. Repository settings (optional)
Description: *Multi-provider, multimodal AI client for Android with a Liquid Glass UI.* Topics: `android`, `kotlin`, `jetpack-compose`, `ai`, `llm`, `material3`, `openai`, `ollama`. Enable *Private vulnerability reporting* (Settings → Code security).

## 8. Use Actions
Actions tab → *Android build (manual)* → *Run workflow*. Record the outcome in `docs/TESTING.md`.
