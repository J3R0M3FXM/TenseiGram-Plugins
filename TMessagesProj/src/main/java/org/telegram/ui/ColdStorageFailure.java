package org.telegram.ui;

// Only exception types and trusted code locations. Never copy exception messages,
// media URLs, file references, account IDs, document names, or RPC payloads.
final class ColdStorageFailure {
    private ColdStorageFailure() {}

    static String describe(Exception error) {
        String code = "MEDIA_PLAYBACK_FAILED";
        if (error instanceof androidx.media3.common.PlaybackException) {
            code = ColdStorageStream.safeCode(
                    ((androidx.media3.common.PlaybackException) error).getErrorCodeName());
        }
        StringBuilder details = new StringBuilder(code);
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < 8; depth++, cause = cause.getCause()) {
            if (cause instanceof ColdStorageStream.Failure) {
                return ((ColdStorageStream.Failure) cause).code;
            }
            if (cause == error && cause.getCause() != null) continue;
            String type = cause.getClass().getSimpleName();
            if (type.matches("[A-Za-z][A-Za-z0-9]{0,79}")) details.append('\n').append(type);
            int count = 0;
            for (StackTraceElement frame : cause.getStackTrace()) {
                String owner = frame.getClassName();
                if (!owner.startsWith("androidx.media3.")
                        && !owner.startsWith("org.telegram.ui.ColdStorage")
                        && !owner.equals("org.telegram.ui.Components.VideoPlayer")
                        && !owner.equals("org.telegram.ui.Components.PlaybackGain")) continue;
                String method = frame.getMethodName();
                if (!owner.matches("[A-Za-z0-9_.$]{1,180}")
                        || !method.matches("[A-Za-z0-9_$<>]{1,100}")) continue;
                details.append('\n').append(owner.substring(owner.lastIndexOf('.') + 1))
                        .append('.').append(method).append(':').append(frame.getLineNumber());
                if (++count == 3) break;
            }
        }
        return details.toString();
    }
}
