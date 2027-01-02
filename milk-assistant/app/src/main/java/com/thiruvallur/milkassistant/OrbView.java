package com.thiruvallur.milkassistant;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** Glowing orb with subtle flying lines while listening (Jack liked this). */
public class OrbView extends View {
    boolean listening = false;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float[] lx = new float[42], ly = new float[42], ls = new float[42];
    final Random rnd = new Random(7);
    float pulse = 0;

    public OrbView(Context c) {
        super(c);
        for (int i = 0; i < lx.length; i++) { lx[i] = rnd.nextFloat(); ly[i] = rnd.nextFloat(); ls[i] = 0.004f + rnd.nextFloat() * 0.012f; }
    }
    public void setListening(boolean on) { listening = on; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        // flying lines (subtle, behind orb)
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < lx.length; i++) {
            if (listening) { lx[i] += ls[i]; if (lx[i] > 1.1f) { lx[i] = -0.1f; ly[i] = rnd.nextFloat(); } }
            float x = lx[i] * w, y = ly[i] * h, len = w * 0.06f;
            p.setColor(listening ? 0x55F7C948 : 0x22F7C948);
            p.setStrokeWidth(3f);
            canvas.drawLine(x, y, x + len, y - len * 0.25f, p);
        }
        float cx = w / 2f, cy = h / 2f;
        pulse += 0.06f;
        float base = Math.min(w, h) * 0.30f;
        float r = base * (listening ? (1f + 0.07f * (float) Math.sin(pulse)) : 1f);
        // glow rings
        for (int i = 3; i >= 1; i--) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(listening ? 0x66F7C948 : 0x33F7C948);
            canvas.drawCircle(cx, cy, r + i * r * 0.16f, p);
        }
        // orb body (3D-ish radial gradient)
        RadialGradient g = new RadialGradient(cx - r * 0.35f, cy - r * 0.35f, r * 1.5f,
            new int[]{0xFFFFE082, 0xFFF7C948, 0xFF8A6508}, null, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL); p.setShader(g);
        canvas.drawCircle(cx, cy, r, p);
        p.setShader(null);
        // mic mark
        p.setColor(0xFF14161C);
        float mw = r * 0.34f, mh = r * 0.62f;
        canvas.drawRoundRect(new RectF(cx - mw / 2, cy - mh / 2 - r * 0.08f, cx + mw / 2, cy + mh / 2 - r * 0.08f),
            mw / 2, mw / 2, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.09f);
        canvas.drawArc(new RectF(cx - r * 0.34f, cy - r * 0.30f, cx + r * 0.34f, cy + r * 0.38f), 0, 180, false, p);
        canvas.drawLine(cx, cy + r * 0.38f, cx, cy + r * 0.55f, p);
        if (listening) postInvalidateDelayed(50);
    }
}
