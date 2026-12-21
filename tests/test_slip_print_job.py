from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class SlipPrintJobTests(unittest.TestCase):
    def test_real_transport_deadlines_cleanup_and_no_automatic_duplicate(self):
        source = ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/PrimeSlipPrintJob.java'
        harness = '''package org.telegram.ui;
import java.io.*;
import java.net.SocketTimeoutException;
import java.util.concurrent.*;
public class SlipPrintJobTestHarness {
static void check(boolean value) { if (!value) throw new AssertionError(); }
static class Transport implements PrimeSlipPrintJob.Connection {
  CountDownLatch closed = new CountDownLatch(1);
  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
  int attempts;
  public void connect() throws Exception { attempts++; }
  public OutputStream output() { return bytes; }
  public void close() { closed.countDown(); }
}
public static void main(String[] args) throws Exception {
  Transport good = new Transport();
  PrimeSlipPrintJob.run(good, out -> out.write(new byte[]{27,64}), 1000, 1000);
  check(good.attempts == 1 && good.bytes.size() == 2 && good.closed.getCount() == 0);
  Transport blocked = new Transport() {
    public void connect() throws Exception {
      attempts++;
      check(closed.await(2, TimeUnit.SECONDS));
      throw new IOException("closed during connect");
    }
  };
  try { PrimeSlipPrintJob.run(blocked, out -> { throw new AssertionError("cannot print"); }, 50, 1000); throw new AssertionError(); }
  catch (SocketTimeoutException expected) {}
  check(blocked.attempts == 1 && blocked.bytes.size() == 0);
  Transport partial = new Transport();
  try { PrimeSlipPrintJob.run(partial, out -> {
      out.write(27); check(partial.closed.await(2, TimeUnit.SECONDS)); throw new IOException("partial write");
    }, 1000, 50); throw new AssertionError(); }
  catch (SocketTimeoutException expected) {}
  check(partial.attempts == 1 && partial.bytes.size() == 1);
  Transport failed = new Transport();
  try { PrimeSlipPrintJob.run(failed, out -> { out.write(7); throw new IOException("disconnect"); }, 1000, 1000); throw new AssertionError(); }
  catch (IOException expected) { check(!(expected instanceof SocketTimeoutException)); }
  check(failed.attempts == 1 && failed.bytes.size() == 1 && failed.closed.getCount() == 0);
}
}'''
        with tempfile.TemporaryDirectory(prefix='onegram-slip-') as folder:
            java = Path(folder) / 'SlipPrintJobTestHarness.java'
            java.write_text(harness)
            subprocess.run(['javac', '-d', folder, str(source), str(java)], check=True, capture_output=True)
            subprocess.run(['java', '-cp', folder, 'org.telegram.ui.SlipPrintJobTestHarness'], check=True, capture_output=True, timeout=10)
