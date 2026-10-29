# Decisions — milestone 0

- One Android app module keeps the foundation simple. UI observes repositories; writes use repositories.
- `journalDate` is ISO local date text so lexical SQLite ordering matches calendar ordering. Timestamps are epoch milliseconds. UUIDs are stored as strings. `revision` supports optimistic page/title saves.
- `Page.strokePayloadRef`, `Reflection.bodyRef`, and `Attachment.encryptedRef` are nullable/reference seams only. Milestone 0 does not create sidecar files. OCR tables exist but OCR does not run.
- Room schema starts at version 1 with exported schema JSON. Every future schema change needs a reviewed explicit migration. Destructive fallback is prohibited.
- The current database is **plaintext** because encryption is milestone 5. Builds are development only and must contain fictional sample data. The visible banner warns of this. Public release is blocked until milestones 0–7 and encrypted storage are complete.
- Automatic Android backup is disabled. The manifest declares no permissions, including `INTERNET`.
- Min SDK 26 supports Java time APIs without desugaring. Target/compile SDK 36 meets the 2026 Play target requirement. AndroidX UI dependencies are pinned to versions compatible with AGP 8.13 and compile SDK 36; review them for security updates before release.
- Week start defaults to locale; DataStore preserves user choices. Lock timeout and future OCR toggle are stored but the security and OCR behavior are later milestones.

## Milestone 1 decisions

- Room version 2 replaces the milestone 0 drawing placeholder with ordered `page_images`; the explicit 1→2 migration retains entries and drops placeholder pages, which had no supported image content. OCR rows were also placeholders and are recreated against image pages.
- Private staging is deleted on draft exit and app startup. Files move to durable storage before the Room transaction; startup recovery removes durable files not referenced by committed pages. A failed commit moves them back to the draft.
- The original is a full-resolution, orientation-normalized JPEG, quality 95, with EXIF removed by re-encoding. The editable display copy is separate. Import rejects images over 30 MB or 16 MP to bound memory use. Duplicate imports are treated as separate pages.
- This milestone's stored originals, edits, and thumbnails remain plaintext pending milestone 5 encryption. Android backup stays disabled. Only fictional photos are appropriate.

## Privacy release gate

## Milestone 2 decisions

- Photo transcription uses the bundled, on-device ML Kit Text Recognition v2 Latin model. The app does not request internet access for OCR.
- Recognition starts only when the user asks for it on a saved page. The text is a draft until the user reviews and saves it. Users can edit the transcription directly and can also save a manual transcription.
- The existing `ocr_pages` table stores one transcription per page. `modelVersion` distinguishes machine drafts from reviewed text. Re-running recognition on a draft requires confirmation because it replaces unsaved edits. Reviewed text is never automatically overwritten.
- ML Kit's image recognizer does not train itself from corrections. Personal handwriting adaptation is deferred until measured accuracy and an appropriate private training approach are available.

Do not enter real journal content or distribute this development app for personal use. Before public release: encrypted Room database and payloads, app lock, encrypted backup and recovery, on-device OCR, accessibility and offline verification, threat model and privacy policy, and a migration/restore test on another device.
