# Bandit Setup Guide

Bandit works on **Android 10 through Android 16+** without root by using **Shizuku** to invoke Android's Telephony network-mode APIs directly.

## Step 1 — Install & Start Shizuku
1. Download and install **[Shizuku](https://shizuku.rikka.app/download/)** (or the latest GitHub release for Android 15/16).
2. Enable **Developer Options** on your phone (**Settings → About phone → tap Build number / OS version 7 times**).
3. Connect to Wi-Fi, open **Developer Options**, and enable **Wireless Debugging**.
4. Open **Shizuku → Pairing**, tap **Pair device with pairing code** inside Wireless Debugging, and enter the 6-digit code in Shizuku's notification.
5. Return to **Shizuku** and tap **Start**.

> After a phone reboot on non-rooted devices, open Shizuku and tap **Start** again (you do not need to re-pair).

## Step 2 — Authorize Bandit
1. Download and install the latest signed `Bandit-vX.Y.Z.apk` from [GitHub Releases](https://github.com/ObitoAbyss/Bandit/releases).
2. Open **Bandit** and tap **Grant** on the Shizuku card.
3. *(Optional)* Tap **Show Names** under **SIM Card** to let Bandit display carrier names on dual-SIM devices.

## Step 3 — Add the Quick Settings Tile
- **Android 13+**: Tap **Add QS Tile** on Bandit's Control screen to add **Bandit 5G** in one tap.
- **Android 10–12**: Pull down Quick Settings → tap the **Edit (pencil)** icon → drag **Bandit 5G** into your active tiles.
- **Long-press** the tile anytime to jump straight into Bandit's settings.

## OEM-Specific Tips
- **Xiaomi / Poco / Redmi (HyperOS & MIUI)**:
  - Enable **Wireless Debugging** and **USB debugging (Security settings)** in Developer Options.
  - Set **Battery Saver → No restrictions** and enable **Autostart** for **Shizuku**.
- **Samsung (One UI) & OnePlus / Oppo / Realme (OxygenOS / ColorOS)**:
  - Keep **Shizuku** excluded from aggressive battery optimization so Android doesn't kill the Shizuku service in the background.

## 5G SA vs 5G NSA Carrier Note
- **5G SA** carriers (such as **Jio** in India) route both data and VoNR voice calls over NR, so **Force 5G (NR Only)** keeps calls working.
- **5G NSA** carriers (such as **Airtel** in India) depend on a 4G LTE anchor—forcing **NR Only** will drop signal and calls. Use Bandit's **5G + 4G Only ↔ Normal** mode on 5G NSA networks to block 2G/3G drops without losing 5G/4G!
