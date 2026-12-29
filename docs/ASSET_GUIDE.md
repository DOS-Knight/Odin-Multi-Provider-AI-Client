# Asset guide

## Brand assets (`docs/assets/`)
| File | Purpose | Notes |
|---|---|---|
| `odin-github-banner.png` / `.svg` | README hero, 2400 × 800 (3:1) | Uses the real Odin mark |
| `odin-social-preview.png` / `.svg` | GitHub social preview, 1280 × 640 | See upload steps below |
| `odin-logo.png` / `.svg` | Square logo with background | |
| `odin-mark.png` / `.svg` | Transparent mark only | |
| `odin-architecture.png` / `.svg` | Architecture diagram | Matches `docs/ARCHITECTURE.md` |
| `screenshots/*.png` | **Placeholders** for real app screenshots | See `docs/SCREENSHOTS.md` |

The mark's geometry is identical to the Android launcher icon (`app/src/main/res/drawable/ic_launcher_foreground.xml`). Regenerate everything with `python3 tools/assets/make_assets.py` (needs `rsvg-convert`; wordmark set in Inter, SIL OFL, rasterised into the PNGs). Never generate or edit application screenshots.

### Upload the social preview
GitHub repository → **Settings** → **General** → **Social preview** → **Edit** → *Upload an image* → choose `docs/assets/odin-social-preview.png` (1280 × 640, under 1 MB).

## Third-party assets and permissions
- **Dana Regular** (`app/src/main/res/font/dana_regular.ttf`): a commercial font from FontIran. Publishing it in a **public** repository redistributes it. Confirm your licence covers that, or remove the file from the public repository and let contributors supply their own (the build references `R.font.dana_regular`, so the file is needed to compile; a licence-safe alternative is to replace it with an open-licensed Arabic-script font such as Vazirmatn, SIL OFL, and update the font family in `design/Theme.kt`).
- Tesseract4Android (Apache-2.0), ML Kit (Google terms), pdfbox-android, OkHttp, AndroidX, Compose, Room, Hilt (Apache-2.0). See `docs/FONTS_AND_LICENSES.md`.
- Launcher icon, logo and banner are original work created for this project.
- No images from other sources are bundled.

## Licence decision
The repository currently has **no LICENSE file**, so legally all rights are reserved and others may not reuse the code. That is a choice only you can make. Common options:
- **MIT** or **Apache-2.0**: permissive; Apache-2.0 adds an explicit patent grant (matches the Android ecosystem).
- **GPL-3.0** or **AGPL-3.0**: derivative works must stay open source.
- **Keep it proprietary**: leave as is (and consider whether the repository should be private).
Compare them at choosealicense.com, then add the text as `LICENSE` and update the README licence section. Do not publish third-party assets under your licence unless you have the right to.
