# Plugin integration status

This is an independent experimental fork. The first engine port is implemented
and passed hosted compilation and signing verification in run 48060441253.
Login, engine, sample hooks and edit-history viewing have passed phone tests. The new retention fixes and scheduler still require device acceptance. Do not interpret
a successful build as compatibility with every exteraGram plugin.

## Pinned sources

- TenSeiGram: Koustubh12345/TenseiGram @ 9933ccafb759a5699ef5aa53bbf3ee3b2cf98d98
- exteraGram reference: exteraSquad/exteraGram @ b4d852f48f2734a0bee1a74a0939be621612262a
- Inspected SDK: 1.4.6.5, Python 3.11.

## Baseline

- Separate application ID: com.tensei.pluginlab.
- Keep upstream icons, native libraries, bot runner, and TenSei modifications.
- Disable upstream app updater to avoid replacing the fork.
- Use independent signing material and private Telegram API credentials.
- Firebase needs a configuration registered for this application ID; upstream Firebase
  configuration is not applied. Background push acceptance remains untested.
- Compile-only CI does not require credentials and cannot produce an installable APK.

## Implemented first port

- Embedded Python 3.11 and vendored SDK 1.4.6.5, with a host-specific initializer.
- Original ClassProxy, hook filters, and Xposed wrappers, plus native hook libraries and the pinned patched Chaquopy 17.0.2 artifacts.
- TenSei Mods pill switches for Plugin Engine and opt-in Start Automatically, startup recovery, per-plugin lifecycle, disable/unhook, and import/remove.
- Static metadata inspection before execution; 2 MiB source limit per plugin, 32 MiB total.
- Request/response, individual/container updates, outgoing message, and app event hooks.
- Message, chat, profile, and main-menu plugin actions with real account/context data.
- Persistent basic settings (switch, selector, input, text, header, divider).
- Separate signing identity; original native services, launcher icons, and mods retained.

## Remaining compatibility work

- Custom settings factories/subpages. Legacy drawer actions are presented in the main menu,
  because this Telegram revision uses the newer main-tabs interface.
- Elyx engine, catalog, SDK/analyzer self-updaters, and debugging server.
- Verify optional file/intent hooks against this Telegram revision.
- Real plugin and physical-device tests, including hook cleanup and account scoping.
- Runtime dependency downloads are intentionally unavailable; bundle reviewed dependencies.

## Port reference checklist

1. Integrate Chaquopy in the application/library module structure. Match Python 3.11.
2. Package the pinned SDK and compatible native hooking artifacts (ARM64 only first).
3. Adapt PluginsController, PythonPluginsEngine and their dependencies. The two core
   upstream files alone total 4,238 lines; both also depend on extera preferences,
   settings registry, UI helpers, analyzer, updates, and plugin model classes.
4. Connect request/response, update, outgoing-message, lifecycle, and menu hooks to
   this Telegram revision, preserving TenSei's existing hooks.
5. Add plugin install/uninstall, enable/disable, per-plugin settings, error reporting,
   crash recovery, and an engine-off startup path.
6. Preserve upstream copyrights and GPL notices. When importing covered code,
   include exteraGram's GPLv3 license and ADDITIONAL_TERMS.md, and add the required
   linked attribution in the app About UI.
7. Test plugin lifecycle, request cancellation/modification, settings persistence,
   Java hooks, and safe recovery on the actual device. Test requested real plugins
   individually; extera-specific internals are not automatically compatible.

## Storage policy

Keep project plus temporary reference below 2 GiB on the phone. No local Gradle,
SDK, NDK, Maven, pip, or native compilation downloads for this project. Clone only
shallow source, fetch references sparsely, build on GitHub, retain artifacts for
three days, and download only one accepted ARM64 APK. Do not clear Telegram app
storage or unrelated projects. Device media/cache is managed separately in-app.

## Sample provenance

examples/exteragram_partial_hooks_demo.plugin is copied without modification from
the pinned upstream plugins-pysdk/examples/partial_hooks_demo.plugin. It is an
optional UI demonstration that changes displayed names, statuses, and view counts;
it has not been tested on this phone. Start with the two smaller Plugin Lab samples.

## First device test and native loader correction

Login passed on the phone. Starting the engine exposed a missing `libexterahook.so`.
The pinned hook AAR contains static prefab archives, not a loadable JNI library.
The hosted build now links them with an explicit JNI initialization bridge and
the matching NDK 29 C++ runtime; APK validation requires both exact generated binaries.
The original Telegram and TenSei native libraries remain unchanged. Device retest is pending.

## Phone smoke-test progress

- Engine starts after native-loader correction.
- Import succeeds after shared-storage index refresh; identical `.py` sample copies are available.
- Both plugins enable; Saved Messages command returns `Plugin Lab: outgoing hook works.` (user confirmed).
- Message-context menu registers; clicking exposed a Java EntrySet/Python iteration mismatch.
  The bridge now uses an explicit Java iterator; regression test preserves message/fragment references, account zero and null values.
- The new APK adds opt-in automatic startup in TenSei Mods with confirmed-startup-crash recovery that preserves normal closure/reboot choices. Saved plugin choices restore after engine startup; this new flow awaits phone acceptance.
- Updated menu callback still requires phone retest.
