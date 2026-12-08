Latest ARM64 update: hosted run 48077744641, source 79014eb2fd3d42cc4132dbbf2aa170c8938ccfaa.

SHA256: `2d0167feaa3a3b2f79b88123aa20a02d29b788950ae46d672bfb2ec1483d1fda`

Package com.tensei.pluginlab; version code 72935; Android 8+; ARM64 only; 117.5 MiB APK.
Signature matches the previous installed test APK. Native libraries remain packaged, and original Telegram/TenSei libraries match the previous APK byte for byte. The corrected explicit Java iterator is present in the bundled Python runtime. Nine host tests passed, including a regression for non-iterable Java EntrySet context conversion.

Phone results: login, engine startup, plugin import/enable, and Saved Messages hook passed. Menu registers; its callback fix is packaged and awaits phone retest. Engine restart remains manual per process.

Run 48071692623 was cancelled after packaging ran much longer than the prior build. Normal and force cancellation were requested; GitHub eventually completed cancellation but returned no job log. Replacement 48077744641 passed with separate compilation and packaging steps.

Downloads contains the updated TenseiGram-Plugin-Lab.apk and small sample plugins. Previous download replaced only after verification; temporary APK download removed.
