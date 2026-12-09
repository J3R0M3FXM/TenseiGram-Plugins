# OneGram APK Validation

Delivered file: /storage/emulated/0/Download/OneGram.apk. Package com.tensei.pluginlab; version code 73015; ARM64; 117.3 MiB.

Hosted run 48253729628, source ec036d9b4fc6d87982b0a47f7dbd23a5369d887c. SHA256: `5ab06f676ed14d64c392256f37bc14402e2c7b19321a737e98cb1ba38da0ed67`.

All 19 local and hosted regression tests passed, followed by Android compilation, packaging, signing and hosted native-runtime verification. Downloaded APK ZIP integrity and signature checks pass; its certificate matches the preceding OneGram APK. Original libtensei.so and libtmessages.49.so match byte for byte. All localized launcher labels remain OneGram.

Repairs address the screenshots showing only the native splash icon, a custom emoji over the header name, and cleared engine startup choices. Launch eligibility is captured before the consumed intent is cleared; Android 12+ shows the full portrait at platform splash exit, including cold restored launcher activities. The portrait artwork is capped to 232 dp width (approximately 96 dp visible icon) and 80 percent of the viewport, centered with its original proportions. The symbol repeats at 800 ms per turn while the ONEGRAM wording remains static during the 2.4-second overlay. The compiled native animator also repeats at 800 ms. Rotation/activity recreation in an already-running process does not replay the overlay; notification/deep-link starts skip it. Disabled animations remain respected.

The expanded and collapsed chat-list headers now display the supplied icon-and-wordmark artwork, with the emoji positioned after its measured width. Connection/story status text retains a separate measured-width path. The native vector mark uses unioned cutouts to remove the overlapping-node checker artifacts. The artwork's transparency filter survives theme filter clearing.

Engine On now persists automatic startup immediately. Requested plugin choices are committed before loading, and displayed separately from runtime activity. Normal closes, swipes, reboot, app updates and memory kills do not erase choices. The old 30-second interruption rule is removed. Matching confirmed Java/native startup crash records may isolate a crashing plugin or pause core initialization using a separate recovery flag; they do not clear the saved automatic-start intent. Unknown exits are not assumed to be crashes. Source tests execute the actual startup recovery helper, controller recovery methods, splash install/lifecycle methods and header positioning expressions with platform fakes.

The downloaded APK contains OneGramEngineRecovery, the branded-header predicate, the repeated splash, the original history classes and edit-history heading. Packaged animated-vector and inline animator XML verify the named rotation group, 800 ms duration and infinite repeat count. Package/signing identity, plugin IDs/files/settings, schedule/history storage and native services remain stable. No plugin re-import is required for these fixes.

Phone acceptance: install as an update, then turn Plugin Engine on once (the old guard may already have cleared its saved preference); choose desired plugins if any were previously disabled. No 30-second wait is required. Verify restoration after an immediate close/reopen and a reboot. Check the compact full wordmark/repeated spin on a cold launch, both expanded and collapsed designed chat headers with a separated custom emoji, and light/dark rendering. Hosted checks do not prove physical-device appearance or background runtime behavior. Existing login, message history/retention and scheduled-post data should remain; confirm these on the phone.

The prior APK was replaced atomically only after the candidate passed verification. Temporary download/archive/candidate/scripts are removed after release; no local Gradle/SDK/NDK/dependency download occurred.

Build usage: 657 seconds = 0.1825 observed runner hours. Approximate recorded project total: 3.1692 hours. This is not account-wide billing or remaining quota.
