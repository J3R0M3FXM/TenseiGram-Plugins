# OneGram Branding

OneGram updates the existing independently signed application in place. The package remains com.tensei.pluginlab, with unchanged signing certificate, account databases, plugin IDs/preferences, native services, schedule IDs and private storage names. Internal Java/resource identifiers and upstream source/license URLs remain stable; they are not app branding.

User-supplied systemwide.png and splash.png from DCIM/Screenshots are stored unchanged as drawable-nodpi/onegram_systemwide.png and onegram_splash.png. The horizontal artwork is drawn in the Mods hero; the portrait image is used by the existing launch activity. A native colour filter makes the white image canvas transparent and keeps the supplied mark/lettering blue against either theme. No generated animation frames, extra services, remote images or new libraries are needed.

The full portrait splash rotates only the symbol continuously at 800 ms per turn while keeping the name static; it removes itself after 2.4 seconds. It cancels animation/callbacks when detached and respects disabled animations. Eligibility is captured at launcher installation time, before LaunchActivity clears the consumed intent. On Android 12+ the full portrait attaches at the platform splash exit, after which the system view is removed. Fresh process launcher restores are supported; a process-level guard prevents replay on rotation/activity recreation. Notification, share, deep-link and scheduled-job starts skip the overlay. The native animated-vector icon repeats too. No separate splash Activity is used.

The chat-list header uses the exact supplied horizontal icon-and-wordmark artwork, cropped at draw time to its ink bounds. The custom emoji's left edge follows the measured 128 dp brand view, or the current animated connection/story text width, plus a gap. It no longer relies on a hidden unmeasured logo. The draw-time transparency filter survives ImageView theme colour-filter clearing. Header and splash regression harnesses execute the actual relevant Java methods with platform fakes; on-phone appearance remains to be checked.

Launcher and monochrome notification marks use a lightweight vector following the supplied hexagon/network symbol. All six launcher alternatives retain their component names and colour-background choices. The default launcher background adapts to system light/dark mode. The Mods/settings/splash theme helper honours the app's selected theme before falling back to the system theme, so a manually selected light theme is not overridden by a dark system setting.

App names in all 18 bundled locales, Mods/settings headings, onboarding, contact shortcuts, previews, notification identity and bot-host UI now use OneGram. Downloaded language strings normalize the preceding client's visible name too. Existing example plugins are relabelled at display time without rewriting their source or changing their enabled state/settings; sample source updates retain the same IDs and the accepted Saved Messages smoke-test response.

About links distinguish OneGram's maintainer/repository from upstream code and donations. Existing donation functionality and upstream copyright/license material are retained; no new OneGram channel, group or payment recipient is invented.

Device acceptance: install as an update; confirm the existing account, engine/plugin restoration, queued posts and edit/deletion features remain. Check launcher icon/name, OneGram Mods, About and a cold launch in both app light and dark mode. Confirm only the symbol spins, no animation is shown during notification/deep-link opens, and Android's animation-off preference is respected. Hosted compilation and packaging do not prove the physical splash appearance.

Platform reference: https://developer.android.com/develop/ui/views/launch/splash-screen.

## Persistent Engine Choices

Turning Plugin Engine on now saves automatic startup immediately. Explicit Off clears it; ordinary app closures, swipes, reboot, memory pressure and app updates do not. Enabled plugin choices are committed before loading their code and shown as saved choices in the manager, independently of current runtime activity. A caught load error retains the requested choice and reports the error, rather than silently erasing intent.

The old 30-second unfinished-start rule is removed. A startup marker records PID/time only during actual initialization. On API 30+, recovery consults the matching ApplicationExitInfo record; only a confirmed Java/native crash at or after that initialization qualifies. A crashing initializing plugin is isolated, while other choices remain. A core startup crash pauses execution with a separate recovery flag, preserving the saved auto-start preference; manual Engine On retries. Missing/old exit records and pre-30 unknown exit reasons are not assumed to be crashes. Settings are never cleared merely because the app ended before a timer fired.

Reference: https://developer.android.com/reference/android/app/ApplicationExitInfo.

The expanded stories action bar uses the same 128 x 32 dp supplied artwork as the collapsed header. A centered, non-recolored span keeps the title accessible as OneGram and lets the existing title layout place the account emoji after its measured width. Connection status overlays continue to use text.

Splash artwork is capped to a centered 232 dp portrait canvas width (approximately 96 dp visible icon), with an 80 percent viewport safety limit on small screens. The original aspect ratio, wording and repeated icon animation are retained.
