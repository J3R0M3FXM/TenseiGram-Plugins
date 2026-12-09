Latest ARM64 update: hosted run 48220291488, source 1e4dbf481146124f3242c6ba402fc272261c7ab8.

SHA256: `1b86a584308204420846c7c1225b5e92b1d762f4b5934c28de633eea670021dc`

Package com.tensei.pluginlab; version code 72985; ARM64 only; 117.6 MiB APK.

All 17 local and hosted tests passed, followed by Android compilation, packaging, signing and hosted native-runtime verification. The downloaded APK passes ZIP integrity and signature verification; its certificate matches the preceding APK. Original libtensei.so and libtmessages.49.so match byte for byte. DEX contains the history class, publication details, automatic-start switch and recovery marker, original date picker and edit-history heading.

Delivered changes: publication history (300 metadata records, 256 KiB cap), 15-entry/512 MiB queue with 512 MiB free reserve, one scheduled upload at a time, and matching Plugin Engine/Start Automatically switches in TenSei Mods. Telegram publication timestamps are distinct from acknowledgement time. Old completed schedules cannot be reconstructed. Regular Telegram upload/conversion caches remain separate from the durable queue budget.

Automatic startup is opt-in. It restores saved plugin choices. Turning Plugin Engine off also turns automatic startup off. A process ending during the 30-second startup window pauses automatic loading on the next launch; interrupted plugin initialization also disables that plugin. Installed sources and other choices remain. This is a startup recovery guard, not protection from every later plugin crash.

Device acceptance is still required: update Plugin Lab in place, re-import pluginlab_story_scheduler.py (0.2.0), enable it, turn on both Mods switches, leave the app open at least 30 seconds, then restart and verify restoration. Schedule an explicitly chosen story and inspect Scheduled Stories > Publication History. Verify actual posting and background timing on the device; no development script publishes a story. Native deleted-message retention also remains subject to device acceptance.

The APK in Download was replaced only after verification. Matching .plugin and .py scheduler files were refreshed in Download/PluginLabSamples. Temporary artifact/download/verifier files are removed after delivery. No Gradle, SDK, NDK or new build dependencies were downloaded to this phone.

Run 48220291488: 661 seconds = 0.1836 runner hours. Approximate recorded total: 2.6739 hours, not account-wide billing or quota balance.
