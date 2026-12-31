# OneGram Composer

The chat-list + menu opens New Chat, New Group, New Channel, New Community, and Composer.
Creation actions use the native Telegram screens. New Chat lists contacts and known user dialogs,
filters names/handles/IDs, resolves handles with Telegram's username resolver, and opens known IDs.
An unknown numeric ID cannot be globally resolved by Telegram without peer access data.

Composer fits the caption to its content and scrolls on small screens
or with the keyboard open. It handles one photo/video per composition, or a text-only message.
Media uses the native album picker, with the system document picker when gallery permission is
unavailable. Local copies survive picker cleanup and restarts. Video edits are retained for chat
messages; My Story/X currently require an original video. Stories are limited to 60 seconds.

Caption uses Telegram's EditTextCaption formatting methods: regular/bold/italic/monospace,
underline/strikethrough/spoiler/quote/link. Bullets and numbered lists prefix selected lines while
preserving existing spans. Telegram message entities serialize with drafts and restore as spans.

My Story is optional and defaults off. Its audience is explicitly Contacts (default), Everyone,
or Close Friends. Chat, Groups and Channel open separate searchable multiple-selection lists.
Read-only/inaccessible group/channel destinations are excluded. Targets are deduplicated before
submission. Permissions and caption limits are rechecked, and paid-message destinations require
using their native chat for payment confirmation instead.

Post Now and Schedule require a final summary confirmation. Schedule uses date/hour/minute
dropdowns in the device timezone. Chat/group/channel scheduling goes through the native Telegram
scheduled-message queue. My Story scheduling uses the persistent existing Android story scheduler;
Android battery/network restrictions can delay it. Immediate story uploads use an independent file
copy so the native story uploader cannot rename/remove the file queued for chat or X attachments.

The existing X integration remains optional. A composer post prepares a local X review draft; no X
post occurs automatically. For a scheduled composition, X prepares a draft immediately and the user
chooses when to publish it manually. JPEG/PNG/WebP attachments retain the correct MIME type.

Save Draft stores caption entities, media/video metadata, audience, destinations, and selected time
in private storage per Telegram account slot and actual owner ID. Saved Drafts can reopen or delete
unsubmitted drafts. Leaving the screen also saves an in-progress draft. The bounded store retains
up to 24 active drafts and limits media to 128 MiB per file / 512 MiB total (story copies require extra room).

Before invoking any sending API, the record becomes submitted and is never replayed automatically.
This is a queue handoff, not confirmation of delivery. If the app stops during handoff, inspect native
messages, scheduled messages, Story Queue and X Drafts before composing again. Submitted records
retain their media to avoid breaking pending native uploads. They can be cleared explicitly after
confirming that native uploads and scheduled posts have finished. No live customer/group posts are used
for automated testing.

## Native visual design (13.2.21)

The approved compact layout now uses shared native view classes, not default Android form buttons.
`ComposerSurface` owns the editor card, media tile, inline formatting toolbar, three destination
cards, My Story/X switch rows, and fixed posting dock. Saved drafts are accessed from the action-bar
folder. A bounded background thumbnail decode previews the chosen attachment without loading a
full-resolution photo into the UI thread. Post/save/schedule still call the existing guarded flow.

`ContactListSurface` provides a rounded integrated search field and a recycled ListView of avatar
rows. Production binds real Telegram photos through BackupImageView with an explicit account;
names and handles/last-seen text have separate typography. Numeric IDs remain searchable and are
shown as secondary context only during numeric search. Blank New Chat search lists actual contacts;
search also includes known non-contact user dialogs. Group/channel multi-selection uses the same
rows with compact circular selection indicators and a prominent selected-count confirmation.

The Android harness loads these exact production layout classes with offline example identities.
It verifies action routing, selection feedback, light/dark appearance, larger text, and primary-action
bounds, and exports native rendered previews in the UI-check artifact. It does not make test posts.

### Telegram deep-link buttons

Use **+ Inline button** below the caption toolbar. Enter a label and a Telegram
link such as `https://t.me/primenetworkphbot?startapp=shop`. Composer saves
up to twelve buttons with the draft and pairs them in insertion order.
Removing a button closes the gap. A final unpaired button spans the row.

Use Post Now and review the destinations in PRIME Admin. The PRIME bot sends
plain text or a media caption. Private recipients must have started the bot.
Groups and channels must allow posting by the bot. Photos are uploaded to the
public PRIME media library and videos use PRIME asset storage. Review the
per-destination results before continuing to My Story or X. Each destination
is claimed once per draft. Use a new draft for a separate post.
Without buttons, normal Telegram delivery and scheduling remain available.

## Saved inline buttons

Choose **Saved buttons** and tap the links in the desired order, then tap **Add**.
The built-ins are ORDER NOW, CHAT SUPPORT, SYSTEM ADMIN, FOLLOW US (the PRIME Core X profile) and GROUP CHAT. Use **Custom button**
to enter a label and a Telegram deep link. Tap **Save** beside its label to reuse
it on this device with the same Telegram account. **Saved buttons → Manage**
removes custom presets without changing previously saved drafts.

Each draft keeps its own editable copies. Telegram receives up to six rows of
two buttons each. ORDER NOW always takes the full first row when selected.
The remaining five rows fit ten buttons in selection order. Use **Post Now** for
posts with buttons to chats, groups or channels.

For bot posts, Composer accepts original MP4s within the 128 MiB draft limit.
Videos above 50 MiB are compressed locally into a temporary copy before review.
The original stays in the draft. If conversion cannot fit the clip or preserve
its audio and duration, shorten the video or select a smaller export.
Photos still have a 10 MiB limit.

On new bot posts the ORDER NOW preset opens ADMIN CHAT and PRIME APP.
BACK TO MAIN MENU restores the original buttons. The server also queues a
restore after 15 seconds. The keyboard is shared in groups and channels.
