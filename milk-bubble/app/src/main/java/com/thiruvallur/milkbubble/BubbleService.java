package com.thiruvallur.milkbubble;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
public class BubbleService extends Service {
    private WindowManager wm; private BubbleView bubble;
    private WindowManager.LayoutParams lp;
    public static volatile boolean running = false;
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundWithNotification();
        if (bubble == null) showBubble();
        running = true;
        return START_STICKY;
    }
    private void startForegroundWithNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("milk", "Milk Bubble", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent pi = PendingIntent.getActivity(this, 0,
            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "milk")
            .setContentTitle("Milk Bubble ON")
            .setContentText("Tap bubble -> milk open aagum / குமிழியைத் தட்டுங்க")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pi).build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }
    private void showBubble() {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = new BubbleView(this);
        int size = (int)(64 * getResources().getDisplayMetrics().density);
        lp = new WindowManager.LayoutParams(size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START; lp.x = 24; lp.y = 320;
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY; int startX, startY; long downT; boolean moved;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); downY = e.getRawY();
                        startX = lp.x; startY = lp.y; downT = System.currentTimeMillis(); moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int)(e.getRawX() - downX), dy = (int)(e.getRawY() - downY);
                        if (Math.abs(dx) > 18 || Math.abs(dy) > 18) moved = true;
                        if (moved) { lp.x = startX + dx; lp.y = startY + dy; wm.updateViewLayout(bubble, lp); }
                        return true;
                    case MotionEvent.ACTION_UP:
                        long dt = System.currentTimeMillis() - downT;
                        if (!moved && dt >= 900) { // long press = close
                            Toast.makeText(BubbleService.this, "Milk Bubble OFF", Toast.LENGTH_SHORT).show();
                            stopSelf();
                        } else if (!moved) { // tap = open milk
                            Intent pi = new Intent(BubbleService.this, PanelActivity.class);
                            pi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(pi);
                        }
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, lp);
    }
    @Override public void onDestroy() {
        running = false;
        if (bubble != null && wm != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} }
        bubble = null;
        super.onDestroy();
    }
}
