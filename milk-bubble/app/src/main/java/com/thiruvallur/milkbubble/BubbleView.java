package com.thiruvallur.milkbubble;
import android.content.Context;
import android.graphics.*;
import android.view.View;
public class BubbleView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    public BubbleView(Context c) { super(c); setBackgroundColor(Color.TRANSPARENT); }
    @Override protected void onDraw(Canvas cv) {
        float cx = getWidth()/2f, cy = getHeight()/2f, r = Math.min(cx, cy) - 4;
        // glow rings
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3);
        p.setColor(Color.argb(120, 64, 224, 255)); cv.drawCircle(cx, cy, r, p);
        p.setColor(Color.argb(70, 64, 224, 255)); cv.drawCircle(cx, cy, r*0.78f, p);
        // core
        p.setStyle(Paint.Style.FILL); p.setColor(Color.rgb(10, 40, 60));
        cv.drawCircle(cx, cy, r*0.62f, p);
        p.setColor(Color.rgb(120, 240, 255)); cv.drawCircle(cx, cy, r*0.22f, p);
        // M letter
        p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(r*0.55f); p.setTypeface(Typeface.DEFAULT_BOLD);
        cv.drawText("M", cx, cy + r*0.62f, p);
    }
}
