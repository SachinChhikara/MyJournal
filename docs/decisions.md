# Decisions — milestone 0

- One Android app module keeps the foundation simple. UI observes repositories; writes use repositories.
- `journalDate` is ISO local date text so lexical SQLite ordering matches calendar ordering. Timestamps are epoch milliseconds. UUIDs are stored as strings. `revision` supports optimistic page/title saves.
- `Page.strokePayloadRef`, `Reflection.bodyRef`, and `Attachment.encryptedRef` are nullable/reference seams only. Milestone 0 does not create sidecar files. OCR tables exist but OCR does not run.
- Room schema starts at version 1 with exported schema JSON. Every future schema change needs a reviewed explicit migration. Destructive fallback is prohibited.
- The current database is **plaintext** because encryption is milestone 5. Builds are development only and must contain fictional sample data. The visible banner warns of this. Public release is blocked until milestones 0–7 and encrypted storage are complete.
- Automatic Android backup is disabled. The manifest declares no permissions, including `INTERNET`.
- Min SDK 26 supports Java time APIs without desugaring. Target/compile SDK 36 meets the 2026 Play target requirement. AndroidX UI dependencies are pinned to versions compatible with AGP 8.13 and compile SDK 36; review them for security updates before release.
- Week start defaults to locale; DataStore preserves user choices. Lock timeout and future OCR toggle are stored but the security and OCR behavior are later milestones.

## Privacy release gate

Do not enter real journal content or distribute this development app for personal use. Before public release: encrypted Room database and payloads, app lock, encrypted backup and recovery, on-device OCR, accessibility and offline verification, threat model and privacy policy, and a migration/restore test on another device.
