# My Journal — development foundation

An offline Android journal scaffold. **Synthetic data only. The database is not encrypted yet.** This is not ready for personal journal content or public release.

## Build

Install JDK 17 and Android SDK platform 36. The repository includes the Gradle 8.13 wrapper. Run:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

On Windows PowerShell use `.\gradlew.bat` in place of `./gradlew`.
`connectedDebugAndroidTest` requires a running Android emulator or a USB-connected phone with USB debugging enabled. Check availability with `adb devices`; an empty list means the device tests cannot run yet.

Open in IntelliJ IDEA with its Android plugins or Android Studio to run on an API 26+ emulator. On this workstation, the SDK and JDK 17 are under `.tooling/` and `local.properties` points to the SDK; both are ignored by Git. The Home button creates a fictional sample entry through `EntryRepository`; it remains after process restart. The seven destinations are navigable without network access. The app requests no permissions.

`JournalDatabase` uses Room schema version 1. `EntryRepository`, `OrganizationRepository`, and `ReflectionRepository` isolate persistence. `SettingsRepository` owns one DataStore. Android instrumentation tests cover data ordering, associations, foreign keys, and on-disk reopening. Schema exports are configured under `app/schemas` when KSP builds.

See [decisions](docs/decisions.md) for schema choices and the privacy release gate. Do not use real content until encryption and the release milestones are complete.
