# OneGram APK Validation

Delivered file: /storage/emulated/0/Download/OneGram.apk. Package com.tensei.pluginlab; version code 73035; ARM64; 123063975 bytes (117.4 MiB). Source 82d4befd34b436236e30314f29026dda58437c31, hosted run 48267234768.

SHA256: `f96cd741e3048619eb37deed2921c7fb3484beaf3e8d267fd0202ecf84994e17`.

All 25 local and hosted regression checks passed, followed by Android compilation, packaging, signing and hosted native-runtime verification. The downloaded APK passes ZIP integrity and signature checks; its signing certificate matches the previous OneGram update. Original libtensei.so and libtmessages.49.so are byte-for-byte unchanged. All localized launcher labels remain OneGram. DEX inspection confirms direct saving, Downloads controls, the failed-download recovery method and keep-source upload flag, plus retained engine recovery, splash, story scheduler and edit-history code.

Open photo/video > three-dot menu > Save To Folder. Generic non-previewable downloaded attachments offer File Actions directly when tapped. Missing media is downloaded through the native loader before the selected-folder copy. A single folder-result dispatcher routes the picker response to the initiating handler, including viewer and Downloads requests. The message/album Save To Folder option remains available. Protected sources require Mods > Enable Forward; the plugin engine is not needed.

Mods > Downloads and media viewer > Downloads list native tracked documents/videos plus bounded user-requested photo metadata. Per-item Pause/Resume/Cancel and Pause All/Resume All/Cancel All act on pending downloads. Completed files are kept; completed history missing from disk is excluded from bulk resume. Queued album items retain Pause All intent. Native failure restores a paused record for manual retry without automatically restarting the network. Photos add at most 128 entries/1 MiB per account slot; the index stores metadata, not media copies. Existing untracked old photo cache cannot be reconstructed as download history.

Restricted videos/documents now upload their downloaded local file with cloned, reset remote identity, preserving captions and target topic/scheduling/payment context. A per-message keep-source flag skips the ordinary post-upload cache rename so the incoming cached file stays in place. Unsupported media is not silently reduced to caption text. Photos retain source reference-refresh context. The reported exact server error was not supplied, so the repair still requires phone acceptance by forwarding the original downloaded video afresh.

Network downloads support pause/resume using native partial data. The final folder copy supports Cancel and incomplete-output cleanup, not byte-offset resume. A live request continues to its chosen folder after download completes. Force-stop/process death stops that continuation; manually resume the retained download, then choose Save To Folder again. View-once/self-destructing media, hidden sensitive previews and paid media remain excluded. See docs/MEDIA_EXPORT.md.

The compact supplied splash, both branded chat headers, persistent plugin choices, native message edit/deleted retention and local story scheduling remain in this update. Package, signing key, plugin identifiers, preference/storage identifiers and native services remain stable. No plugin re-import or uninstall is required. Existing login/history/schedules should remain; confirm on the phone.

Phone acceptance pending: test direct menu navigation and folder grants; save full files from the requested chat/group/channel sources; verify individual/bulk pause/resume progress, queued albums and cancellation preserving completed files; inspect saved file integrity; and forward the original video again. Hosted checks do not establish physical-device success.

The prior APK was replaced atomically only after verification. Temporary download/candidate/scripts are removed after release. No local Android SDK/NDK/Gradle build or dependency download occurred.

Build usage: 464 seconds = 0.1289 observed runner hours. Recorded project total approximately 3.7284 hours, including stopped runs 48264445631 (0.0942 hours) and 48265501380 (0.1486 hours). This is project runner time, not account-wide billing or remaining quota.
