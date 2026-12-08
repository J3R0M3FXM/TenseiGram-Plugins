Latest ARM64 update: hosted run 48089429295, source eaabf16f2fb99b75c63e28093607a47cd97bdffc.

SHA256: `4be7350de604cfcc07e34f57df8f7f010f44b1722651ab8ba0e1a43c495ed287`

Package com.tensei.pluginlab; version code 72945; Android 8+; ARM64 only; 117.5 MiB APK.
Signature matches the previous test APK. ZIP integrity and presence of the native hook runtime verified. Original Telegram/TenSei libraries match the previous APK byte for byte. New revision-codec, storage hook, history-table and missing-history viewer strings are present in DEX. All 11 local/hosted tests passed; hosted compilation, packaging, signing and exact native-runtime packaging verification passed.

Prior device tests confirmed login, plugin engine startup, import, saved settings, outgoing message modification and message-context callbacks. This build adds account-local edit history; its live capture/viewing and deleted-message regression still require phone acceptance. See [edit history test steps](EDIT_HISTORY.md).

Downloaded APK was replaced only after validation. Temporary build download removed. The manual engine restart policy remains unchanged, and native edit history does not require the plugin engine.
