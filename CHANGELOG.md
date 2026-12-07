# Changelog

## v1.0.0
- Initial open-source release of **Bandit** (`com.obitoabyss.bandit`) under GPL-3.0.
- Quick Settings Tile (`Bandit 5G`) for 1-tap Force 5G (NR Only) toggling with live mode + SIM subtitle.
- Smart default mode: saves your active SIM's current band bitmask before enabling **Force 5G (NR Only)** and restores your exact previous bands when toggled off.
- Additional toggle modes: `Force 5G <-> 4G Only (LTE)`, `Force 5G <-> Auto (All Bands)`, and `3-Way Cycle (Previous/Auto -> 4G -> 5G)`.
- Universal multi-tier Shizuku telephony engine supporting Android 10 through Android 16+ (`setAllowedNetworkTypesForReason`, legacy `setAllowedNetworkTypes` / `setPreferredNetworkType` fallback, and 1-tap `RadioInfo` launcher).
- Dual-SIM support: targets the active Mobile Data SIM by default, with an in-app picker to pin SIM 1 or SIM 2.
- 1-tap **Add Quick Settings Tile** button on Android 13+, emergency **Reset to Auto**, and Xiaomi/Poco HyperOS setup tips.
- Automated GitHub Actions workflows for ZIP source sync (`sync-zip.yml`) and signed APK release builds (`release.yml`).
