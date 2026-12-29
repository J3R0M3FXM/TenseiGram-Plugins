# OneGram sharing service

Run one instance per owner with Node.js 24 and a persistent private volume. This is separate from the Shopfront. In BotFather use /newapp with @PrimeNetworkPHbot, HTTPS viewer root and short name coldstorage. Leave the Main Mini App and webhook unchanged. Use the numeric bot ID only. Telegram Ed25519 signatures authenticate initData without a bot token.

Run `node sharing/test.mjs` for isolated synthetic integration checks. Start with `node --env-file=/etc/onegram-share.env sharing/server.mjs`. Keep this environment file outside Git and readable only to the service user.

    BOT_NAME=PrimeNetworkPHbot
    BOT_ID=numeric_bot_id
    OWNER_ID=numeric_telegram_id
    OWNER_KEY=independent_random_secret_from_openssl_rand_hex_32
    DATA_DIR=/var/lib/onegram-share
    PORT=8080

Use a dedicated public HTTPS host. Reverse proxy to 127.0.0.1:8080, preserve Content-Length, Range and cookies, disable request/response buffering and caching, and configure upload limits, timeouts, disk quotas and rate limits. Never serve DATA_DIR statically. Disable URL and credential logging. Use encrypted storage and restrict backups. The operator can read shared copies. The owner key gives full share management rights. Only enter it on the owner's device for the trusted server. Never enter a bot token in OneGram.

In Cold Storage select items, then More options → Create Share Link. Supply the origin without a trailing slash and owner key, then recipient IDs, optional PIN, expiry and download permission. Keep the screen open until a link appears. Share the PIN separately. Reopen Shared Links from the actions menu to copy links, inspect the latest 100 events or revoke. Use a small test video and a second Telegram account to verify launch, playback, seeking, rejection, expiry and revocation before sharing real content.

Folder links are snapshots. New shares upload a separate copy. Incomplete drafts are swept after 24 hours. Expired or revoked copies are removed, with metadata and history retained until operator deletion. Events identify access requests, including byte ranges, not viewing duration. The viewer needs Telegram initData, cookie support and a compatible media codec. Reopen the link for a new session after six hours or a service restart. Stream only disables download controls and the download route, but cannot prevent capture or saving playback bytes.
