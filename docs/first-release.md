# First release scope

The first release should feel calm and reliable for someone who wants to keep a journal on their phone. The Android app works on its own. A companion desktop app adds optional handwriting transcription for photographed pages.

## Release experience

1. **Journal on the phone:** create, read, edit, and organize entries; capture or import photographed pages; review images before saving. Writing and viewing entries never require a computer or network connection.
2. **Gratitude log:** add short gratitude notes, see them by date, edit or delete them, and find them again from a clear, persistent navigation destination. It should work offline and use the same private storage and recovery approach as journal entries.
3. **Optional desktop transcription:** from a saved photo, explicitly choose “Transcribe with desktop.” The phone pairs with the user's desktop app, transfers only the selected photo, and receives a text draft. The user reviews and edits that draft before saving it to the entry. If the desktop is unavailable, the photo remains usable and the user can type a transcription manually. No automatic upload or silent replacement of reviewed text.
4. **UI and UX quality:** simplify navigation around journal, gratitude, and capture; make saving, loading, errors, and empty states understandable; support accessible text scaling, screen readers, and touch targets; verify the complete flow on a real phone.

## Desktop transcription design decisions to settle before implementation

- Pair locally with an explicit code or QR confirmation. Show the paired computer and allow unpairing. Authenticate every transfer and encrypt it in transit. Do not expose an unauthenticated local server.
- Make transfer user initiated and show progress, cancellation, failure, and retry. Keep the photo and draft safe if either app closes. Avoid duplicate transcription records after retry.
- Run recognition on the desktop without a cloud service. The 15-page benchmark found Qwen 2.5 VL 7B much more accurate than the other tested desktop approaches, but its output still needs human review. Measure processing time and packaging requirements on supported desktop hardware before selecting the shipped model.
- Store the returned text as an **unreviewed draft** tied to the photo revision. Preserve the user's edits and never overwrite reviewed text automatically. Clearly distinguish machine text from confirmed text.
- The in-app transcription option has already been removed. Keep manual transcription available on the phone; desktop transcription is an optional way to create a draft.

## Small improvements worth including

- Save text drafts as the user writes and recover them after an app restart. Show when a draft is saved.
- Offer an understandable, tested export and restore path that includes text, gratitude notes, and photos. Do not put access to existing entries behind a future subscription.
- Make past entries easy to find with a simple search and date browsing. Let users choose an earlier date when adding a page or gratitude note.
- Keep gratitude lightweight: one sentence should be enough, with no required streak or reminder.

## Release gates

- Complete encrypted storage for journal text, gratitude notes, photos, and transcription drafts; add an app lock and tested backup/restore path before using real personal content or distributing a public build.
- Test the phone-only path with no desktop installed and with the desktop offline. Test pairing, wrong-device rejection, interrupted transfers, retry, unpairing, and deletion of temporary desktop copies.
- Run usability and accessibility checks on capture, gratitude, and transcription review. Fix blocking issues before release.
- Update the threat model and privacy policy to explain the optional local transfer and where photos and text are stored. Validate migration from existing development databases.

## Deferred from the first release

Rainy Box, weekly reflections, personal handwriting training, and other expansion features. Existing calendar and notebook work can remain where it already supports the journal, but it should not delay the three release experiences above unless it blocks a coherent flow.

## Current milestones

These release milestones are distinct from the historical implementation milestone numbers in the README and decisions log. Completion means the acceptance checks pass, not just that a screen exists.

### R1 — Phone journal and UI/UX

- Finish the entry and photo flow, including clear navigation, editing, empty states, loading and error states, accessible controls, and readable large text.
- Add autosaved, recoverable writing drafts and make prior entries easy to find by date and simple search.
- **Accept when:** someone can capture, write, leave, return, and find an entry on a real phone without a desktop, including after an interrupted draft.

### R2 — Gratitude log

- Add offline create, view, edit, and delete for dated gratitude notes, reachable from primary navigation. Allow short notes and backdating without a required streak.
- **Accept when:** notes survive app restarts, appear under the chosen date, and can be corrected or removed without affecting journal entries.

### R3 — Optional desktop transcription

- Ship the desktop companion, explicit pairing, authenticated encrypted local transfer, transcription, and editable draft return. Keep manual transcription on the phone.
- **Accept when:** a selected saved photo can round-trip to a paired desktop and back; a missing desktop never blocks phone journaling; failures and retries preserve the photo and existing text.

### R4 — Trust and release readiness

- Encrypt stored content, add app lock, implement and test complete export/backup and restore, validate migrations, and document privacy and desktop data handling.
- Test accessibility, usability, offline phone use, and interrupted transfer/recovery scenarios.
- **Accept when:** a fresh device can restore text and photos, the desktop path protects private data, and the public build passes the release gates above.
