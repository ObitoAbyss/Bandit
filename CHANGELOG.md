# Changelog

## v1.2.0
- **Dynamic Quick Settings Tile Icons**: The Quick Settings tile now switches its vector icon live to reflect the active network band (`Auto`, `5G`, `5G+`, `4G`, `3G`, `2G`, or `Custom`) instead of showing a static `5G` icon. Also highlights `4G Only` as active during **3-Way Cycle** and any locked step during **Custom Cycle**.
- **Custom Cycle Mode (2–5 Steps)**: Added a new **Custom Cycle** mode (`CustomCycle.kt`, `CustomCycleEditorSheet.kt`) where users can build, reorder, and save their own 2–5 step sequence from curated presets (`Normal`, `5G Only`, `5G + 4G`, `4G Only`, `4G + 3G`, `3G Only`, `2G Only`) or mix raw `5G / 4G / 3G / 2G` bands, with consecutive duplicate prevention, VoLTE-only carrier warnings, and live `(step/total)` progress in the tile subtitle and Control screen button.
- **Responsive README Screenshots**: Updated `README.md` to use percentage-based `width="48%"` sizing for dynamic 2×2 scaling across desktop and mobile screens.
- **Unit Tests**: Added `CustomCycleTest.kt` covering codec sanitization, custom bitmask helpers, and multi-step `NetworkTransitionEngine` restoration.

## v1.1.1
- **GitHub Markdown Changelog Renderer**: Added a lightweight, zero-dependency Compose Markdown renderer (`MarkdownChangelog.kt`) to the In-App Updater sheet supporting headings, bold/italic/strikethrough, inline code, scrollable fenced code blocks, bullet/numbered/task lists, blockquotes, dividers, clickable links, and Markdown tables.
- **Markdown Unit Tests**: Added `MarkdownParserTest.kt` covering block and inline GitHub Markdown parsing.
- **Repository Documentation & Screenshots Gallery**: Added `docs/SETUP.md`, `docs/TROUBLESHOOTING.md`, `CONTRIBUTING.md`, `docs/screenshots/README.md`, and a 4-slot screenshot showcase + rounded `style=flat` badges on `README.md`.

## v1.1.0
- **Crash-Safe Network Restoration**: Redesigned per-SIM restoration state machine (`NetworkTransitionEngine`) tracking Bandit session ownership, capturing original LTE/NR+LTE/custom configurations, preserving `PENDING_UNCERTAIN` snapshots on unverified outcomes, and respecting external Android Settings changes.
- **Reliable Quick Settings Switching**: Separated switch coroutines from tile refresh coroutines (`TileOperationCoordinator`) so closing the notification shade never cancels an active network switch, prevented rapid double-taps, and added event-driven cold-start Shizuku binder waiting.
- **Honest Verification**: Distinguished `VERIFIED_SUCCESS`, `ACCEPTED_UNVERIFIED`, `MISMATCH`, and `FAILED` outcomes across logs and UI; stopped cascading into fallback setters once a setter accepts.
- **Bitmasks, Legacy Compatibility & Safe SIM Resolution**: Separated `MASK_DEFAULT_AUTO` and `MASK_GLOBAL_AUTO`, added full AOSP `RILConstants` legacy mode mapping without silent Auto coercion, and replaced hardcoded `subId = 1` fallback with safe `SimResolution`.
- **Hardened In-App Updater**: Added GitHub asset `digest` + release-notes SHA-256 verification, exact file size checks, package & signing-certificate (including v3 rotation and multi-signer) validation, HTTP redirect/status checks, partial-file cleanup, and full SemVer 2.0 pre-release comparison.
- **CI, Signing & Testing**: Aligned Gradle wrapper and CI on Gradle `8.11.1`, enforced permanent signing for public releases, split `MainActivity.kt` into modular screen files, and added unit tests under `app/src/test/`.

## v1.0.0
- Initial open-source release of **Bandit** (`com.obitoabyss.bandit`) under GPL-3.0.
- Quick Settings Tile (`Bandit 5G`) for 1-tap Force 5G toggling via Shizuku without root.
- 5 switch modes, dual-SIM support, 3 selectable vector app icons (**Bandit Visor**, **Signal Lock**, **5G Bolt**), 4 themes (`System`, `Light`, `Dark`, `AMOLED`), built-in Debug Logs, and GitHub In-App Updater.
