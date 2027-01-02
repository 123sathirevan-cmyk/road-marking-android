package com.thiruvallur.milkassistant;

import android.app.*;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Floating bubble. Tap = small panel in place. Long-press = OFF. STOP button always there. */
public class BubbleService extends Service {
    WindowManager wm; View bubble; WindowManager.LayoutParams params;
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("bubble", "Milk bubble",
                NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "bubble") : new Notification.Builder(this);
        Notification n = b.setContentTitle("Milk Assistant")
            .setContentText("Bubble ON — tap the bubble and speak")
            .setSmallIcon(R.drawable.ic_stat_mic).build();
        startForeground(1, n);
        if (bubble == null) showBubble();
        return START_STICKY;
    }

    void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        OrbView orb = new OrbView(this);
        root.addView(orb, new LinearLayout.LayoutParams(180, 180));
        Button stop = new Button(this);
        stop.setText("STOP");
        stop.setTextSize(13);
        stop.setTextColor(0xFFFFFFFF);
        stop.setBackgroundColor(0xFFC62828);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Agent.stop();
                Toast.makeText(BubbleService.this, "நிறுத்திட்டேன் Jack", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(stop, new LinearLayout.LayoutParams(170, 90));
        bubble = root;
        int type = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(200, 300, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 20; params.y = 300;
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
                        if (Math.abs(dx) > 18 || Math.abs(dy) > 18) moved[0] = true;
                        params.x = downXY[0] + dx; params.y = downXY[1] + dy;
                        wm.updateViewLayout(bubble, params);
                        return true;
                    case MotionEvent.ACTION_UP:
                        long dt = System.currentTimeMillis() - downTime[0];
                        if (!moved[0] && dt > 900) { stopSelf(); }
                        else if (!moved[0]) {
                            Intent i = new Intent(BubbleService.this, PanelActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        }
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, params);
    }

    @Override public void onDestroy() {
        if (bubble != null && wm != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} }
        bubble = null;
        super.onDestroy();
    }
}
