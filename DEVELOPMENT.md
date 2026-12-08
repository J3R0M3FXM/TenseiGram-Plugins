# TenseiGram Plugin Lab

Private experimental fork of https://github.com/Koustubh12345/TenseiGram.
Prepared using Termux; compilation runs on GitHub Actions.

Current stage: UI polish APK compiled and signed in hosted run 48093747070 (source 85b3a5557aa9535024b8e951a7a24e3b90202ea5). Plugin smoke tests and original/current message edit viewing passed on the phone; new Title Case labels/info dialog await phone acceptance.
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

## First plugin test

After a plugin-enabled build passes, install it alongside the original app and log in.
Open TenSei Mods > Plugins, import examples/pluginlab_hello.plugin, start the engine,
and enable the imported plugin. Open Settings and change the test toggle. Disable
and re-enable the plugin and verify the setting remains. Restart the app, explicitly
start the engine again, and check that the selected plugin and its setting return.
Verify that messages and calls still work before trying third-party plugins.

Supported initially: common SDK lifecycle, message/request/update hooks, Java hooks,
basic settings, and main/chat/profile/message actions. Legacy drawer actions appear
in the main menu in this newer Telegram UI. Custom settings factories,
Elyx, and app-specific plugins need further adaptation. Never label
these as tested until a device run confirms them.

A second sample, examples/pluginlab_hooks.plugin, adds a message-context action
and transforms `/pluginlab-test` only in the account's own Saved Messages.
Use it to verify outgoing message hooks and menu conditions. After disabling it,
the command should be sent unchanged and its context-menu action should disappear.

Run `python scripts/actions_usage.py` to calculate each run's observed runner hours.
It is read-only and does not start a build or report account-wide billing.
