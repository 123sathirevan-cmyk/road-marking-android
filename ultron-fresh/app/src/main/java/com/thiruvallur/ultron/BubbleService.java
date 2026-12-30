package com.thiruvallur.ultron;
import android.app.*; import android.content.Intent; import android.graphics.PixelFormat;
import android.os.*; import android.view.*; import android.widget.Toast;
public class BubbleService extends Service {
    private WindowManager wm; private OrbView orb; private WindowManager.LayoutParams lp;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();
        NotificationChannel ch=new NotificationChannel("ultron","Ultron",NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        Notification n=new Notification.Builder(this,"ultron").setContentTitle("Ultron ready")
            .setContentText("Bubble tap panni pesunga Jack").setSmallIcon(android.R.drawable.ic_btn_speak_now).build();
        startForeground(1,n);
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        orb=new OrbView(this); orb.setBackgroundColor(0xCC04121E);
        int size=150;
        lp=new WindowManager.LayoutParams(size,size,
            Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.START; lp.x=20; lp.y=300;
        orb.setOnTouchListener(new View.OnTouchListener(){
            float dx,dy; int sx,sy; long down;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getAction()){
                    case MotionEvent.ACTION_DOWN: dx=e.getRawX();dy=e.getRawY();sx=lp.x;sy=lp.y;down=System.currentTimeMillis();return true;
                    case MotionEvent.ACTION_MOVE: lp.x=sx+(int)(e.getRawX()-dx);lp.y=sy+(int)(e.getRawY()-dy);wm.updateViewLayout(orb,lp);return true;
                    case MotionEvent.ACTION_UP:
                        long dt=System.currentTimeMillis()-down;
                        if(Math.abs(e.getRawX()-dx)<12&&Math.abs(e.getRawY()-dy)<12){
                            if(dt>600){Toast.makeText(BubbleService.this,"Bubble OFF",Toast.LENGTH_SHORT).show();stopSelf();}
                            else{Intent i=new Intent(BubbleService.this,MainActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);i.putExtra("listen",true);startActivity(i);}
                        } return true;
                } return false;
            }});
        wm.addView(orb,lp);
    }
    public void onDestroy(){ if(orb!=null)wm.removeView(orb); super.onDestroy(); }
}
