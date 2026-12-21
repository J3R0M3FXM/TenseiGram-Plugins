package org.telegram.ui;

import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SlipPrintTests {
  private static class Transport implements PrimeSlipPrintJob.Connection {
    final CountDownLatch closed = new CountDownLatch(1);
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int attempts;
    public void connect() throws Exception { attempts++; }
    public OutputStream output() { return bytes; }
    public void close() { closed.countDown(); }
  }

  @Test public void successfulJobConnectsOnceAndCloses() throws Exception {
    Transport transport = new Transport();
    PrimeSlipPrintJob.run(transport, stream -> stream.write(new byte[]{27,64,29,118}), 1000, 1000);
    assertEquals(1, transport.attempts);
    assertArrayEquals(new byte[]{27,64,29,118}, transport.bytes.toByteArray());
    assertEquals(0, transport.closed.getCount());
  }

  @Test public void connectTimeoutClosesTransportAndDoesNotSend() throws Exception {
    Transport transport = new Transport() {
      public void connect() throws Exception {
        attempts++;
        assertTrue("Watchdog must unblock connect", closed.await(2, TimeUnit.SECONDS));
        throw new IOException("Closed while connecting");
      }
    };
    try {
      PrimeSlipPrintJob.run(transport, stream -> fail("A timed-out connection cannot print"), 50, 1000);
      fail("Expected connection timeout");
    } catch (SocketTimeoutException expected) {}
    assertEquals(1, transport.attempts);
    assertEquals(0, transport.bytes.size());
  }

  @Test public void stalledTransferClosesTransportWithoutRepeatingPartialSlip() throws Exception {
    Transport transport = new Transport();
    try {
      PrimeSlipPrintJob.run(transport, stream -> {
        stream.write(27);
        assertTrue("Watchdog must unblock a stalled transfer", transport.closed.await(2, TimeUnit.SECONDS));
        throw new IOException("Closed after partial write");
      }, 1000, 50);
      fail("Expected transfer timeout");
    } catch (SocketTimeoutException expected) {}
    assertEquals(1, transport.attempts);
    assertArrayEquals(new byte[]{27}, transport.bytes.toByteArray());
  }

  @Test public void rasterUses49BytesPerRowAndPreservesEdgePixels() {
    Bitmap bitmap = Bitmap.createBitmap(392, 2, Bitmap.Config.ARGB_8888);
    bitmap.eraseColor(Color.WHITE);
    bitmap.setPixel(0, 0, Color.BLACK);
    bitmap.setPixel(391, 0, Color.BLACK);
    bitmap.setPixel(8, 1, Color.BLACK);
    bitmap.setPixel(16, 1, Color.TRANSPARENT);
    byte[] data = PrimeSlipPrinter.raster(bitmap, 0, 2);
    assertEquals(98, data.length);
    assertEquals(128, data[0] & 255);
    assertEquals(1, data[48] & 255);
    assertEquals(128, data[50] & 255);
    assertEquals(0, data[51]);
    bitmap.recycle();
  }
}
