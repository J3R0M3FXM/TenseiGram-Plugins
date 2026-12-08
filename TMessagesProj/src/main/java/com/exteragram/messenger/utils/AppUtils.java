package com.exteragram.messenger.utils;

import org.telegram.messenger.FileLog;

/** SDK logging bridge for this independent host. */
public final class AppUtils {
    public static void log(Throwable error) { FileLog.e(error); }
    public static void log(String message) { FileLog.d(message); }
    public static void log(String message, Throwable error) { FileLog.e(message, error); }
}
