package org.telegram.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.OutputStream;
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
          .setTitle("Print delivery slip · 50 × 80 mm")
          .setNegativeButton("Cancel", null)
          .setNeutralButton("Bluetooth settings", (d, which) -> {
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
          names[i] = (name == null ? "Paired device" : name) + "\n" + device.getAddress();
        }
        SharedPreferences options = activity.getSharedPreferences("prime_slip_print", Activity.MODE_PRIVATE);
        LinearLayout settings = new LinearLayout(activity);
        settings.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        settings.setPadding(pad, 0, pad, 0);
        CheckBox slow = new CheckBox(activity);
        slow.setText("Slower Bluetooth transfer (about 10 s)");
        slow.setChecked(options.getBoolean("slow", true));
        settings.addView(slow);
        CheckBox dark = new CheckBox(activity);
        dark.setText("Darker text and logos");
        dark.setChecked(options.getBoolean("dark", true));
        settings.addView(dark);
        dialog.setView(settings);
        dialog.setSingleChoiceItems(names, -1, null);
        dialog.setPositiveButton("Print", (d, which) -> {
          int selected = ((AlertDialog)d).getListView().getCheckedItemPosition();
          if (selected < 0) { info(activity, "Choose a paired printer first."); return; }
          options.edit().putBoolean("slow", slow.isChecked()).putBoolean("dark", dark.isChecked()).apply();
          send(activity, devices.get(selected), image, slow.isChecked(), dark.isChecked());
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

  private static void send(Activity activity, BluetoothDevice device, String image, boolean slow, boolean dark) {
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
        if (bounds.outWidth != 409 || bounds.outHeight != 655) throw new IllegalArgumentException();
        bitmap = BitmapFactory.decodeByteArray(png,0,png.length);
        if (bitmap == null) throw new IllegalArgumentException();
        try (BluetoothSocket socket = device.createRfcommSocketToServiceRecord(SPP)) {
          socket.connect();
          OutputStream stream = socket.getOutputStream();
          // Keep print geometry fixed. Only the gray edge pixels change with contrast.
          final int threshold = dark ? 192 : 160;
          stream.write(new byte[]{0x1b,0x40});
          // Limit each ESC/POS band to 784 data bytes for small Bluetooth buffers.
          for (int top=0;top<bitmap.getHeight();top += 16) {
            int rows = Math.min(16, bitmap.getHeight()-top);
            stream.write(new byte[]{0x1d,0x76,0x30,0,49,0,(byte)rows,0});
            byte[] raster = new byte[49*rows];
            for(int y=0;y<rows;y++) for(int x=0;x<392;x++) {
              int color = bitmap.getPixel(x+8,top+y);
              int gray = (((color >> 16)&255)*299 + ((color >> 8)&255)*587 + (color&255)*114)/1000;
              if (gray<threshold && (color>>>24)>127) raster[y*49+x/8] |= (byte)(0x80 >> (x%8));
            }
            stream.write(raster);
            stream.flush();
            Thread.sleep(slow ? 180 : 100);
          }
          // Closing immediately after flush can discard the last queued bands.
          // Keep the link open without advancing past the 655-row label.
          Thread.sleep(slow ? 2500 : 1200);
        }
        info(activity,"Slip sent to printer.");
      } catch(Exception error) {
        info(activity,"Could not finish printing. Check the printer and paper before retrying.");
      } finally {
        if(bitmap != null) bitmap.recycle();
        busy.set(false);
      }
    }, "onegram-slip-print").start();
  }
}
