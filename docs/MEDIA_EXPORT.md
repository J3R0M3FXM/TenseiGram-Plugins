# Built-In Forwarding, Downloads And Folder Saving

## Direct Saving

Open a photo/video and tap **⋮ > Save To Folder**. The viewer closes before opening the Android destination dialog/picker. Generic files that cannot be previewed show **Open / Save To Folder / Downloads** when the downloaded attachment is tapped. The attachment/message menu also retains Save To Folder, including album export. Long-press is optional. Supported media from accessible private chats, public/private groups, supergroups/forum topics and channels uses the same handler; protected sources require **Mods > Enable Forward**. View-once/self-destructing media, hidden sensitive previews and paid media are excluded.

Choose a destination once; later requests offer **Save Here** or **Choose Another Folder**. Missing media is downloaded with Telegram's existing FileLoader before exporting. A **Downloads** button opens the controls while the download-and-save request stays active. Folder-picker results route once to the initiating handler, including requests started from the viewer or Downloads page. No plugin engine is required.

The destination applies to this explicit action, not automatic Telegram downloads or existing Save To Gallery/Downloads commands. Android controls selectable directories: https://developer.android.com/training/data-storage/shared/documents-files

## Downloads

Open **Mods > Downloads** or **media viewer ⋮ > Downloads**. Ongoing/paused items and downloaded items are listed separately. Tap an item for **Pause / Resume / Cancel Download**, **Save To Folder**, or **Open**, as applicable. The top controls provide **Pause All / Resume All / Cancel All** for the current account's pending inventory. Cancel All asks for confirmation and keeps completed files. Bulk actions skip completed history, including completed files since removed from the device; they do not redownload old history. Missing completed files have a separate, explicit **Download Again** action.

Native document/video inventory is reused. User-requested photos add at most 128 metadata entries and 1 MiB per account slot; no thumbnail or media copy is stored in the index. Photo metadata and native document records survive ordinary relaunch and remain scoped to the Telegram user, including account-slot reuse. Existing untracked photo cache files cannot be reconstructed as historical download records. Sticker/thumbnail automatic caching is not a user download inventory.

Pause uses FileLoader cancellation without deleting partial data; Resume uses the native loader and its existing resume data. Cancel removes the pending item and requests partial-file deletion. It never deletes completed media or exported folder copies. Pause All also pauses later queued album items; resuming one item does not implicitly unpause the rest. Download progress remains independent from plugin engine startup. If a native network failure removes the document record, the save continuation restores its paused inventory entry so Resume remains available; it never automatically retries the network.

Pause/resume controls the network download stage. The final folder copy has Cancel and incomplete-output cleanup, not byte-offset resume. An in-process download-and-save request continues to its chosen folder after the full download finishes. Force-stop/process death stops that continuation: the Downloads inventory/partial data can still be resumed manually, then Save To Folder must be selected again. No exact background completion or automatic restart after Force Stop is promised.

## Forwarding Repair

The old restricted-video copy reused its source document reference with no local path/source-refresh context. For a downloaded restricted video/document, the repaired handler clones metadata, clears only the clone's remote identity/access hash/reference and uploads the existing local file as a fresh attachment. Original message metadata is not mutated. A per-message keep-source flag also excludes the incoming cached file from the normal post-upload rename path, preserving its path without a full-file staging copy. Captions, target topic, scheduling/repeat settings and paid-message context are retained. Undownloaded documents prompt for the full download rather than creating an unusable reference-only outgoing item. Unsupported media is not silently replaced with just its caption. Photos retain source context so FileRefController can refresh expired references. Ordinary Telegram forwarding stays on its original path.

The device-reported failure was a video with a red exclamation mark. Its exact server error was not supplied; this repair addresses the identified video-copy defect, and requires a fresh on-phone forward of the original video. Retrying an already-failed bubble created by the old build may retain its old data. Normal Telegram account/size/recipient permissions still apply.

## Storage And Validation

Export runs off the UI thread with a 64 KiB buffer, direct from the native cached file to the selected provider. Full-file staging copies are not created. Account identity, source existence/length, cancellation, filename collisions and actual successful counts are checked. Failed output is removed; a durable URI record allows the next save to clean up the exact unconfirmed output after process interruption. A warning identifies cleanup failure without logging paths or contents. Earlier completed album outputs remain if a later item fails.

Executable JVM checks cover bounded streaming, full-disk/write/close failures, cancellation and changed sources; protected-source and ephemeral exclusions; bulk controls preserving completed files/partial resume data; folder-result routing; and fresh protected-video preparation without mutating the source metadata or losing target context. Hosted Android compilation, signing and APK verification are separate gates. Phone checks remain necessary for picker navigation, pause/resume byte continuity, queued album controls, bulk cancellation, saved-file integrity and successful forwarding.
