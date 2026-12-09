package org.telegram.messenger;

import java.io.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded-memory transfer. Only the document created by this operation is cleaned up. */
public final class OneGramExportIO {
    public interface Target {
        OutputStream create(String mime, String name) throws Exception;
        void removeIncomplete() throws Exception;
    }
    public static String safeName(String raw, String fallback) {
        String name = raw == null ? "" : raw.replaceAll("[\\p{Cntrl}/\\\\]", "_").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = fallback;
        if (name.length() > 180) {
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 20 ? name.substring(dot) : "";
            name = name.substring(0, 180 - extension.length()) + extension;
        }
        return name;
    }
    public static void copy(File source, long expected, String mime, String name,
                            Target target, BooleanSupplier cancelled) throws Exception {
        boolean complete = false;
        try {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            if (!source.isFile() || expected <= 0 || source.length() != expected) throw new IOException("Source unavailable");
            try (InputStream input = new FileInputStream(source); OutputStream output = target.create(mime, name)) {
                if (output == null) throw new IOException("Destination unavailable");
                byte[] buffer = new byte[65536];
                long total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (cancelled.getAsBoolean()) throw new CancellationException();
                    if (read > expected - total) throw new IOException("Source changed");
                    output.write(buffer, 0, read);
                    total += read;
                }
                if (cancelled.getAsBoolean()) throw new CancellationException();
                if (total != expected || source.length() != expected) throw new IOException("Source changed");
                output.flush();
            }
            complete = true;
        } finally {
            if (!complete) target.removeIncomplete();
        }
    }
}
