# OneGram

Private experimental fork of https://github.com/Koustubh12345/TenseiGram.
Prepared using Termux; compilation runs on GitHub Actions.

Current stage: native Save To Folder compiled, signed and verified in hosted run 48258178517 (source 32f40ee070cd7b791cf8fa4e52c9681f8890639d). All 21 regression tests pass. OneGram.apk version code 73025 updates the existing installation with its package/signing key unchanged. It exports downloaded photos, videos and files from accessible chats/groups/channels using a remembered Android folder grant; protected sources use the existing Enable Forward switch. Cancel and incomplete-output cleanup are included; pause/resume is not. Physical-device acceptance is pending. Splash/header, persistent plugin choices, edit/deleted history and the story scheduler remain in this APK. See docs/MEDIA_EXPORT.md and docs/APK_VALIDATION.md.
See docs/PLUGIN_PORT.md for the integration work and acceptance requirements.

## Phone workflow

Run `python scripts/check_project.py` for local source/storage checks.
Builds are manual only; pushing commits does not start an Actions build.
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
Open TenSei Mods, turn on Plugin Engine, then open Plugins and import examples/pluginlab_hello.plugin,
and enable the imported plugin. Open Settings and change the test toggle. Disable
and re-enable the plugin and verify the setting remains. Enable Start Automatically in TenSei Mods, restart the app, and check that the selected plugin and its setting return.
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


## Engine Controls

TenSei Mods now contains matching pill switches for Plugin Engine (Python plus Java hooks) and Start Automatically. Automatic startup is opt-in and restores saved enabled plugins after application initialization. Turning Plugin Engine off also turns automatic startup off. Per-plugin switches and import remain in Plugins.

Engine On saves automatic startup and restores the saved plugin choices. The previous 30-second marker rule was removed because a normal early closure/reboot could turn startup off. Markers now cover actual initialization only; matching confirmed Java/native crash records trigger recovery without clearing other saved choices. Unknown exits, swipes, reboots and OS kills retain settings. See docs/ONEGRAM_BRANDING.md for recovery semantics and device acceptance.
