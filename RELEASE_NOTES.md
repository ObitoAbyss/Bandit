### What's New in v1.2.0

- **Dynamic Quick Settings Tile Icons**: The Bandit Quick Settings tile now updates its icon live to match the active network band (`Auto`, `5G`, `5G+`, `4G`, `3G`, `2G`, or `Custom`) instead of staying fixed on `5G`. Both `4G Only` and `5G Only` now highlight cleanly in **3-Way Cycle**.
- **Custom Cycle Mode (2–5 Steps)**: Create your own custom Quick Settings tap sequence with up to 5 modes using curated presets (`Normal`, `5G Only`, `5G + 4G`, `4G Only`, `4G + 3G`, `3G Only`, `2G Only`) or custom `5G / 4G / 3G / 2G` band mixes—complete with reordering, VoLTE carrier warnings, crash-safe original band restoration, and live `(step/total)` progress on the tile.
- **Responsive README Gallery**: Updated the repository screenshot gallery to dynamic percentage sizing (`width="48%"`) so screenshots scale cleanly on both desktop and mobile.
- **Unit Tests**: Added `CustomCycleTest` verifying cycle encoding/sanitization, custom bitmask helpers, and multi-step transition restoration.
