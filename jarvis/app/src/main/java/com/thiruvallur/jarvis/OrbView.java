package com.thiruvallur.jarvis;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/** Glowing Jarvis orb logo: concentric cyan rings + center dot. No mic glyph. */
public class OrbView extends View {
    public static final int STATE_IDLE = 0;
    public static final int STATE_LISTENING = 1;
    public static final int STATE_SPEAKING = 2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int state = STATE_IDLE;
    private float phase = 0f;
    private boolean animating = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            phase += state == STATE_SPEAKING ? 0.16f : 0.09f;
            if (phase > Math.PI * 2) phase -= (float) (Math.PI * 2);
            invalidate();
            if (animating) handler.postDelayed(this, 50);
        }
    };

    public OrbView(Context context) {
        super(context);
        setContentDescription("Milk Jarvis orb");
    }

    public void setOrbState(int newState) {
        state = newState;
        boolean shouldAnimate = state != STATE_IDLE;
        if (shouldAnimate && !animating) {
            animating = true;
            handler.post(ticker);
        } else if (!shouldAnimate) {
            animating = false;
            handler.removeCallbacks(ticker);
            phase = 0f;
        }
        invalidate();
    }

    public int getOrbState() {
        return state;
    }

    @Override
    protected void onDetachedFromWindow() {
        animating = false;
        handler.removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float maxR = Math.min(cx, cy) - 4f;
        if (maxR <= 0) return;

        float pulse = state == STATE_IDLE ? 0f
                : (float) Math.sin(phase) * (state == STATE_SPEAKING ? 0.06f : 0.045f);
        float base = maxR * (0.94f + pulse);

        // soft outer glow disc
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#06283D"));
        canvas.drawCircle(cx, cy, base, paint);

        // concentric rings, outer to inner
        float[] ringFrac = {0.98f, 0.78f, 0.58f, 0.40f};
        float[] ringWidth = {0.055f, 0.035f, 0.045f, 0.03f};
        String[] ringColor = {"#00D4FF", "#35E0FF", "#7DF9FF", "#BFF3FF"};
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < ringFrac.length; i++) {
            float r = base * ringFrac[i];
            int alpha = 255;
            if (state != STATE_IDLE) {
                // travelling brightness around the rings while active
                double wave = Math.sin(phase - i * 0.9);
                alpha = (int) (170 + 85 * wave);
            }
            paint.setColor(Color.parseColor(ringColor[i]));
            paint.setAlpha(alpha);
            paint.setStrokeWidth(Math.max(2f, base * ringWidth[i]));
            if (i == 1 || i == 3) {
                // dashed-arc look: draw two arcs with gaps, rotating when active
                float start = state == STATE_IDLE ? -60f
                        : (float) Math.toDegrees(phase) * (i == 1 ? 1f : -1.4f);
                canvas.drawArc(cx - r, cy - r, cx + r, cy + r, start, 240f, false, paint);
                canvas.drawArc(cx - r, cy - r, cx + r, cy + r, start + 270f, 60f, false, paint);
            } else {
                canvas.drawCircle(cx, cy, r, paint);
            }
        }

        // center dot, brighter/bigger when listening or speaking
        float dotR = base * (state == STATE_IDLE ? 0.13f : 0.16f + 0.03f * (float) Math.sin(phase));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor(state == STATE_LISTENING ? "#3DFF88" : "#E8FBFF"));
        paint.setAlpha(255);
        canvas.drawCircle(cx, cy, dotR, paint);
        paint.setColor(Color.parseColor("#00D4FF"));
        paint.setAlpha(90);
        canvas.drawCircle(cx, cy, dotR * 1.9f, paint);
    }
}
