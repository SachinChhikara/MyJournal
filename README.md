# My Journal — development foundation

The active [first-release milestones R1–R4](docs/first-release.md#current-milestones) prioritize the phone app's UI and UX, a gratitude log, optional transcription through a desktop companion, and privacy/recovery readiness. The Android app must remain useful without the companion. In-app transcription has been removed from the release plan.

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

Open in IntelliJ IDEA with its Android plugins or Android Studio to run on an API 26+ emulator. On this workstation, the SDK and JDK 17 are under `.tooling/` and `local.properties` points to the SDK; both are ignored by Git. Home starts a typed or photographed entry; Entries searches saved titles, writing, and manually typed page text. Calendar browses by date. Daily reminders request notification permission on Android 13 and newer.

Settings lets users opt into an app lock backed by the device screen lock and choose independent daily journal and daily gratitude reminder times. The app suggests a morning or evening gratitude reflection. The lock applies when reopening after the selected timeout. Reminders use local alarms and may be delayed by Android battery management.

Settings also exports journal entries, saved page text, and gratitude notes as a combined Markdown file or as a ZIP containing separate Markdown files. The per-entry ZIP uses one file per entry plus `gratitude.md`. An Include photos switch packages edited page images and saved cover previews in the ZIP with relative Markdown links. Exports are plaintext and saved to a location chosen with Android's document picker.
Export progress and completion are shown in Settings. If notification permission is granted, Android also shows an export progress notification followed by a completion or failure notification.

`JournalDatabase` uses Room schema version 3 with explicit migrations from versions 1 and 2. `EntryRepository`, `OrganizationRepository`, and `ReflectionRepository` isolate persistence. `SettingsRepository` owns one DataStore. Android instrumentation tests cover data ordering, associations, foreign keys, image capture, and on-disk reopening. Schema exports are configured under `app/schemas` when KSP builds.

See [decisions](docs/decisions.md) for schema choices and the privacy release gate. Do not use real content until encryption and the release milestones are complete.

## Historical implementation milestone 1: paper page capture

Home opens a writing draft. Type an entry, or use the system camera, photo picker, or image file picker to add pages; choose the date written, optionally title the entry, crop, rotate, retake, remove, and reorder before saving. Writing and staged pages are recovered after leaving the screen or restarting the app; Discard draft removes them explicitly. The entry detail shows ordered thumbnails, a zoomable page, and a manual page text field. Delete can be undone from the detail screen. Stored JPEGs contain no source EXIF. This remains a **plaintext development build**: use fictional content only.

Images are accepted up to 30 MB and 16 megapixels (128–10,000 pixels per side), with sufficient free space for staging. Originals are orientation-normalized JPEG at quality 95; a separate edited image and a thumbnail of at most 1024 pixels are stored privately. The editor applies each crop and rotation from the normalized original. The app requests no camera or storage permission because capture and import use system activities.

## Historical implementation milestone 3: browsing and notebooks

Calendar browses saved entries month by month. Notebooks can be created from the Notebooks screen; an entry can be assigned to or removed from a notebook in its detail screen. Notebook pages show their saved entries. Deleted entries are excluded from both views. This is still a plaintext development build for fictional data only.
