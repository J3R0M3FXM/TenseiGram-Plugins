package org.telegram.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import org.telegram.ui.LaunchActivity;

/**
 * Explicit opt-in foreground service for devices that stop Telegram's normal
 * background work too aggressively. It restores the existing native push listener for active accounts
 * without marking the UI as foreground or opening a second client session.
 */
public class TenseiKeepAliveService extends Service {
    private static final String CHANNEL_ID = "tensei_keep_alive";
    private static final int NOTIFICATION_ID = 9017;
    private final android.os.Handler monitor = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable listen = new Runnable() {
        @Override public void run() {
            if (!TenseiConfig.foregroundKeepAlive) { stopSelf(); return; }
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                if (!UserConfig.getInstance(account).isClientActivated()) continue;
                org.telegram.tgnet.ConnectionsManager connection = org.telegram.tgnet.ConnectionsManager.getInstance(account);
                connection.setPushConnectionEnabled(true);
                connection.resumeNetworkMaybe();
            }
            monitor.postDelayed(this, 30000);
        }
    };

    public static void start(Context context) {
        if (context == null) {
            return;
        }
        try {
            Intent intent = new Intent(context, TenseiKeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable error) {
            FileLog.e(error);
        }
    }

    public static void stop(Context context) {
        if (context != null) {
            try {
                context.stopService(new Intent(context, TenseiKeepAliveService.class));
            } catch (Throwable error) {
                FileLog.e(error);
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ApplicationLoader.postInitApplication();
        createChannel();
        Intent launch = new Intent(this, LaunchActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 9017, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_tensei_wifi)
                .setContentTitle("OneGram background protection")
                .setContentText("Foreground keep-alive is enabled")
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setShowWhen(false)
                .setOnlyAlertOnce(true);
        startForeground(NOTIFICATION_ID, builder.build());
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null && manager.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Background protection", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps opted-in OneGram background work eligible to run.");
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        monitor.removeCallbacks(listen);
        monitor.post(listen);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        monitor.removeCallbacks(listen);
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (!UserConfig.getInstance(account).isClientActivated()) continue;
            org.telegram.tgnet.ConnectionsManager connection = org.telegram.tgnet.ConnectionsManager.getInstance(account);
            connection.setPushConnectionEnabled(connection.isPushConnectionEnabled());
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
