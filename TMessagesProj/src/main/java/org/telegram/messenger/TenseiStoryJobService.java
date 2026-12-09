package org.telegram.messenger;

import android.app.job.JobParameters;
import android.app.job.JobService;
import java.util.HashSet;

/** Android owns job persistence; importing/enabling Python again is not required. */
public final class TenseiStoryJobService extends JobService {
    private final HashSet<Integer> running = new HashSet<>();
    @Override public boolean onStartJob(JobParameters params) {
        ApplicationLoader.postInitApplication();
        int id = params.getExtras().getInt("queue_id", 0);
        if (id == 0) return false;
        running.add(id);
        if (TenseiStoryScheduler.isBusy()) {
            // Retry through Android instead of starting fifteen conversions at once.
            AndroidUtilities.runOnUIThread(() -> {
                if (running.remove(id)) jobFinished(params, true);
            }, 1);
            return true;
        }
        TenseiStoryScheduler.start(id, () -> {
            if (running.remove(id)) jobFinished(params, false);
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        int id = params.getExtras().getInt("queue_id", 0);
        running.remove(id);
        if (!TenseiStoryScheduler.isRunning(id)) return true;
        TenseiStoryScheduler.stop(id);
        return false; // An interrupted publication needs review, never blind retry.
    }
}
