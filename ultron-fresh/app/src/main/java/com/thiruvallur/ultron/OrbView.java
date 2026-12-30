package com.thiruvallur.ultron;
import android.content.Context; import android.graphics.*; import android.view.View;
import java.util.Random;
public class OrbView extends View {
    public int state=0; //0 idle 1 listening 2 speaking
    private float rot=0; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public OrbView(Context c){super(c);}
    public void setState(int s){state=s;invalidate();}
    protected void onDraw(Canvas cv){
        int w=getWidth(),h=getHeight(); float cx=w/2f,cy=h/2f,r=Math.min(w,h)/2f-4;
        // Round orb only: dark filled circle, transparent outside (no square box)
        p.setStyle(Paint.Style.FILL); p.setColor(0xE604121E); p.setAlpha(235);
        cv.drawCircle(cx,cy,r,p);
        p.setStyle(Paint.Style.STROKE); p.setColor(0xFF164E63); p.setAlpha(255); p.setStrokeWidth(2);
        cv.drawCircle(cx,cy,r-1,p);
        rot+= state==0?0.4f:1.6f;
        int col = state==1?0xFF34F5C5:0xFF22D3EE;
        p.setStyle(Paint.Style.STROKE);
        for(int i=0;i<3;i++){
            p.setColor(col); p.setAlpha(230-i*55); p.setStrokeWidth(5-i);
            float rr=r-i*r*0.22f; RectF rc=new RectF(cx-rr,cy-rr,cx+rr,cy+rr);
            cv.drawArc(rc,rot*(i%2==0?1:-1)+i*70,250,false,p);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(state==1?0xFF34F5C5:0xFF67E8F9); p.setAlpha(255);
        float pulse = state==0?0.16f:0.16f+0.04f*(float)Math.sin(System.currentTimeMillis()/160.0);
        cv.drawCircle(cx,cy,r*pulse,p);
        if(state!=0) postInvalidateDelayed(50);
    }
}
class LinesView extends View {
    public int state=0; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x=new float[36],y=new float[36],len=new float[36],sp=new float[36];
    private final int[] col=new int[36];
    public LinesView(Context c){super(c); Random r=new Random(7);
        for(int i=0;i<36;i++){x[i]=r.nextFloat();y[i]=r.nextFloat();len[i]=40+r.nextFloat()*110;
            sp[i]=0.6f+r.nextFloat()*1.6f; col[i]=r.nextBoolean()?0xFF22D3EE:0xFF34F5C5;}}
    public void setState(int s){state=s;invalidate();}
    protected void onDraw(Canvas cv){
        int w=getWidth(),h=getHeight(); if(w==0)return;
        float speed = state==0?0.5f:(state==1?2.2f:1.6f);
        p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<36;i++){
            x[i]+=sp[i]*speed/w*3f; if(x[i]>1.15f){x[i]=-0.15f;}
            float yy=y[i]*h; float alpha=1f;
            if(yy>h*0.32f&&yy<h*0.72f) alpha=0.35f; // fade behind text
            p.setColor(col[i]); p.setAlpha((int)(90*alpha)); p.setStrokeWidth(3);
            cv.drawLine(x[i]*w,yy,x[i]*w+len[i],yy,p);
        }
        postInvalidateDelayed(50);
    }
}
