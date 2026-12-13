# OneGram Composer

The chat-list + menu opens New Chat, New Group, New Channel, New Community, and Composer.
Creation actions use the native Telegram screens. New Chat lists contacts and known user dialogs,
filters names/handles/IDs, resolves handles with Telegram's username resolver, and opens known IDs.
An unknown numeric ID cannot be globally resolved by Telegram without peer access data.

Composer is full width, vertically centered when its contents fit, and scrollable on small screens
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
