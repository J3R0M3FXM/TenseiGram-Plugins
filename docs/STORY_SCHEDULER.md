# Local Story Scheduler (Prototype)

The public Story Scheduler listing by @Hikerys is at https://t.me/exteraPluginsSup/1189. Its attachment source was not available through the public page or the local phone files. This implementation is our own code, not a reviewed port of that attachment.

Import `examples/pluginlab_story_scheduler.plugin` (an identical `.py` copy is supplied on the phone) into the matching Plugin Lab APK. Enable the engine and plugin. Prepare one plain photo or video and tap the final publish button, then Schedule Publication. Date/time and a final confirmation precede any job creation. Post Now retains the usual flow; Cancel leaves the editor open.

First version supports a single plain photo/video up to 30 MiB per file, captions/entities, trim/crop, selected profile/channel, album assignments, story lifetime, pinning, screenshots and privacy rules. Music, stickers, drawings, filters, collages, bots, reposts and multiple stories are rejected for scheduling. Normal immediate publication remains available.

The private durable queue is limited to three entries and 96 MiB across accounts. Enqueue reserves at least 256 MiB of free storage; temporary upload/conversion output uses Telegram's existing cache separately. Queue copies are removed on confirmed success or explicit Remove, never gallery originals. Failed/paused entries remain within the same queue limits for review/removal. A queue entry with interrupted/uncertain upload is never blindly retried. Check published stories before scheduling again. Pending entries more than 24 hours late pause rather than unexpectedly publish days later.

Jobs use Android JobScheduler with persistence across reboot and network constraints. Pending authorized schedules do not depend on a live Python engine. Android Doze, quotas, OEM battery restrictions and force-stop can delay or block work. Exact-time execution is not promised. Disabling the plugin prevents new scheduling; it does not cancel previously confirmed posts. Use Scheduled Stories in the drawer/plugin settings to remove those.

Switching between accounts that remain signed in does not reassign or cancel schedules. The job continues to use its original signed-in account. If that account is signed out when the job starts or reaches the send step, the job pauses for review. Logging back into the same Telegram user before the scheduled job starts leaves that user's pending schedule valid. Previously paused/review entries do not auto-resume. To cancel intentionally, use Remove in Scheduled Stories.

Each entry is tied to the Telegram user ID, including checks before upload and at the actual story-send step, so an account slot cannot publish another user's queue after logout. A stable Telegram stories.sendStory random_id is stored with the entry. Android process death after upload starts leaves the entry for review. Job cancellation tries to stop any active upload, but cannot undo a story already accepted remotely.

Validation: executable Java queue policy tests check storage, times, account ownership and refusal to retry uncertain states. Existing plugin/edit-history tests remain required. Hosted Android compilation and APK verification do not prove device background posting; that requires an explicit user-scheduled test. No test story is published by development scripts.

References: https://developer.android.com/reference/android/app/job/JobInfo.Builder and https://core.telegram.org/method/stories.sendStory.

Phone acceptance sequence:

1. Update Plugin Lab in place. Enable the engine and import/enable the scheduler.
2. Allow unrestricted battery use/background data for the app. Keep the device online; do not Force Stop it.
3. Schedule a small plain photo at least five minutes ahead. Verify its displayed date/time and selected profile/privacy before confirming.
4. Press Home and turn the screen off. Check actual publication time from another Telegram session if available.
5. Repeat with a second explicitly scheduled test after reboot, then with network temporarily unavailable. Record delays and queue status.
6. Cancel a pending test through Scheduled Stories and verify it does not publish. Confirm no repeated post after reopening.
7. A blocked/interrupted upload is not a successful timing test. Review the queue and published stories before scheduling again.

These are user-operated tests; development automation never publishes a story.


Prompt repair: the scheduling choice is now offered before media preparation. Previously, normal story preparation could create an empty drawing file and cause the plain-media check to reject the story. Live drawing/blur changes are still rejected so the queue cannot silently lose edits. The date/time dialogs share the story recorder's application-window type, each successor survives its predecessor's dismissal, and duplicate taps are guarded. Post Now still runs normal media preparation. Invalid times offer an explicit Choose Another Time action; unsupported media offers Back to Story.

A host test executes the actual recorder upload method with Android fakes and the actual prompt-flow helper to cover unedited/edited paint state, prompt transitions, cancellation, repeated taps, window type and Post Now preparation. Real picker visibility requires device retesting.
