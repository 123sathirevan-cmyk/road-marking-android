package com.thiruvallur.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class BubbleService extends Service implements JarvisCore.Listener {
    private WindowManager windowManager;
    private OrbView bubble;
    private WindowManager.LayoutParams params;
    private static BubbleService instance;
    private static boolean activityForeground = false;
    private JarvisCore core;

    public static void setActivityForeground(boolean foreground) {
        activityForeground = foreground;
    }

    /** Activity in front: pause background wake listening. */
    public static void pauseWake() {
        BubbleService svc = instance;
        if (svc != null && svc.core != null) svc.core.pauseListening();
    }

    /** Activity backgrounded: resume wake-word listening if enabled. */
    public static void resumeWake() {
        BubbleService svc = instance;
        if (svc != null) svc.maybeStartWake();
    }

    /** Wake toggle changed in app settings. */
    public static void applyWakeSetting() {
        BubbleService svc = instance;
        if (svc == null || svc.core == null) return;
        if (svc.core.wakeEnabled()) {
            svc.maybeStartWake();
        } else {
            svc.core.stopWake();
        }
    }

    private void maybeStartWake() {
        if (core == null || activityForeground || !core.wakeEnabled()) return;
        core.resumeListening();
        core.startWakeMode();
    }

    // JarvisCore.Listener (background: orb pulse + short toast for replies)
    @Override public void onStatus(String text) { }
    @Override public void onHeard(String text) { }
    @Override public void onReply(String text) {
        if (bubble != null) {
            bubble.post(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
        }
    }
    @Override public void onVoiceChanged(String label, boolean hasTamilVoice) { }
    @Override public void onOrbState(int state) {
        if (bubble != null) bubble.post(() -> bubble.setOrbState(state));
    }
    @Override public void onNeedPermissions() {
        if (bubble != null) {
            bubble.post(() -> Toast.makeText(this,
                    "Mic permission தேவை Jack. Bubble தட்டி app-ல Allow குடுங்க.",
                    Toast.LENGTH_LONG).show());
        }
    }
    @Override public void onBubbleOnRequest() { }
    @Override public void onBubbleOffRequest() { stopSelf(); }

    /** MainActivity reports listening/speaking so the bubble orb pulses. */
    public static void setOrbState(int state) {
        BubbleService svc = instance;
        if (svc != null && svc.bubble != null) {
            svc.bubble.post(() -> svc.bubble.setOrbState(state));
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        instance = this;
        startAsForeground();
        if (bubble == null) {
            showBubble();
        }
        if (core == null) {
            core = new JarvisCore(this, this);
        }
        maybeStartWake();
        return START_STICKY;
    }

    private void startAsForeground() {
        String channelId = "jarvis_bubble";
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    channelId, "Jarvis Bubble", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Milk Jarvis floating bubble");
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(
                this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, channelId)
                : new Notification.Builder(this);
        Notification notification = builder
                .setContentTitle("Milk Jarvis ready")
                .setContentText("'Jarvis' / 'Milk' சொல்லுங்க, அல்லது bubble தட்டுங்க Jack")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(pending)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(101, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                                | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(101, notification);
            }
        } catch (Exception e) {
            try {
                startForeground(101, notification);
            } catch (Exception ignored) {
            }
        }
    }

    private void showBubble() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) {
            stopSelf();
            return;
        }
        bubble = new OrbView(this);
        bubble.setContentDescription("Jarvis orb. Tap to talk, long press to close.");

        int size = (int) (72 * getResources().getDisplayMetrics().density);
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(
                size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 24;
        params.y = 320;

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float touchX;
            private float touchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = startX + (int) (event.getRawX() - touchX);
                        params.y = startY + (int) (event.getRawY() - touchY);
                        try {
                            windowManager.updateViewLayout(bubble, params);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dx = event.getRawX() - touchX;
                        float dy = event.getRawY() - touchY;
                        long held = System.currentTimeMillis() - downTime;
                        if (Math.abs(dx) < 18 && Math.abs(dy) < 18) {
                            if (held > 700) {
                                Toast.makeText(BubbleService.this,
                                        "Jarvis bubble OFF", Toast.LENGTH_SHORT).show();
                                stopSelf();
                            } else {
                                Intent i = new Intent(BubbleService.this, MainActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                i.putExtra(MainActivity.EXTRA_AUTOSTART_VOICE, true);
                                startActivity(i);
                            }
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        try {
            windowManager.addView(bubble, params);
        } catch (Exception e) {
            Toast.makeText(this, "Bubble permission தேவை Jack",
                    Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        if (core != null) {
            core.shutdown();
            core = null;
        }
        if (bubble != null && windowManager != null) {
            try {
                windowManager.removeView(bubble);
            } catch (Exception ignored) {
            }
            bubble = null;
        }
        super.onDestroy();
    }
}
