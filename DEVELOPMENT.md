# TenseiGram Plugin Lab

Private experimental fork of https://github.com/Koustubh12345/TenseiGram.
Prepared using Termux; compilation runs on GitHub Actions.

Current stage: isolated baseline build. Plugin engine is not implemented.
See docs/PLUGIN_PORT.md for the integration work and acceptance requirements.

## Phone workflow

Run `python scripts/check_project.py` for local source/storage checks.
Builds are manual only; pushing commits does not consume Actions minutes.
Run Plugin Lab ARM64 manually after source checks and review.
Do not run Gradle on this phone for this project.

Compile-only runs intentionally use no Telegram identity and upload no APK.
For an installable test APK, configure repository secrets TELEGRAM_API_ID,
TELEGRAM_API_HASH, PLUGINLAB_STORE_PASSWORD, and PLUGINLAB_KEYSTORE_BASE64.
The keystore alias must be `pluginlab`. Keep its original private backup for updates.
Then manually run Plugin Lab ARM64 with package_apk enabled.

Telegram app credentials come from https://my.telegram.org/apps, not BotFather.
Store them in a user-managed private file outside the repository. Never commit them.
Firebase push needs a separate project configuration for com.tensei.pluginlab.

This app is independent of both upstream projects. Existing TenSeiGram remains
installed separately; login and device behavior need testing after a build succeeds.
