# My Journal — development foundation

An offline Android journal scaffold. **Synthetic data only. The database is not encrypted yet.** This is not ready for personal journal content or public release.

Screenshots are enabled for UI feedback in this development build. Captured screenshots are stored and shared by Android outside the app's private storage, so use fictional content only.

## Build

Install JDK 17 and Android SDK platform 36. The repository includes the Gradle 8.13 wrapper. Run:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

On Windows PowerShell use `.\gradlew.bat` in place of `./gradlew`.
`connectedDebugAndroidTest` requires a running Android emulator or a USB-connected phone with USB debugging enabled. Check availability with `adb devices`; an empty list means the device tests cannot run yet.

Open in IntelliJ IDEA with its Android plugins or Android Studio to run on an API 26+ emulator. On this workstation, the SDK and JDK 17 are under `.tooling/` and `local.properties` points to the SDK; both are ignored by Git. Home lists committed entries and starts photo capture. The seven destinations are navigable without network access. The app requests no permissions.

`JournalDatabase` uses Room schema version 2 with an explicit migration from version 1. `EntryRepository`, `OrganizationRepository`, and `ReflectionRepository` isolate persistence. `SettingsRepository` owns one DataStore. Android instrumentation tests cover data ordering, associations, foreign keys, image capture, and on-disk reopening. Schema exports are configured under `app/schemas` when KSP builds.

See [decisions](docs/decisions.md) for schema choices and the privacy release gate. Do not use real content until encryption and the release milestones are complete.

## Milestone 1: paper page capture

Home opens a capture draft. Use the system camera, photo picker, or image file picker to add pages; choose the date written, optionally title the entry, crop, rotate, retake, remove, and reorder before saving. The entry detail shows ordered thumbnails and a zoomable page. Delete can be undone from the detail screen. Draft images are discarded when leaving capture or restarting after a crash. Stored JPEGs contain no source EXIF. This remains a **plaintext development build**: use fictional photos only.

Images are accepted up to 30 MB and 16 megapixels (128–10,000 pixels per side), with sufficient free space for staging. Originals are orientation-normalized JPEG at quality 95; a separate edited image and a thumbnail of at most 1024 pixels are stored privately. The editor applies each crop and rotation from the normalized original. The app requests no camera or storage permission because capture and import use system activities.

## Milestone 3: browsing and notebooks

Calendar browses saved entries month by month. Notebooks can be created from the Notebooks screen; an entry can be assigned to or removed from a notebook in its detail screen. Notebook pages show their saved entries. Deleted entries are excluded from both views. This is still a plaintext development build for fictional data only.
