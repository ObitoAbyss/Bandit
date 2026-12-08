# Bandit Troubleshooting Guide

## Shizuku says "Start Shizuku" after a reboot
On non-rooted Android phones, Wireless Debugging stops when the phone restarts. Open **Shizuku** and tap **Start** (no re-pairing required). Bandit reconnects automatically as soon as Shizuku is running.

## Tile shows "Unverified" or "Mismatch"
Bandit always reads back your SIM's network preference after applying a switch:
- **Verified**: Android's Telephony service accepted the request and readback confirmed the requested mask (note: carrier/tower policies can still govern effective RF behavior).
- **Unverified**: The ROM accepted the setter call, but blocked readback. Bandit preserves your original band snapshot safely until it can reconcile the state.
- **Mismatch**: The modem reported a different band than requested (common if a carrier/OEM restricts a specific RAT).

## OEM blocks programmatic switching
A few heavily restricted firmwares block `ITelephony` binder calls from `shell` (UID 2000). If Bandit reports a permission/security rejection:
1. On Xiaomi/Poco HyperOS, make sure **USB debugging (Security settings)** is enabled in Developer Options and restart Shizuku.
2. Open Bandit's **Logs** tab and tap **RadioInfo** for a 1-tap shortcut directly into Android's hidden testing menu (`*#*#4636#*#*`).

## "No Active SIM" or Pinned SIM Unavailable
Bandit never forces a hardcoded SIM ID. If you removed/disabled a pinned SIM or enabled Airplane Mode, switch **SIM Card** back to **Auto (Data SIM)** or pick an active SIM.

## Reporting a Bug
Open Bandit → **Logs** tab → tap **Copy**, then open an issue on [GitHub Issues](https://github.com/ObitoAbyss/Bandit/issues) with your phone model, Android version, carrier, and the copied logs.
