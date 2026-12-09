# OneGram Branding

OneGram updates the existing independently signed application in place. The package remains com.tensei.pluginlab, with unchanged signing certificate, account databases, plugin IDs/preferences, native services, schedule IDs and private storage names. Internal Java/resource identifiers and upstream source/license URLs remain stable; they are not app branding.

User-supplied systemwide.png and splash.png from DCIM/Screenshots are stored unchanged as drawable-nodpi/onegram_systemwide.png and onegram_splash.png. The horizontal artwork is drawn in the Mods hero; the portrait image is used by the existing launch activity. A native colour filter makes the white image canvas transparent and keeps the supplied mark/lettering blue against either theme. No generated animation frames, extra services, remote images or new libraries are needed.

The splash rotates the symbol only through one 900 ms turn, while the name remains readable. It removes itself after 950 ms, cancels animation/callbacks when detached, and respects the system animation-disabled setting. Only a fresh MAIN/LAUNCHER activity displays it: restored/rotated screens, notification opens, share intents, deep links and scheduled background work do not wait for it. Android 12+ also receives a matching native animated-vector splash. Its visibility is controlled by Android; the portrait animation is drawn inside the existing activity, without a separate splash Activity.

Launcher and monochrome notification marks use a lightweight vector following the supplied hexagon/network symbol. All six launcher alternatives retain their component names and colour-background choices. The default launcher background adapts to system light/dark mode. The Mods/settings/splash theme helper honours the app's selected theme before falling back to the system theme, so a manually selected light theme is not overridden by a dark system setting.

App names in all 18 bundled locales, Mods/settings headings, onboarding, contact shortcuts, previews, notification identity and bot-host UI now use OneGram. Downloaded language strings normalize the preceding client's visible name too. Existing example plugins are relabelled at display time without rewriting their source or changing their enabled state/settings; sample source updates retain the same IDs and the accepted Saved Messages smoke-test response.

About links distinguish OneGram's maintainer/repository from upstream code and donations. Existing donation functionality and upstream copyright/license material are retained; no new OneGram channel, group or payment recipient is invented.

Device acceptance: install as an update; confirm the existing account, engine/plugin restoration, queued posts and edit/deletion features remain. Check launcher icon/name, OneGram Mods, About and a cold launch in both app light and dark mode. Confirm only the symbol spins, no animation is shown during notification/deep-link opens, and Android's animation-off preference is respected. Hosted compilation and packaging do not prove the physical splash appearance.

Platform reference: https://developer.android.com/develop/ui/views/launch/splash-screen.
