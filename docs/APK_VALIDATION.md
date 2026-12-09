# OneGram APK Validation

Delivered file: /storage/emulated/0/Download/OneGram.apk. Package com.tensei.pluginlab; version code 72995; ARM64; 117.3 MiB.

Hosted run 48241424906, source 1e00ea3bc28e1aedeb4a7273350b63b621fcc1be. SHA256: `c550a12a48311272b772a454d2e29ec99de5a8b97b30203e78b8622b64eb055d`.

All 17 local and hosted regression tests passed, then Android compilation, packaging, signing and hosted native-runtime verification passed. Downloaded ZIP integrity and signature checks pass. The signing certificate matches the preceding Plugin Lab APK; original libtensei.so and libtmessages.49.so match byte for byte. All bundled app labels reported by aapt are OneGram.

Packaged resources include the supplied horizontal and portrait artwork; original source PNG hashes match the user's DCIM/Screenshots files. The compiled animated vector targets onegram_spin and the inline animator has rotation and duration 900 ms. DEX contains OneGramSplash, OneGramBrandDrawable, OneGram Mods, the automatic-start controls, story history and the retained edit-history heading. These checks prove packaging, not physical-device appearance.

The default icon uses light/dark backgrounds; all six launcher component names and alternative background choices remain. App-selected theme now takes precedence over the system fallback in the Mods theme helper. Logo artwork renders with transparent white canvas in either theme. The existing launch activity shows the portrait splash with a rotating symbol and static wordmark; restored screens, notification/deep-link/share opens and scheduled jobs skip that overlay. The overlay respects disabled animations and removes itself after its short animation.

Accounts, package identity, signing key, plugin IDs/preferences, native services, story queue/history storage and legacy internal media paths remain stable. Existing example plugins are relabelled at display time, without requiring re-import or toggling their saved enabled state. Updated source samples were refreshed in Download/PluginLabSamples. Source and upstream license/donation attribution remain accessible without inventing OneGram social accounts or payment recipients.

Phone acceptance remains: install OneGram.apk over the existing app (do not uninstall); confirm launcher name/icon, Mods/About and a fresh launcher splash in light and dark app themes. Verify the symbol spins while text stays still, then confirm existing login, plugin restoration, story queue/history and message retention/edit history remain. The user reports story publication and automatic plugin restoration working in the preceding build; branding appearance and physical regression checks remain for this update.

The preceding Download/TenseiGram-Plugin-Lab.apk was removed only after the new APK was verified and copied successfully, leaving one delivered APK. Temporary archive, extracted candidate and transfer scripts are removed after delivery; no local Gradle/SDK/NDK/dependency download occurred.

Build usage: 504 seconds = 0.1400 observed runner hours. Approximate recorded project total: 2.8139 hours. This is not account-wide billing or remaining quota.
