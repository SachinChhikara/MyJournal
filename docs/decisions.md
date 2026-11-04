# Decisions — milestone 0

The numbered milestones below record earlier development decisions. The active first-release milestones are [R1–R4](first-release.md#current-milestones). The in-app ML Kit transcription described under milestone 2 has been removed; desktop transcription is optional, and manual transcription is part of the planned phone-only flow. The old requirement for on-device OCR and completion of milestones 0–7 no longer defines the release scope. Encryption, app lock, backup/restore, accessibility, and privacy review remain release gates.

- One Android app module keeps the foundation simple. UI observes repositories; writes use repositories.
- `journalDate` is ISO local date text so lexical SQLite ordering matches calendar ordering. Timestamps are epoch milliseconds. UUIDs are stored as strings. `revision` supports optimistic page/title saves.
- `Page.strokePayloadRef`, `Reflection.bodyRef`, and `Attachment.encryptedRef` are nullable/reference seams only. Milestone 0 does not create sidecar files. OCR tables exist but OCR does not run.
- Room schema starts at version 1 with exported schema JSON. Every future schema change needs a reviewed explicit migration. Destructive fallback is prohibited.
- The current database is **plaintext**. Builds are development only and must contain fictional sample data. The visible banner warns of this. Public release is blocked until the privacy and recovery gates in R4 are complete.
- Automatic Android backup is disabled. The manifest declares no permissions, including `INTERNET`.
- Min SDK 26 supports Java time APIs without desugaring. Target/compile SDK 36 meets the 2026 Play target requirement. AndroidX UI dependencies are pinned to versions compatible with AGP 8.13 and compile SDK 36; review them for security updates before release.
- Week start defaults to locale; DataStore preserves user choices. Lock timeout and the former OCR toggle are historical settings seams; the current release design is in R1–R4.

## Milestone 1 decisions

- Room version 2 replaces the milestone 0 drawing placeholder with ordered `page_images`; the explicit 1→2 migration retains entries and drops placeholder pages, which had no supported image content. OCR rows were also placeholders and are recreated against image pages.
- Private staging now preserves files referenced by the recoverable writing draft across exit and app startup. Unreferenced staging files are cleaned on startup. Files move to durable storage before the Room transaction; startup recovery removes durable files not referenced by committed pages. A failed commit moves them back to the draft.
- The original is a full-resolution, orientation-normalized JPEG, quality 95, with EXIF removed by re-encoding. The editable display copy is separate. Import rejects images over 30 MB or 16 MP to bound memory use. Duplicate imports are treated as separate pages.
- This milestone's stored originals, edits, and thumbnails remain plaintext pending milestone 5 encryption. Android backup stays disabled. Only fictional photos are appropriate.

## Milestone 2 decisions

Historical implementation record; in-app recognition has since been removed from the release plan.

- Photo transcription uses the bundled, on-device ML Kit Text Recognition v2 Latin model. The app does not request internet access for OCR.
- Recognition starts only when the user asks for it on a saved page. The text is a draft until the user reviews and saves it. Users can edit the transcription directly and can also save a manual transcription.
- The existing `ocr_pages` table stores one transcription per page. `modelVersion` distinguishes machine drafts from reviewed text. Re-running recognition on a draft requires confirmation because it replaces unsaved edits. Reviewed text is never automatically overwritten.
- ML Kit's image recognizer does not train itself from corrections. Personal handwriting adaptation is deferred until measured accuracy and an appropriate private training approach are available.

## Deferred transcription accuracy check

Historical evaluation note, superseded by the desktop benchmark and R3 milestone for release planning.

- At the time, ML Kit was treated as an optional rough draft rather than an accuracy target that had been met. The current desktop approach is tracked in R3.
- For each fictional evaluation page, keep the original image, the machine-generated transcription exactly as produced, and a separate reference transcription made by hand or with ChatGPT and checked against the image by a person. Do not overwrite the machine output with corrections in the evaluation record.
- Compare the machine output with the checked reference, record errors and difficult handwriting cases, and use the same pages to evaluate any replacement approach. Decide what level of accuracy is acceptable before choosing a new recognizer or a personal adaptation method.
- The earlier `ocr_pages` design did not preserve both versions after review; preserving source and reviewed text remains a requirement for the desktop flow. Use only fictional material while storage is unencrypted. Any ChatGPT-assisted reference transcription would require an explicit privacy decision before real journal pages could be sent to a service.

Do not enter real journal content or distribute this development app for personal use. Before public release, complete R4: encrypted storage, app lock, tested export/backup and restore, accessibility and offline verification, desktop transfer threat model and privacy policy, and a migration/restore test on another device. On-device OCR is not a release requirement.
