<div align="center">
  <img src="docs/bandit-logo.svg" alt="Bandit Logo" width="112" height="112" />
  <h1>Bandit</h1>
  <p><strong>Lock 5G in one tap from your Android Quick Settings — no root, no dialer codes.</strong></p>

  <p>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-22d3ee?style=flat" alt="GPL-3.0 License" /></a>
    <img src="https://img.shields.io/badge/Android-10%2B-34d399?style=flat&logo=android&logoColor=white" alt="Android 10+" />
    <a href="https://shizuku.rikka.app/"><img src="https://img.shields.io/badge/Powered%20by-Shizuku-818cf8?style=flat" alt="Powered by Shizuku" /></a>
    <a href="https://github.com/ObitoAbyss/Bandit/releases"><img src="https://img.shields.io/github/v/release/ObitoAbyss/Bandit?style=flat&color=38bdf8" alt="Latest Release" /></a>
    <a href="https://github.com/ObitoAbyss/Bandit/releases"><img src="https://img.shields.io/github/downloads/ObitoAbyss/Bandit/total?style=flat&color=a78bfa" alt="Downloads" /></a>
  </p>

  <p>
    <a href="docs/SETUP.md">Setup Guide</a> ·
    <a href="docs/TROUBLESHOOTING.md">Troubleshooting</a> ·
    <a href="CHANGELOG.md">Changelog</a> ·
    <a href="CONTRIBUTING.md">Contributing</a>
  </p>
</div>

---

### Screenshots
<p align="center">
  <img src="docs/screenshots/control.webp" alt="Control Screen" width="48%" />
  <img src="docs/screenshots/qs-tile.webp" alt="Quick Settings Tile" width="48%" />
  <img src="docs/screenshots/logs.webp" alt="Debug Logs" width="48%" />
  <img src="docs/screenshots/about.webp" alt="About &amp; Themes" width="48%" />
</p>

### Why Bandit?
Normally, forcing **5G Only** on Android means dialing `*#*#4636#*#*`, opening Phone Information, and digging through dropdowns every single time. **Bandit** puts a dynamic **Bandit 5G** tile right in your Quick Settings shade—tap once to lock 5G or cycle through your own custom band presets, and tap off to restore your exact previous network bands.

### Highlights
- **Dynamic Quick Settings Tile Icons**: The Quick Settings tile updates its vector icon live to match the active network band (`Auto`, `5G`, `5G+`, `4G`, `3G`, `2G`, or `Custom`) and displays your step progress in Custom Cycle mode.
- **Custom Cycle (Up to 5 Modes)**: Build your own 2–5 step sequence from curated presets (`Normal`, `5G Only`, `5G + 4G`, `4G Only`, `4G + 3G`, `3G Only`, `2G Only`) or mix raw `5G / 4G / 3G / 2G` bands—plus 5 ready-to-use 1-tap presets.
- **Crash-Safe Smart Restore**: Captures your exact previous network setting (including 4G Only, 5G + 4G Only, or custom bands) before switching and restores it cleanly when returning to Normal.
- **Dual-SIM Friendly**: Follows your active Mobile Data SIM automatically, or lets you pin SIM 1 / SIM 2.
- **Near-Zero Battery Impact**: Zero background services, zero wake locks, and zero polling.
- **Customizable Look**: 4 themes (`System`, `Light`, `Dark`, `AMOLED` pure black) and 3 selectable vector icons (**Bandit Visor**, **Signal Lock**, **5G Bolt**).
- **Debug Logs & Verified In-App Updater**: Built-in diagnostic log viewer and GitHub Releases updater with rich Markdown changelogs, SHA-256 verification, and signing-certificate checks.

### Quick Setup
1. Install and start **[Shizuku](https://shizuku.rikka.app/download/)** (via Wireless Debugging on Android 11+, or ADB/root).
2. Install the latest APK from **[Releases](https://github.com/ObitoAbyss/Bandit/releases)**, open **Bandit**, and tap **Grant**.
3. Tap **Add QS Tile** (Android 13+) or add **Bandit 5G** manually in Quick Settings. Long-press the tile anytime to jump straight into Bandit.

See the full **[Setup Guide](docs/SETUP.md)** and **[Troubleshooting Guide](docs/TROUBLESHOOTING.md)** for HyperOS/Samsung/OnePlus tips and 5G SA vs NSA notes.

### Credits & License
- Built and maintained by **[obito.abyss](https://github.com/ObitoAbyss)**.
- Powered by **[Shizuku](https://github.com/RikkaApps/Shizuku-API)** (RikkaApps) and **[AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)** (LSPosed).
- Released under the **[GNU General Public License v3.0](LICENSE)**.
