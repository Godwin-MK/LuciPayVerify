package com.lucicorp.payverify.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.lucicorp.payverify.R;
import com.lucicorp.payverify.sync.SyncManager;

/**
 * Keeps the app process alive so payment SMS handling is reliable across Doze.
 * The actual SMS reception happens in the manifest-registered SmsReceiver.
 */
public class SmsMonitorService extends Service {

    private static final String CHANNEL_ID = "sms_monitor";
    private static final int NOTIFICATION_ID = 1;

    public static void start(Context context) {
        Intent intent = new Intent(context, SmsMonitorService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
        SyncManager.get(this).start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SyncManager.get(this).trigger();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        SyncManager.get(this).stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Payment SMS monitor", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Keeps payment SMS reading active");
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("LuciPay Verify")
                .setContentText("Monitoring payment messages")
                .setOngoing(true)
                .build();
    }
}
