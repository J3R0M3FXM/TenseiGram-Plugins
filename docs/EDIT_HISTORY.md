# Local edit history

The upstream viewer existed without recording hooks or a visible menu action. This port captures the previous persisted message before the normal-message database replacement paths overwrite it, including update batches and history refreshes. The message field contains text or media captions. Reaction-only changes, duplicates and older edit timestamps do not create revisions. Secret-chat/scheduled/quick-reply/ephemeral storage paths are not part of this feature.

Long-press an edited message and choose **View edits**. The viewer shows original text only if the pre-edit database row had no earlier edit timestamp; otherwise it labels it a saved revision. It shows server message/edit dates in local time, current text, explicit truncation and an explanation when no earlier version was captured. Loading runs on the account storage queue. It does not depend on the plugin engine.

History uses a lazy table in the existing account database, keyed by dialog and message ID. It is separate from deleted-message retention. Limits: 8 revisions per message (earliest known plus recent changes), 2,048 characters per revision, 256 messages and 2 MiB of encoded history payload per account, plus SQLite table/index overhead. Oldest histories are evicted at the global limits. No media is copied and no backup account credentials are required. Existing upstream edit preferences were not reliable account-scoped records and are not imported or removed.

Local validation: production Java codec round trips timestamps, Unicode, empty captions and truncation markers; verifies full-text hashes detect edits beyond the saved prefix, duplicate suppression, retention of earliest version and malformed-data rejection. SQLite tests use production schema/queries to verify dialog/account isolation, persistence and count eviction. Hosted compilation and device acceptance are separate gates.

Phone acceptance after installing the update over Plugin Lab:

1. Keep Plugin Lab open while a second account sends **Original A** to it. Confirm receipt.
2. Edit from that second account to **Edited B**, then long-press the received message in Plugin Lab and choose **View edits**. Expect Original A and Edited B with timestamps.
3. Edit again to **Edited C**. Expect the first text, B and C. Restart the app and confirm they remain available, even with plugin engine off.
4. Repeat with a photo/video caption, and test edits while the receiver is backgrounded then reconnects. Only versions this client actually observed can be retained; multiple edits missed offline cannot be reconstructed.
5. Check a message already edited before this client received it: show an honest missing-history explanation rather than inventing an original.
6. Recheck deleted-message retention with the original setting enabled. This change must not alter it.

Hosted build 48089429295 and APK signature/content verification passed. Delivered as version code 72945. Original/current text and timestamps passed on the phone; additional scenarios above remain separate acceptance checks.

## Label and explanation polish

Phone capture/viewing passed: the screenshot shows the original and current message with distinct timestamps. This UI update uses **MESSAGE EDIT HISTORY** as the page title with an accessible info action. It moves the feature explanation and storage limits into that dialog, uses Title Case for revision/status labels, and retains the concise missing-history state. Stored content and dates are unchanged.

UI build 48093747070 passed and was delivered as version code 72955. Heading, labels and info dialog await phone visual acceptance.

Local deletion now clears the corresponding saved edit-history rows. Incoming messages retained after remote deletion keep their saved revisions.
