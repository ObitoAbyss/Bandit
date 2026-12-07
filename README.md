# Bandit

**Bandit** is a lightweight, open-source Android app (GPL-3.0) that adds a **Quick Settings Tile** to toggle **Force 5G (NR Only)** and restore your default/4G bands in a single tap—using **Shizuku** instead of root or manually dialing `*#*#4636#*#*`.

Created by **obito.abyss**.

## Features
- **1-Tap Force 5G (NR Only) Quick Settings Tile**: Lock your phone to 5G NR Only and tap again to restore your exact previously selected bands.
- **Customizable Toggle Modes**:
  - `Force 5G <-> Previous Bands` *(Default)*
  - `Force 5G <-> 4G Only (LTE)`
  - `Force 5G <-> Auto (5G/4G/3G/2G)`
  - `3-Way Cycle (Previous/Auto -> 4G Only -> 5G Only)`
- **Universal Multi-Tier Engine (Android 10 – Android 16+)**:
  - Tier 1 (Android 12+): `ITelephony.setAllowedNetworkTypesForReason` + live readback verification.
  - Tier 2 (Android 10–11 / legacy): `setAllowedNetworkTypes` & `setPreferredNetworkType` fallback.
  - Tier 3 (OEM fallback): 1-tap launcher for Android's hidden `RadioInfo` menu.
- **Dual-SIM Support**: Targets your active Mobile Data SIM by default, or pin SIM 1 / SIM 2 in-app.
- **Zero Background Drain**: No persistent foreground service; the tile only runs when you pull down Quick Settings or tap it.

## Setup
1. Install and start [Shizuku](https://shizuku.rikka.app/) via Wireless Debugging (or root/Sui).
2. Install **Bandit**, open it, and tap **Grant Shizuku Permission**.
3. Tap **Add Quick Settings Tile** (Android 13+) or drag **Bandit 5G** into your Quick Settings panel manually.
4. **Xiaomi / Poco (HyperOS / MIUI) Tips**:
   - Enable **Developer Options -> USB debugging (Security settings)** if Shizuku encounters permission denials.
   - Set **Battery Saver -> No restrictions** and enable **Autostart** for both **Shizuku** and **Bandit**.

## GitHub Actions Workflows
- **Sync Source from ZIP (`sync-zip.yml`)**: Upload `Bandit.zip` to the repo root (or `incoming/`) and run the workflow to cleanly replace app source files while keeping `.git/`, `.github/workflows/`, and `version.properties`.
- **Build & Release Bandit (`release.yml`)**: Run manually with `patch`, `minor`, `major`, or `none` bump to compile a signed Release APK and publish a GitHub Release with changelog.

## License
Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE).
