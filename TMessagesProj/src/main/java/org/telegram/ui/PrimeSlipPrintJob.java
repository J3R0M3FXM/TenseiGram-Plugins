package org.telegram.ui;

import java.io.Closeable;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** One attempt only: closing the transport interrupts a stalled connect or write. */
final class PrimeSlipPrintJob {
  interface Connection extends Closeable {
    void connect() throws Exception;
    OutputStream output() throws Exception;
  }
  interface Content {
    void write(OutputStream stream) throws Exception;
  }

  static void run(Connection connection, Content content, long connectMs, long transferMs) throws Exception {
    if (connectMs <= 0 || transferMs <= 0) throw new IllegalArgumentException();
    AtomicBoolean timedOut = new AtomicBoolean();
    ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(task -> {
      Thread thread = new Thread(task, "onegram-slip-timeout");
      thread.setDaemon(true);
      return thread;
    });
    Runnable abort = () -> {
      timedOut.set(true);
      try { connection.close(); } catch (Exception ignored) {}
    };
    ScheduledFuture<?> deadline = watchdog.schedule(abort, connectMs, TimeUnit.MILLISECONDS);
    try {
      connection.connect();
      deadline.cancel(false);
      if (timedOut.get()) throw new SocketTimeoutException("Printer connection timed out");
      deadline = watchdog.schedule(abort, transferMs, TimeUnit.MILLISECONDS);
      content.write(connection.output());
      if (timedOut.get()) throw new SocketTimeoutException("Printer transfer timed out");
    } catch (Exception error) {
      if (timedOut.get()) {
        SocketTimeoutException timeout = new SocketTimeoutException("Printer did not respond");
        timeout.initCause(error);
        throw timeout;
      }
      throw error;
    } finally {
      deadline.cancel(false);
      watchdog.shutdownNow();
      try { connection.close(); } catch (Exception ignored) {}
    }
  }
}
