# Lumora — Development Status

_Last updated: 2026-12-16. Statuses: PASS, FAIL, BLOCKED, NOT RUN, NOT STARTED._

Repository: https://github.com/Aasimabdul/lumora (branch `main`, last released version 1.2.3; 1.3.0 prepared in a release PR).

## Verified offline for the "Unreleased" changes (no Android SDK or Maven access)

| Check | Result |
| --- | --- |
| `scripts/verify-core.sh` (compiles `core` and runs its JUnit tests with the Kotlin compiler bundled in Gradle) | PASS, 117 tests. Skips the JSON codecs and their tests (see the script header). The 28 JSON codec tests (18 `BackupCodec`, 10 `ThemeShareCodec`) ran in CI and passed. |
| `cargo fmt --check`, `cargo test` (15 tests), `cargo clippy --all-targets --all-features -D warnings` in `rust-core` | PASS |
| `scripts/syntax-check-app.sh` on the app files changed in "Unreleased" | PASS (parse-level only; the real compile is covered by the CI table below) |

## Verified by GitHub Actions on commit `69b9207` (run https://github.com/Aasimabdul/lumora/actions/runs/49908993901)

This covers seconds, burn-in drift, backup and restore, and theme export and import, including the JSON codec tests that the offline script skips. The only later change is this documentation file.

| Check | Result |
| --- | --- |
| `./gradlew :core:test :app:testStandardDebugUnitTest :app:testNotificationsDebugUnitTest` | PASS |
| `./gradlew :app:lintStandardDebug :app:lintNotificationsDebug` | PASS |
| `./gradlew :app:assembleStandardDebug :app:assembleNotificationsDebug` | PASS |
| `./gradlew :app:assembleStandardRelease :app:assembleNotificationsRelease` (unsigned, R8) | PASS |
| Standard release APK contains no notification-listener code; standard manifest has no listener permission | PASS |
| `rust-core` fmt, test, clippy (Rust workflow) | PASS |
| CodeQL, Security workflows | PASS |
| Dependency review workflow | FAIL. The repository's Dependency graph is not enabled ("Dependency review is not supported on this repository"). This is a repository setting, not a code problem. |

## Not verified

| Item | Status |
| --- | --- |
| Compose UI / instrumented tests | NOT STARTED |
| Install and launch on a device or emulator; how seconds and the burn-in drift look on each theme | NOT RUN |
| Signed release build (needs the owner's keystore secrets) | NOT DONE |
| Rust used by the app (JNI/NDK) | NOT STARTED. The library is not linked into the app. |

## Unreleased

- **Show seconds** (Settings > Clock, off by default). The clock then redraws once per second, waiting for each second boundary instead of polling. Themes that lay out hours and minutes separately (segment display, dot matrix, poster and stacked layouts) show hours and minutes only; seconds appear in themes that draw the full time string.
- **Burn-in protection** (Settings > Clock, on by default). On the standby screen only, the clock moves by up to 2% of the screen size every 3 minutes, in a fixed 9-position cycle. This is a mitigation, **not** a guarantee against AMOLED burn-in. Elements that never change (for example a theme's own fixed decorations) are not moved separately from the clock.
- **Backup and restore** (Settings > Backup and restore). *Save backup* writes one JSON file (clock settings and custom themes) through the system file picker, so no storage permission is needed. *Restore backup* validates the file, asks for confirmation, replaces the clock settings and merges the file's themes with yours by id (nothing is deleted). Notification-preview settings, charging automation, the first-launch flag and photos are never written to or read from a backup, so a file cannot switch those on. Invalid files are rejected with a message; invalid themes inside a good file are skipped. Limit: 100 saved themes.
- **Export and import of a single theme** (Themes screen). *Export to file* on each saved theme writes one JSON file through the system file picker; *Import a theme from a file* adds the theme in a file as a **new** theme, so it can never overwrite one you already have (importing the same file twice gives two themes). Photos and favourite state are never written or read; the 100-theme limit applies. Invalid files are rejected with a message.
- New core code: `ThemeShareCodec`, `ThemeImport`, `BackupCodec`, `BackupRestore`, `BurnInShift`, `ClockFormatter.millisUntilNextTick`, `FormattedTime.hour/minute/second`. New unit tests: 49 that run offline (seconds, burn-in drift, settings, restore, theme import) and 28 JSON codec tests that run only in CI.

## Themes

Catalog: 40. Renderers: **40** (`ThemeRegistryTest` asserts the registry keys equal the catalog ids). The renderers are verified only to compile and to be registered; how each one looks on a real screen is NOT VERIFIED.

## Added in 1.2.1

Two build flavors (`standard` without the notification listener, `notifications` with it) to avoid Google Play Protect's install block; new adaptive launcher icon (moon + clock hands, with monochrome layer); brand assets in `docs/assets/`; install guide and keystore helper script. Not verified on a device.

## Added in 1.2.0

11 bundled fancy fonts (Open Font License) with a font picker in Customize and Settings; refreshed UI (display typeface, tab icons, redesigned Home and Settings with grouped cards). Visual result NOT VERIFIED on a device.

## Added in 1.1.0

All 40 themes; manual customization (size, position, font, weight, colour); saved custom themes with colour/photo backgrounds; favourites/search/filters; charging automation (foreground only); onboarding; About; notification app allow-list and clear button; launcher icon.

## Not started

DataStore persistence tests; Compose/instrumented tests; Rust JNI; vibration option.

## Release

See GitHub Releases. A tag `vX.Y.Z` equal to `versionName` triggers `.github/workflows/release.yml`. Without signing secrets it publishes only a debug-signed pre-release.
