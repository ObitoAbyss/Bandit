### Bandit v1.0.1

- **Fixed Shizuku Detection**: Registered `rikka.shizuku.ShizukuProvider` in `AndroidManifest.xml` and added automatic foreground (`ON_RESUME`) refresh so Bandit detects Shizuku immediately.
- **Massive APK Size Reduction**: Removed `material-icons-extended` (~40 MB debug bloat) and replaced with lightweight inline vector drawables.
- **Smooth UI Performance**: Moved all Shizuku, `PackageManager`, `SubscriptionManager`, and `TileService` calls off the main UI thread onto `Dispatchers.IO` and eliminated duplicate SIM queries.
- **Fixed Compile Typo**: Fixed multiline string escaping in `MainActivity.kt`.
