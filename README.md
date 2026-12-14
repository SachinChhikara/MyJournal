# My Journal

My Journal is a minimalist, offline, open-source journaling app for Android. Write a few lines about your day, save a photo of a handwritten page, or take a moment to note something you’re grateful for. Your journal lives on your phone, where you can revisit it anytime.

My Journal runs on Android 8.0 (API 26) or later.

## Screenshots

<p>
  <img src="docs/screenshots/home.jpg" alt="Home with recent illustrated journal entries" width="180">
  <img src="docs/screenshots/entries.jpg" alt="Entries with illustrated journal cards and options to write or photograph a page" width="180">
  <img src="docs/screenshots/writing.jpg" alt="Full-screen writing editor with a sample draft" width="180">
  <img src="docs/screenshots/gratitude.jpg" alt="Gratitude log with fictional notes grouped by date" width="180">
  <img src="docs/screenshots/calendar.jpg" alt="Calendar marking dates with journal entries" width="180">
</p>

## What's in the first release

### Journal entries

- **Home.** Tap **New entry** to open the full-screen writing editor. Open a recent entry directly or tap **View all** to browse your journal.
- **Write and personalize.** From **Entries**, tap **Write entry**. Choose the date you wrote the entry, add an optional title, and type your entry. Use **Add** to attach images or choose an entry icon from the built-in artwork or your own photos. Tap **Need help writing?** for prompts the creator tends to use that you might find useful.
- **Capture handwritten pages.** Tap **Add photo of handwriting** in **Entries** to start with the system camera. You can also import images from **Photos** or **Files**. Add multiple pages, crop or rotate them, retake a photo, remove a page, or change the page order before saving. Capture and import use Android’s system tools without requiring camera or storage permission in My Journal.
- **Resume a draft.** The app autosaves new-entry drafts, including staged photos, and recovers them when you return or reopen the app. **Discard draft** removes the unfinished entry. Edits to saved entries and manually typed page text also have recoverable drafts.
- **Read and edit.** Tap **Edit** on a saved entry to open the full-screen editor and update its title or writing. Use **Photo** to add, replace, or remove a saved cover photo. Tap a photo to zoom in. Use **Type page text** to manually transcribe each photographed page, then **Save text** to make the transcription searchable. If you delete an entry by mistake, tap **Undo delete** on the detail screen.

### Find and organize entries

- **Search.** Tap **Search** in **Entries** to find matches in saved titles, journal writing, and manually transcribed page text.
- **Calendar.** Open **Calendar** or tap **By date** in **Entries** to browse month by month. Select a day to see the entries dated that day.
- **Tags.** Create or assign tags from an entry and remove them as needed. The **Tags** screen shows how many entries use each tag. Tap a tag to browse those entries. You can rename tags, add descriptions and colors, and pin frequently used tags at the top. Deleting a tag removes it from every entry and keeps the entries themselves.

### Gratitude and reminders

- **Gratitude log.** Open **Gratitude** and tap **Add a gratitude note**. Write a sentence or two in the full-screen editor, with optional prompts under **Need help writing?**. Choose today or an earlier date, browse notes by date, and edit or delete individual notes.
- **Daily reminders.** In **Settings**, turn on the journal and gratitude reminders independently and choose a time for each. Android 13 and later require notification permission. Android’s battery management can delay delivery.

### Privacy and recovery

- **On-device storage.** The app encrypts its journal database, stored photos, and draft files. Android’s automatic app backup is disabled. Screenshots are available when app lock is off.
- **App lock.** Enable **App lock** in **Settings** to use your phone’s screen lock to reopen the journal. Choose a timeout of 1, 5, 15, or 30 minutes after leaving the app. Enabling app lock also blocks screenshots.
- **Encrypted backup and restore.** In **Settings**, use **Save encrypted backup** to save your journal, tags, gratitude notes, photos, and drafts to a file protected by a passphrase of at least 16 characters. To recover your data on a new phone or in an empty journal, use **Restore encrypted backup**, select the file, and enter the original passphrase.
- **Markdown export.** In **Settings**, export saved journal entries, tags, manually saved page text, and gratitude notes. Choose one combined Markdown file, a ZIP with separate journal and gratitude files, or a ZIP with one Markdown file per entry plus a gratitude file. **Include photos** packages the export as a ZIP with linked edited page images and saved cover previews. Exports are unencrypted and go to the location you select in Android’s file picker. Settings shows export progress and the result. Android also posts progress and result notifications when permission is granted.

## Build and test

Install JDK 17 and Android SDK platform 36. The repository includes the Gradle 8.13 wrapper.

### Create an APK

Open the project in Android Studio to configure the Android SDK. From the repository root, run this command in Windows PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug
```

On macOS or Linux, run `./gradlew :app:assembleDebug`. Gradle signs the APK with a debug key and writes it to `app/build/outputs/apk/debug/app-debug.apk`.

To install it, connect an Android phone with USB debugging enabled or start an emulator. Run `adb devices` to check the connection, then run `adb install -r app/build/outputs/apk/debug/app-debug.apk` from the repository root.

### Run tests

```sh
./gradlew :app:assembleDebugAndroidTest :app:lintDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

On Windows PowerShell, use `.\gradlew.bat` in place of `./gradlew`. The connected tests require a running Android emulator or a USB-connected phone with USB debugging enabled. Use `adb devices` to check for an available device.

Open the project in Android Studio or IntelliJ IDEA with Android support. On the development workstation, the SDK and JDK 17 are under `.tooling/`, and `local.properties` points to the SDK. Git ignores both paths.

Room schema version 7 is current. Exported schemas are under [app/schemas](app/schemas). See the [development decisions](docs/decisions.md) for data storage and migration details.

## License

My Journal’s code is available under the [MIT License](LICENSE). Bundled fonts and third-party artwork retain their own terms. See the [font notices](app/src/main/assets/licenses) and [artwork credits](docs/art-sources.md).
