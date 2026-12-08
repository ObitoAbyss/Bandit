# Contributing to Bandit

Contributions, bug reports, and OEM compatibility fixes are welcome!

## Development Setup
- **Android Studio**: Ladybug or newer with **JDK 17 / JDK 21**
- **Gradle**: `8.11.1` (pinned in `gradle/wrapper/gradle-wrapper.properties`)
- **AGP / Kotlin**: `8.7.3` / `2.0.21`
- **Min / Target SDK**: `29` (Android 10) / `35` (Android 15)

## Running Checks Locally
```bash
./gradlew compileDebugKotlin testDebugUnitTest
```

## Guidelines
- Keep Bandit lightweight (avoid adding heavy third-party libraries when standard Android/Kotlin APIs suffice).
- Preserve near-zero background battery usage—never introduce persistent background services or polling loops.
- Add or update unit tests under `app/src/test/` when changing bitmask logic, restoration transitions, tile coordination, or updater validation.
- All contributions are licensed under **GNU General Public License v3.0 (GPL-3.0)**.
