# Local Story Scheduler (Prototype)

The public Story Scheduler listing by @Hikerys is at https://t.me/exteraPluginsSup/1189. Its attachment source was not available through the public page or the local phone files. This implementation is our own code, not a reviewed port of that attachment.

Import `examples/pluginlab_story_scheduler.plugin` (an identical `.py` copy is supplied on the phone) into the matching Plugin Lab APK. Enable the engine and plugin. Prepare one plain photo or video and tap the final publish button, then Schedule Publication. Date/time and a final confirmation precede any job creation. Post Now retains the usual flow; Cancel leaves the editor open.

First version supports a single plain photo/video up to 30 MiB per file, captions/entities, trim/crop, selected profile/channel, story lifetime, pinning, screenshots and privacy rules. Music, stickers, drawings, filters, collages, bots, reposts and multiple stories are rejected for scheduling. Normal immediate publication remains available.

The private durable queue is limited to three entries and 96 MiB across accounts. Enqueue reserves at least 256 MiB of free storage; temporary upload/conversion output uses Telegram's existing cache separately. Queue copies are removed on confirmed success or explicit Remove, never gallery originals. Failed/paused entries remain within the same queue limits for review/removal. A queue entry with interrupted/uncertain upload is never blindly retried. Check published stories before scheduling again. Pending entries more than 24 hours late pause rather than unexpectedly publish days later.

Jobs use Android JobScheduler with persistence across reboot and network constraints. Pending authorized schedules do not depend on a live Python engine. Android Doze, quotas, OEM battery restrictions and force-stop can delay or block work. Exact-time execution is not promised. Disabling the plugin prevents new scheduling; it does not cancel previously confirmed posts. Use Scheduled Stories in the drawer/plugin settings to remove those.

Each entry is tied to the Telegram user ID, including a second check immediately before upload, so an account slot cannot publish another user's queue after logout. A stable Telegram stories.sendStory random_id is stored with the entry. Android process death after upload starts leaves the entry for review. Job cancellation tries to stop any active upload, but cannot undo a story already accepted remotely.

Validation: executable Java queue policy tests check storage, times, account ownership and refusal to retry uncertain states. Existing plugin/edit-history tests remain required. Hosted Android compilation and APK verification do not prove device background posting; that requires an explicit user-scheduled test. No test story is published by development scripts.

References: https://developer.android.com/reference/android/app/job/JobInfo.Builder and https://core.telegram.org/method/stories.sendStory.
