package org.telegram.messenger;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;

/** A process ending is not evidence of a crash: reboots, swipes and OS kills preserve choices. */
public final class OneGramEngineRecovery {
    public static void begin(SharedPreferences preferences) {
        preferences.edit().putBoolean("engine_starting",true).putInt("engine_start_pid",Process.myPid())
                .putLong("engine_start_time",System.currentTimeMillis()).commit();
    }
    public static boolean previousStartupCrashed(SharedPreferences preferences) {
        if (!preferences.getBoolean("engine_starting",false) || Build.VERSION.SDK_INT<30) return false;
        try {
            int pid=preferences.getInt("engine_start_pid",0);
            long started=preferences.getLong("engine_start_time",0);
            if (pid==0 || started==0) return false;
            ActivityManager manager=(ActivityManager)ApplicationLoader.applicationContext.getSystemService(Context.ACTIVITY_SERVICE);
            for (ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(null,pid,1)) {
                if (exit.getTimestamp()<started || exit.getPid()!=pid) continue;
                return exit.getReason()==ApplicationExitInfo.REASON_CRASH || exit.getReason()==ApplicationExitInfo.REASON_CRASH_NATIVE;
            }
        } catch (Throwable ignore) { /* Unknown exit reason is not a crash. */ }
        return false;
    }
    private OneGramEngineRecovery() {}
}
