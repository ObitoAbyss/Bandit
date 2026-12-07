<div align="center">
  <img src="docs/bandit-logo.svg" alt="Bandit Logo" width="112" height="112" />
  <h1>Bandit</h1>
  <p><strong>Lock 5G in one tap from your Android Quick Settings — no root, no dialer codes.</strong></p>

  <p>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-22d3ee?style=for-the-badge" alt="GPL-3.0 License" /></a>
    <img src="https://img.shields.io/badge/Android-10%2B-34d399?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
    <a href="https://shizuku.rikka.app/"><img src="https://img.shields.io/badge/Powered%20by-Shizuku-818cf8?style=for-the-badge" alt="Powered by Shizuku" /></a>
    <a href="https://github.com/ObitoAbyss/Bandit/releases"><img src="https://img.shields.io/github/v/release/ObitoAbyss/Bandit?style=for-the-badge&color=38bdf8" alt="Latest Release" /></a>
    <a href="https://github.com/ObitoAbyss/Bandit/releases"><img src="https://img.shields.io/github/downloads/ObitoAbyss/Bandit/total?style=for-the-badge&color=a78bfa" alt="Downloads" /></a>
  </p>
</div>

---

### Why Bandit?
Normally, forcing **5G Only** on Android means dialing `*#*#4636#*#*`, opening Phone Information, and digging through dropdowns every single time. **Bandit** puts a clean **Bandit 5G** tile right in your Quick Settings shade—tap once to lock 5G, and tap again to restore your exact previous network bands.

### Highlights
- **1-Tap Quick Settings Tile**: Lock 5G or switch back to normal/4G straight from your notification shade.
- **Smart Restore**: Remembers your previous network setting before forcing 5G and restores it when toggled off.
- **Dual-SIM Friendly**: Follows your active Mobile Data SIM automatically, or lets you pin SIM 1 / SIM 2.
- **Near-Zero Battery Impact**: Zero background services, zero wake locks, and zero polling.
- **3 Selectable App Icons**: Switch between **Bandit Visor** (default), **Signal Lock**, and **5G Bolt** right inside the app.
- **Built-In Debug Logs & In-App Updater**: View/copy live diagnostics and update directly from GitHub Releases with a changelog sheet.

### Quick Setup
1. Install and start **[Shizuku](https://shizuku.rikka.app/download/)** (via Wireless Debugging on Android 11+, or ADB/root).
2. Install **Bandit**, open it, and tap **Grant Access** when Shizuku prompts.
3. Tap **Add to Quick Settings** (or drag **Bandit 5G** into your Quick Settings panel manually).

<details>
<summary><strong>Xiaomi / Poco (HyperOS / MIUI) Tips</strong></summary>

- In **Developer Options**, enable **Wireless Debugging** and **USB debugging (Security settings)**.
- Set **Battery Saver → No restrictions** and enable **Autostart** for **Shizuku** so Android doesn't stop it in the background.
- Note on Indian carriers: **Jio (5G SA)** supports both data and VoNR calls on 5G Only, whereas **Airtel (5G NSA)** needs Normal/Auto mode for calls and signal—just tap the Bandit tile off anytime to restore normal bands immediately.
</details>

### Credits & License
- Built and maintained by **[obito.abyss](https://github.com/ObitoAbyss)**.
- Powered by **[Shizuku](https://github.com/RikkaApps/Shizuku-API)** (RikkaApps) and **[AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)** (LSPosed).
- Released under the **[GNU General Public License v3.0](LICENSE)**.
