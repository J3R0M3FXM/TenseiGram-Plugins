# Deleted Message Retention

Incoming remote deletion updates keep already-stored incoming messages while Show Deleted Messages is enabled. It cannot recover content never received by this device. Outgoing messages remain outside this retention rule. The existing timestamp bin icon is preserved.

Markers and persistent local-delete tombstones are scoped by Telegram user ID and dialog ID. Multiple observers read the same tombstone without consuming it, including after restart. Local deletion wins over an old in-memory bin flag and a later server deletion echo. Scheduled/quick-reply/welcome message IDs cannot create normal-message tombstones. Cached channel lookups require matching dialog IDs; migrated-chat retention uses the migrated dialog ID. Channel range deletion removes precisely the rows actually selected for deletion, including incoming local deletions.

Existing ambiguous markers from multi-account installations are preserved in their old preferences file but not assigned arbitrarily to one account. Single-account installations migrate their legacy flags once. No message bodies or media are duplicated by the marker store, and retention does not download media. Retained messages still occupy the normal Telegram database/cache; this is not a separate unlimited media backup. Local removal also clears its saved edit-history rows.

Host tests compile and execute actual marker methods with persistent fake Android preferences, covering account/dialog collisions, ambiguous legacy migration, account slot reuse, repeated observers, restart and local-delete precedence. Real device tests must cover deletion with chat open/closed and after reopening the app, plus deliberate local deletion of a retained message.
