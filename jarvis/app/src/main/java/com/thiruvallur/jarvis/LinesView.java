package com.thiruvallur.jarvis;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.Random;

/**
 * Animated flying-lines background (like the reference reel): glowing streaks
 * stream across the screen. Calm/slow when idle, faster+brighter green/cyan
 * while listening, cyan/blue pulse while speaking. Pauses when detached.
 */
public class LinesView extends View {
    private static final int COUNT = 46;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random(7);
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] len = new float[COUNT];
    private final float[] speed = new float[COUNT];
    private final float[] drift = new float[COUNT];
    private int state = OrbView.STATE_IDLE;
    private float phase = 0f;
    private boolean running = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            step();
            invalidate();
            if (running) handler.postDelayed(this, 33);
        }
    };

    public LinesView(Context context) {
        super(context);
        setBackgroundColor(Color.parseColor("#04121F"));
        for (int i = 0; i < COUNT; i++) {
            x[i] = random.nextFloat();
            y[i] = random.nextFloat();
            len[i] = 0.10f + random.nextFloat() * 0.34f;
            speed[i] = 0.35f + random.nextFloat() * 0.9f;
            drift[i] = (random.nextFloat() - 0.5f) * 0.25f;
        }
    }

    public void setState(int newState) {
        state = newState;
        invalidate();
    }

    public void setRunning(boolean run) {
        if (run && !running) {
            running = true;
            handler.post(ticker);
        } else if (!run) {
            running = false;
            handler.removeCallbacks(ticker);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setRunning(true);
    }

    @Override protected void onDetachedFromWindow() {
        setRunning(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        setRunning(visibility == VISIBLE);
    }

    private float speedFactor() {
        if (state == OrbView.STATE_LISTENING) return 4.2f;
        if (state == OrbView.STATE_SPEAKING) return 3.4f + 1.1f * (float) Math.sin(phase * 2);
        return 1.1f;
    }

    private void step() {
        phase += 0.08f;
        float f = speedFactor() * 0.006f;
        for (int i = 0; i < COUNT; i++) {
            x[i] += speed[i] * f;
            y[i] += drift[i] * f;
            if (x[i] - len[i] > 1.05f) {
                x[i] = -0.05f;
                y[i] = random.nextFloat();
            }
            if (y[i] < -0.05f) y[i] = 1.05f;
            if (y[i] > 1.05f) y[i] = -0.05f;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        // deep gradient-ish wash: darker edges via translucent bands
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#04121F"));
        canvas.drawRect(0, 0, w, h, paint);

        int baseAlpha = state == OrbView.STATE_IDLE ? 70
                : state == OrbView.STATE_LISTENING ? 130 : 120;
        String[] colors;
        if (state == OrbView.STATE_LISTENING) {
            colors = new String[]{"#3DFF88", "#00E5FF", "#7DF9FF"};
        } else if (state == OrbView.STATE_SPEAKING) {
            colors = new String[]{"#00D4FF", "#4D7CFF", "#BFF3FF"};
        } else {
            colors = new String[]{"#00A8CC", "#35E0FF", "#7DF9FF"};
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < COUNT; i++) {
            float sx = x[i] * w;
            float sy = y[i] * h;
            float ex = sx - len[i] * w;
            float ey = sy - drift[i] * len[i] * h * 0.6f;
            float centerFade = 1f;
            float yFrac = h == 0 ? 0 : sy / h;
            if (yFrac > 0.30f && yFrac < 0.92f) centerFade = 0.35f;
            float pulse = centerFade * (state == OrbView.STATE_SPEAKING
                    ? 0.75f + 0.25f * (float) Math.sin(phase * 3 + i)
                    : 1f);
            // glow pass
            paint.setColor(Color.parseColor(colors[i % colors.length]));
            paint.setAlpha((int) (baseAlpha * 0.35f * pulse));
            paint.setStrokeWidth(6f);
            canvas.drawLine(ex, ey, sx, sy, paint);
            // bright core, fading tail simulated with shorter segment
            paint.setAlpha((int) (baseAlpha * pulse));
            paint.setStrokeWidth(2f);
            canvas.drawLine(ex + (sx - ex) * 0.45f, ey + (sy - ey) * 0.45f, sx, sy, paint);
            // head dot
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(sx, sy, 2.5f, paint);
            paint.setStyle(Paint.Style.STROKE);
        }
    }
}
