# Changelog

Format follows Keep a Changelog. No release has been published yet; `1.0.0-rc1` is the version string in `app/build.gradle.kts`.

## [Unreleased]
### Added
- Odin identity: spear-and-ring logo, adaptive and monochrome launcher icons, splash, all six languages.
- Compact Liquid Glass composer, shared glass header, dialogs and menus.
- Streaming pipeline with in-memory draft (about 80 ms) and 2 s database checkpoints.
- "Created by Amir Ali Rezaei" and a GitHub Repository link in About.
- GitHub documentation, templates, banner, social preview, architecture diagram, screenshot placeholders.
### Fixed
- Message bubbles pinned to physical sides in every language.
- Regenerate no longer leaves an old error beside the new reply; deletion by position, files removed only for deleted rows.
- Compile errors reported by the maintainer's first Gradle build (nested comment, missing imports, composable context, invalid navigation imports, `LiveRegionMode.Off`).
### Known
- No full Gradle build, lint, APK or device test is recorded yet. See docs/TESTING.md.
