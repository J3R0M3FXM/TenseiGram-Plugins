# X cross-post review drafts

New Post → Cross-Post offers Telegram Chats, X (review before posting), or both.
The story is published to Telegram first. Telegram chat copies remain ordinary photo/video
messages. When X is selected, OneGram retains an account-owned local review draft containing
the caption and the published photo/video. No X developer app, OAuth key, paid developer API,
private X API replay, or background Post-button automation is used.

For an immediate post, the X composer opens after the Telegram target picker is resolved.
A scheduled Telegram publication prepares a pending X draft instead of interrupting the screen
or publishing on X in the background. Open the X tab → Drafts to review it.

The normal X website handles sign-in, media uploads, account limits, edits, challenges and posting.
The caption is supplied through its web intent. The helper can populate its media input; it never
clicks Post. Review the X account, caption and attachment, then press Post yourself.
If the website changes or does not attach the file, tap its photo/video button and select
Use Prepared Media. Copy Text is available if X loses the caption during sign-in, or the caption
is too long for a URL. A different existing composer draft or attachment is not overwritten.

Drafts survive app restarts and are isolated by the actual Telegram user ID and account slot.
Media is copied into private app storage. A file removed by story/scheduler cleanup remains readable
through an already-open stream; otherwise the normal Telegram file loader obtains it. Retry is
available for failed/interrupted preparation. The current bounds are 16 active drafts, 128 MiB per
file and 512 MiB total local media. Closing/removing a local draft does not delete a post on X.
OneGram does not claim X publication success or automatically clear a draft after a website click.

The file bridge serves only the active owner's prepared JPEG/MP4 at an unpredictable exact HTTPS
X URL. Wrong nonces, draft IDs, owners and write methods receive 404. The file is never exposed by
an arbitrary filesystem path or a generic JavaScript interface. Existing X feed, download controls,
cookies, native navigation and proprietary footer remain available.

Validation: local executable Java tests cover real draft persistence/ownership, bounded queues,
copy failure/retry/closure, URL encoding, destination routing and scheduled manual review.
Android WebView fixtures execute the actual compose script and media bridge for photo/video,
manual-only Post, login/origin guards, existing attachments and different draft text.
These offline fixtures do not substitute for testing against a signed-in live X account.
