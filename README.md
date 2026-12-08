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
<table>
  <tr>
    <td align="center" valign="top" width="50%"><img src="docs/screenshots/control.webp" alt="Control" width="240" /><br /><sub><b>Control</b></sub></td>
    <td align="center" valign="top" width="50%"><img src="docs/screenshots/qs-tile.webp" alt="Quick Settings" width="240" /><br /><sub><b>Quick Settings</b></sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="50%"><img src="docs/screenshots/logs.webp" alt="Debug Logs" width="240" /><br /><sub><b>Debug Logs</b></sub></td>
    <td align="center" valign="top" width="50%"><img src="docs/screenshots/about.webp" alt="About &amp; Themes" width="240" /><br /><sub><b>About &amp; Themes</b></sub></td>
  </tr>
</table>

### Why Bandit?
Normally, forcing **5G Only** on Android means dialing `*#*#4636#*#*`, opening Phone Information, and digging through dropdowns every single time. **Bandit** puts a clean **Bandit 5G** tile right in your Quick Settings shade—tap once to lock 5G, and tap again to restore your exact previous network bands.

### Highlights
- **1-Tap Quick Settings Tile**: Lock 5G or switch back to normal/4G straight from your notification shade without keeping the shade open.
- **Crash-Safe Smart Restore**: Captures your exact previous network setting (including 4G Only, 5G + 4G Only, or custom bands) before switching and restores it cleanly on tap off.
- **5 Switch Modes**: `Force 5G ↔ Normal`, `Force 5G ↔ 4G Only`, `5G + 4G Only ↔ Normal` *(great for 5G NSA)*, `4G Only ↔ Normal`, and `3-Way Cycle`.
- **Dual-SIM Friendly**: Follows your active Mobile Data SIM automatically, or lets you pin SIM 1 / SIM 2.
- **Near-Zero Battery Impact**: Zero background services, zero wake locks, and zero polling.
- **Customizable Look**: 4 themes (`System`, `Light`, `Dark`, `AMOLED` pure black) and 3 selectable vector icons (**Bandit Visor**, **Signal Lock**, **5G Bolt**).
- **Debug Logs & Verified In-App Updater**: Built-in diagnostic log viewer and GitHub Releases updater with rich Markdown changelogs, SHA-256 verification, and signing-certificate checks.

### Quick Setup
1. Install and start **[Shizuku](https://shizuku.rikka.app/download/)** (via Wireless Debugging on Android 11+, or ADB/root).
2. Install the latest APK from **[Releases](https://github.com/ObitoAbyss/Bandit/releases)**, open **Bandit**, and tap **Grant**.
3. Tap **Add QS Tile** (Android 13+) or add **Bandit 5G** manually in Quick Settings.

See the full **[Setup Guide](docs/SETUP.md)** and **[Troubleshooting Guide](docs/TROUBLESHOOTING.md)** for HyperOS/Samsung/OnePlus tips and 5G SA vs NSA notes.

### Credits & License
- Built and maintained by **[obito.abyss](https://github.com/ObitoAbyss)**.
- Powered by **[Shizuku](https://github.com/RikkaApps/Shizuku-API)** (RikkaApps) and **[AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)** (LSPosed).
- Released under the **[GNU General Public License v3.0](LICENSE)**.
