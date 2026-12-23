package org.telegram.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import android.widget.Toast;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

final class PrimeSlipPrinter {
  private static final AtomicBoolean busy = new AtomicBoolean();
  private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
  private static final String PREFIX = "data:image/png;base64,";

  private static void info(Activity activity, String text) {
    activity.runOnUiThread(() -> Toast.makeText(activity.getApplicationContext(), text, Toast.LENGTH_LONG).show());
  }

  static void show(Activity activity, String data) {
    if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
    try {
      if (busy.get()) { info(activity, "A delivery slip is already printing."); return; }
      if (data == null || data.length() > 4100000) throw new IllegalArgumentException();
      String image = new JSONObject(data).getString("image");
      if (!image.startsWith(PREFIX) || image.length() > 4000000) throw new IllegalArgumentException();
      if (Build.VERSION.SDK_INT >= 31 &&
          activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
        activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 25107);
        info(activity, "Allow Nearby devices, then tap Print via Bluetooth again.");
        return;
      }
      BluetoothManager manager = activity.getSystemService(BluetoothManager.class);
      BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
      if (adapter == null) { info(activity, "Bluetooth is unavailable."); return; }
      ArrayList<BluetoothDevice> devices = new ArrayList<>();
      if (adapter.isEnabled()) devices.addAll(adapter.getBondedDevices());
      AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
          .setTitle("Print Delivery Slip · 58 mm")
          .setNegativeButton("Cancel", null)
          .setNeutralButton("Bluetooth Settings", (d, which) -> {
            try { activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
            catch (Exception e) { info(activity, "Open Bluetooth in Android Settings."); }
          });
      if (devices.isEmpty()) {
        dialog.setMessage("Turn on Bluetooth and pair your Classic ESC/POS printer in Android Settings.");
      } else {
        String[] names = new String[devices.size()];
        for (int i=0; i<names.length; i++) {
          BluetoothDevice device = devices.get(i);
          String name = device.getName();
          names[i] = (name == null ? "Paired Device" : name) + "\n" + device.getAddress();
        }
        dialog.setSingleChoiceItems(names, -1, null);
        dialog.setPositiveButton("Print", (d, which) -> {
          int selected = ((AlertDialog)d).getListView().getCheckedItemPosition();
          if (selected < 0) { info(activity, "Choose a paired printer first."); return; }
          send(activity, devices.get(selected), image);
        });
      }
      AlertDialog picker = dialog.show();
      if (!devices.isEmpty()) {
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        picker.getListView().setOnItemClickListener((parent,view,index,id) ->
          picker.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true));
      }
    } catch (Exception error) {
      info(activity, "Could not open printing. Check Nearby devices access and regenerate the slip.");
    }
  }

  private static void send(Activity activity, BluetoothDevice device, String image) {
    if (!busy.compareAndSet(false,true)) return;
    info(activity,"Connecting to printer…");
    new Thread(() -> {
      Bitmap bitmap = null;
      try {
        if (device.getBondState() != BluetoothDevice.BOND_BONDED) throw new IllegalStateException();
        byte[] png = Base64.decode(image.substring(PREFIX.length()), Base64.DEFAULT);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(png,0,png.length,bounds);
        if (bounds.outWidth != 392 || bounds.outHeight < 1 || bounds.outHeight > 15000) throw new IllegalArgumentException();
        bitmap = BitmapFactory.decodeByteArray(png,0,png.length);
        if (bitmap == null) throw new IllegalArgumentException();
        BluetoothSocket socket = device.createRfcommSocketToServiceRecord(SPP);
        Bitmap printable = bitmap;
        PrimeSlipPrintJob.run(new PrimeSlipPrintJob.Connection() {
          public void connect() throws Exception { socket.connect(); }
          public OutputStream output() throws Exception { return socket.getOutputStream(); }
          public void close() throws java.io.IOException { socket.close(); }
        }, stream -> writeSlip(stream, printable), 12000, 60000);
        info(activity,"Slip sent to printer.");
      } catch(SocketTimeoutException timeout) {
        info(activity,"Printer timed out. Check for a partial slip before retrying.");
      } catch(Exception error) {
        info(activity,"Could not finish printing. Check the printer and paper before retrying.");
      } finally {
        if(bitmap != null) bitmap.recycle();
        busy.set(false);
      }
    }, "onegram-slip-print").start();
  }
  static byte[] raster(Bitmap bitmap, int top, int rows) {
    byte[] data = new byte[49 * rows];
    for (int y=0; y<rows; y++) for (int x=0; x<392; x++) {
      int color = bitmap.getPixel(x,top+y);
      int gray = (((color >> 16)&255)*299 + ((color >> 8)&255)*587 + (color&255)*114)/1000;
      if (gray<160 && (color>>>24)>127) data[y*49+x/8] |= (byte)(0x80 >> (x%8));
    }
    return data;
  }

  private static void writeSlip(OutputStream stream, Bitmap bitmap) throws Exception {
    stream.write(new byte[]{0x1b,0x40});
    for (int top=0; top<bitmap.getHeight(); top+=64) {
      int rows = Math.min(64, bitmap.getHeight()-top);
      stream.write(new byte[]{0x1d,0x76,0x30,0,49,0,(byte)rows,0});
      stream.write(raster(bitmap, top, rows));
      stream.flush();
      Thread.sleep(20);
    }
    stream.write(new byte[]{0x1b,0x4a,24});
    stream.flush();
  }

}
