package com.hemanta.hmai;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import android.graphics.Typeface;

public class HMFloatingService extends Service {

    public static final String ACTION_UPDATE = "com.hemanta.hmai.FLOAT_UPDATE";
    public static final String EXTRA_PACKAGE = "active_package";

    private static final String CHANNEL = "hm_floating_avatar";
    private WindowManager windowManager;
    private TextView bubble;
    private WindowManager.LayoutParams params;
    private String currentPackage = "";

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(7002, buildNotification());
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL, "HM Floating Avatar",
                NotificationManager.IMPORTANCE_LOW
            );
            getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL)
            : new Notification.Builder(this);

        return builder
            .setContentTitle("HM AI Floating Avatar")
            .setContentText("App switching assistant is active")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_UPDATE.equals(intent.getAction())) {
            String pkg = intent.getStringExtra(EXTRA_PACKAGE);
            if (pkg != null) {
                currentPackage = pkg;
                updateBubble();
            }
        }
        return START_STICKY;
    }

    private boolean shouldShow() {
        if (currentPackage.isEmpty()) return false;
        if (currentPackage.equals(getPackageName())) return false;

        if (currentPackage.equals("com.android.systemui")
                || currentPackage.equals("com.android.settings")
                || currentPackage.equals("com.google.android.permissioncontroller")
                || currentPackage.equals("com.android.permissioncontroller")) {
            return false;
        }

        return true;
    }

    private void updateBubble() {
        if (!Settings.canDrawOverlays(this) || !shouldShow()) {
            removeBubble();
        } else {
            showBubble();
        }
    }

    private void showBubble() {
        if (bubble != null) return;

        bubble = new TextView(this);
        bubble.setText("HM");
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(17);
        bubble.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bubble.setGravity(Gravity.CENTER);

        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(Color.rgb(35, 105, 220));
        shape.setStroke(dp(2), Color.WHITE);
        bubble.setBackground(shape);
        bubble.setElevation(dp(8));

        int type = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
            dp(58), dp(58), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.START;
        params.x = dp(12);
        params.y = dp(180);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View view, android.view.MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        startX = params.x;
                        startY = params.y;
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;

                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) {
                            moved = true;
                        }

                        params.x = startX + (int) dx;
                        params.y = startY + (int) dy;

                        try {
                            windowManager.updateViewLayout(bubble, params);
                        } catch (Exception ignored) {}
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved) openHM();
                        return true;
                }
                return false;
            }
        });

        try {
            windowManager.addView(bubble, params);
        } catch (Exception e) {
            bubble = null;
            android.util.Log.e("HMFloating", "Bubble display failed", e);
        }
    }

    private void openHM() {
        Intent launch = new Intent(this, MainActivity.class);
        launch.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
        );
        startActivity(launch);
    }

    private void removeBubble() {
        if (bubble != null) {
            try {
                windowManager.removeView(bubble);
            } catch (Exception ignored) {}
            bubble = null;
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onDestroy() {
        removeBubble();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
