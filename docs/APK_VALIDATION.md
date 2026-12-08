Latest ARM64 update: hosted run 48064959870, source 5991de8.

SHA256: `2ac66235aabf9ef7711707846782e5f52dbcdc330a5efe88320f31488c2abaea`

Package com.tensei.pluginlab; version code 72925; Android 8+; ARM64 only; 117.5 MiB APK.
Signature matches the previous test APK, allowing an in-place update preserving login and data.
Native JNI loader exports and dependencies checked; original Telegram and TenSei libraries match the previous APK byte for byte. Hosted packaging verified exact generated hook and C++ libraries. Eight host tests passed.

First phone login passed. Plugin startup previously failed because the loadable hook library was missing. This update packages it; physical-device engine and plugin retest remains pending.

Downloads contains TenseiGram-Plugin-Lab.apk and PluginLabSamples with the two small smoke-test plugins. Previous downloaded APK replaced after verification; temporary inspection/build-download files removed.
