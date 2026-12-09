# OneGram

Private experimental fork of https://github.com/Koustubh12345/TenseiGram.
Prepared using Termux; compilation runs on GitHub Actions.

Current stage: direct media saving, native Downloads controls and protected-video upload repairs compiled, signed and verified in run 48267234768 (source 82d4befd34b436236e30314f29026dda58437c31). All 25 regression checks pass. OneGram.apk version code 73035 updates the existing installation with its package/signing key unchanged. Open media > three-dot menu > Save To Folder; manage individual/bulk network Pause/Resume/Cancel from Mods > Downloads. Final folder copying has Cancel and cleanup. Phone acceptance of navigation, transfers and a fresh forward of the original video is pending. Splash/header, persistent plugin choices, edit/deleted history and story scheduling are preserved. See docs/MEDIA_EXPORT.md and docs/APK_VALIDATION.md.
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
