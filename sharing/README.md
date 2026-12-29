# OneGram 13.2.67 · Direct Telegram Streaming

Run only on a Linux host you control. This gateway uses a personal Telegram session with account-wide permissions. Its code only serves selected Saved Messages documents, but possession of the session file gives broader account access. Protect the host, use an encrypted private volume and restrict the service to an unprivileged OS user. Never send a login code or session file to anyone. To disconnect, stop both processes and terminate the gateway session under Telegram Settings → Devices.

## Installation

Use Node.js 24 and Python 3.11+ as the same dedicated user. From the sharing directory:

    umask 077
    python3 -m venv .venv
    .venv/bin/pip install 'Telethon>=1.40,<2'
    python3 -B test_gateway.py
    node test.mjs

Set these variables in the private shell for the Telegram worker only. Obtain API credentials locally from my.telegram.org. OWNER_ID is the numeric Telegram user ID containing Cold Storage.

    export OWNER_ID=replace_me DATA_DIR=/var/lib/onegram-direct
    export API_ID=replace_me API_HASH=replace_me
    .venv/bin/python gateway.py --login
    .venv/bin/python gateway.py

Complete login only on your server console. Provision the directory with mode 0700 for this service user. In a second shell run the viewer with the same OWNER_ID and DATA_DIR, the numeric bot ID of @PrimeNetworkPHbot, and a unique random owner key generated with openssl rand -hex 32. No bot token is required.

    export OWNER_ID=replace_me DATA_DIR=/var/lib/onegram-direct
    export BOT_ID=replace_me OWNER_KEY=replace_me
    node server.mjs

Supervise both commands with your service manager. Never publish the Unix socket, session, database, or secrets. Proxy a dedicated HTTPS origin to 127.0.0.1:8080, with no disk buffering, caching or URL logging. Preserve Range and cookies. Example Caddy site:

    share.example.com {
        log { output discard }
        reverse_proxy 127.0.0.1:8080 {
            flush_interval -1
        }
    }

Use /newapp in BotFather with @PrimeNetworkPHbot and short name coldstorage pointing to that HTTPS origin. Keep the existing Main Mini App and webhook unchanged. Under Cold Storage → Actions → Create Share Link, enter the trusted HTTPS origin and owner key, choose recipients and expiry. Blank IDs permit anyone with the link and any required PIN. Test with a small video and another account before sharing sensitive files.

## Behavior

Only metadata, access events and session state persist. The worker reads aligned 256 KiB blocks from Telegram into RAM. Streaming consumes gateway network bandwidth. No upload route exists. The source must remain in Telegram. Folder links are snapshots. Stream only cannot prevent screen recording or copying received bytes. Browser codec support varies. Use Shared Links to revoke or see the latest 100 access requests. Sessions expire after six hours. Reopen the Telegram link to renew. Old 13.2.66 links and server copies are not migrated or deleted. Retire any old deployment separately.
