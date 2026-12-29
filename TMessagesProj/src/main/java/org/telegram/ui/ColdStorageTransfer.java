package org.telegram.ui;

import java.io.*;

final class ColdStorageTransfer {
    volatile boolean paused, cancelled;
    synchronized void pause(boolean value) { paused=value; notifyAll(); }
    synchronized void cancel() { cancelled=true; paused=false; notifyAll(); }
    synchronized void check() throws IOException {
        while(paused && !cancelled) {
            try { wait(100); } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException(); }
        }
        if(cancelled)throw new InterruptedIOException("Transfer cancelled");
    }
    InputStream wrap(InputStream source) throws IOException {
        if(source==null)throw new IOException("Source unavailable");
        return new FilterInputStream(source) {
            @Override public int read() throws IOException { check(); return in.read(); }
            @Override public int read(byte[] b,int start,int count) throws IOException { check(); return in.read(b,start,count); }
        };
    }
}
