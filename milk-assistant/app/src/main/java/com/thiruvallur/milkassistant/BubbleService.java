package com.thiruvallur.milkassistant;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;

/** Floating bubble. Tap = small panel in place. Long-press = OFF. STOP button always there.
 *  Never fails silently: every failure path toasts the reason in Tamil. */
public class BubbleService extends Service {
    static volatile boolean running = false;
    WindowManager wm; View bubble; WindowManager.LayoutParams params;
    @Override public IBinder onBind(Intent i) { return null; }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel("bubble", "Milk bubble",
                    NotificationManager.IMPORTANCE_LOW));
            }
            PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "bubble") : new Notification.Builder(this);
            Notification n = b.setContentTitle("Milk Assistant")
                .setContentText("Bubble ON — tap the bubble and speak")
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentIntent(open).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Jack, Bubble start ஆகல: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Jack, Bubble-க்கு \"display over other apps\" Allow வேணும். "
                + "App-ல் Bubble ON அழுத்தி Allow கொடுங்க.", Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (bubble == null) showBubble();
        running = bubble != null;
        return START_STICKY;
    }

    void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        OrbView orb = new OrbView(this);
        root.addView(orb, new LinearLayout.LayoutParams(dp(76), dp(76)));
        Button stop = new Button(this);
        stop.setText("STOP");
        stop.setTextSize(12);
        stop.setTextColor(0xFFFFFFFF);
        stop.setBackgroundColor(0xFFC62828);
        stop.setPadding(0, 0, 0, 0);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Agent.stop();
                Toast.makeText(BubbleService.this, "நிறுத்திட்டேன் Jack", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(stop, new LinearLayout.LayoutParams(dp(68), dp(36)));
        bubble = root;
        int type = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(dp(84), dp(118), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        params.x = Math.max(0, dm.widthPixels - dp(96));
        params.y = dp(160);
        final int[] downXY = new int[2]; final float[] downTouch = new float[2];
        final long[] downTime = new long[1]; final boolean[] moved = new boolean[1];
        orb.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downXY[0] = params.x; downXY[1] = params.y;
                        downTouch[0] = e.getRawX(); downTouch[1] = e.getRawY();
                        downTime[0] = System.currentTimeMillis(); moved[0] = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downTouch[0]);
                        int dy = (int) (e.getRawY() - downTouch[1]);
                        if (Math.abs(dx) > dp(10) || Math.abs(dy) > dp(10)) moved[0] = true;
                        DisplayMetrics m = getResources().getDisplayMetrics();
                        params.x = BubbleLogic.clamp(downXY[0] + dx, m.widthPixels, params.width);
                        params.y = BubbleLogic.clamp(downXY[1] + dy, m.heightPixels, params.height);
                        try { wm.updateViewLayout(bubble, params); } catch (Exception ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        long dt = System.currentTimeMillis() - downTime[0];
                        if (!moved[0] && dt > 900) {
                            Toast.makeText(BubbleService.this, "Bubble OFF Jack", Toast.LENGTH_SHORT).show();
                            stopSelf();
                        } else if (!moved[0]) {
                            Intent i = new Intent(BubbleService.this, PanelActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        }
                        return true;
                }
                return false;
            }
        });
        try {
            wm.addView(bubble, params);
            Toast.makeText(this, "Bubble ON Jack — home screen-ல் orb தெரியும்", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            bubble = null; running = false;
            Toast.makeText(this, "Jack, Bubble காட்ட முடியல: " + e.getMessage()
                + ". \"Display over other apps\" Allow இருக்கான்னு பாருங்க.", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    @Override public void onDestroy() {
        running = false;
        if (bubble != null && wm != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} }
        bubble = null;
        super.onDestroy();
    }
}
