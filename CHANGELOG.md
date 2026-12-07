# Changelog

## Unreleased (Reliability & Security Audit Update)
- **Crash-Safe Network Restoration**: Redesigned per-SIM restoration state machine (`NetworkTransitionEngine`) tracking Bandit session ownership, capturing original LTE/NR+LTE/custom configurations, preserving `PENDING_UNCERTAIN` snapshots on unverified outcomes, and respecting external Android Settings changes.
- **Reliable Quick Settings Switching**: Separated switch coroutines from tile refresh coroutines (`TileOperationCoordinator`) so closing the notification shade never cancels an active network switch, prevented rapid double-taps, and added event-driven cold-start Shizuku binder waiting.
- **Honest Verification**: Distinguished `VERIFIED_SUCCESS`, `ACCEPTED_UNVERIFIED`, `MISMATCH`, and `FAILED` outcomes across logs and UI; stopped cascading into fallback setters once a setter accepts.
- **Bitmasks, Legacy Compatibility & Safe SIM Resolution**: Separated `MASK_DEFAULT_AUTO` and `MASK_GLOBAL_AUTO`, added full AOSP `RILConstants` legacy mode mapping without silent Auto coercion, and replaced hardcoded `subId = 1` fallback with safe `SimResolution`.
- **Hardened In-App Updater**: Added GitHub asset `digest` + release-notes SHA-256 verification, exact file size checks, package & signing-certificate (including v3 rotation and multi-signer) validation, HTTP redirect/status checks, partial-file cleanup, and full SemVer 2.0 pre-release comparison.
- **CI, Signing & Testing**: Aligned Gradle wrapper and CI on Gradle `8.11.1`, enabled automatic `verify-code.yml` runs on `main` pushes/PRs, enforced permanent signing for public releases (blocking `debug` + `publish_release`), split `MainActivity.kt` into modular screen files, and added unit tests under `app/src/test/`.

## v1.0.0
- Initial open-source release of **Bandit** (`com.obitoabyss.bandit`) under GPL-3.0.
- Quick Settings Tile (`Bandit 5G`) for 1-tap Force 5G toggling via Shizuku without root.
- 5 switch modes (`Force 5G ↔ Normal`, `Force 5G ↔ 4G Only`, `5G + 4G Only ↔ Normal`, `4G Only ↔ Normal`, and `3-Way Cycle`).
- Dual-SIM support (active Mobile Data SIM or pinned SIM 1 / SIM 2).
- 3 selectable vector app icons (**Bandit Visor**, **Signal Lock**, **5G Bolt**), 4 themes (`System`, `Light`, `Dark`, `AMOLED`), built-in Debug Logs, and GitHub In-App Updater.
- GitHub Actions workflow suite (`unpack-zip.yml`, `verify-code.yml`, `build-apk.yml`, `rollback.yml`).
