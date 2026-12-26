package com.hemanta.hmai;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;


import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HMBackendService extends Service {

    private static final String CHANNEL_ID = "hm_ai_backend";
    private static final int NOTIFICATION_ID = 7001;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "HM AI Background Service",
                    NotificationManager.IMPORTANCE_LOW
            );

            channel.setDescription("HM AI backend is running");

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("HM AI Active")
                    .setContentText("HM AI background backend is running")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setOngoing(true)
                    .build();
        }

        return new Notification.Builder(this)
                .setContentTitle("HM AI Active")
                .setContentText("HM AI backend is running")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification());

        executor.execute(() -> {
            try {
                String apiKey = HMKeyStore.get(this);

                if (apiKey == null || apiKey.trim().isEmpty()) {
                    stopSelf(startId);
                    return;
                }

                if (!Python.isStarted()) {
                    Python.start(new AndroidPlatform(this));
                }

                Python python = Python.getInstance();

                File dataDirectory = new File(
                        getFilesDir(),
                        "hm_ai_data"
                );

                HMDeviceBridge deviceBridge = new HMDeviceBridge(this);

                python.getModule("hm_backend").callAttr(
                        "start_server",
                        apiKey,
                        dataDirectory.getAbsolutePath(),
                        deviceBridge
                );

                android.util.Log.i(
                        "HMBackendService",
                        "HM AI Python backend started"
                );

            } catch (Exception e) {
                android.util.Log.e(
                        "HMBackendService",
                        "Backend startup failed",
                        e
                );
                stopSelf(startId);
            }
        });

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        executor.shutdownNow();

        try {
            if (Python.isStarted()) {
                Python.getInstance()
                    .getModule("hm_backend")
                    .callAttr("stop_server");
            }
        } catch (Exception e) {
            android.util.Log.e(
                "HMBackendService",
                "Backend shutdown warning",
                e
            );
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
