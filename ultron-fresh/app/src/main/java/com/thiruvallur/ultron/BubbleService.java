package com.thiruvallur.ultron;
import android.app.*; import android.content.*; import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat; import android.os.*; import android.provider.Settings;
import android.view.*; import android.widget.Toast;
public class BubbleService extends Service {
    private WindowManager wm; private OrbView orb; private WindowManager.LayoutParams lp;
    public static volatile boolean running=false;
    public IBinder onBind(Intent i){return null;}
    void saveError(String e){getSharedPreferences("u",0).edit().putString("bubbleError",e).apply();}
    public void onCreate(){
        super.onCreate();
        try{
            NotificationChannel ch=new NotificationChannel("ultron","Ultron",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
            Intent open=new Intent(this,MainActivity.class);open.putExtra("listen",true);
            PendingIntent pi=PendingIntent.getActivity(this,0,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"ultron").setContentTitle("Ultron ready")
                .setContentText("Bubble tap panni pesunga Jack")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).build();
            if(Build.VERSION.SDK_INT>=34)
                startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1,n);
            if(!Settings.canDrawOverlays(this)){saveError("Overlay permission illa");stopSelf();return;}
            wm=(WindowManager)getSystemService(WINDOW_SERVICE);
            orb=new OrbView(this); orb.setBackgroundColor(0xCC04121E);
            int size=(int)(72*getResources().getDisplayMetrics().density); // 72dp, clear-a theriyum
            lp=new WindowManager.LayoutParams(size,size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP|Gravity.START; lp.x=24; lp.y=320;
            final float tapSlop=28*getResources().getDisplayMetrics().density;
            orb.setOnTouchListener(new View.OnTouchListener(){
                float dx,dy; int sx,sy; long down;
                public boolean onTouch(View v,MotionEvent e){
                    switch(e.getAction()){
                        case MotionEvent.ACTION_DOWN: dx=e.getRawX();dy=e.getRawY();sx=lp.x;sy=lp.y;down=System.currentTimeMillis();return true;
                        case MotionEvent.ACTION_MOVE:
                            if(Math.abs(e.getRawX()-dx)>tapSlop||Math.abs(e.getRawY()-dy)>tapSlop){
                                lp.x=sx+(int)(e.getRawX()-dx);lp.y=sy+(int)(e.getRawY()-dy);
                                try{wm.updateViewLayout(orb,lp);}catch(Exception ignored){}}
                            return true;
                        case MotionEvent.ACTION_UP:
                            long dt=System.currentTimeMillis()-down;
                            if(Math.abs(e.getRawX()-dx)<tapSlop&&Math.abs(e.getRawY()-dy)<tapSlop){
                                if(dt>700){Toast.makeText(BubbleService.this,"Bubble OFF",Toast.LENGTH_SHORT).show();stopSelf();}
                                else{Intent i=new Intent(BubbleService.this,MainActivity.class);
                                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                    i.putExtra("listen",true);startActivity(i);}
                            } return true;
                    } return false;
                }});
            wm.addView(orb,lp);
            running=true; saveError("");
        }catch(Exception e){saveError(e.getClass().getSimpleName()+": "+e.getMessage());running=false;stopSelf();}
    }
    public int onStartCommand(Intent i,int flags,int startId){return START_STICKY;}
    public void onTaskRemoved(Intent root){
        // app swipe-close pannalum bubble thirumba varum
        try{Intent i=new Intent(this,BubbleService.class);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
        catch(Exception ignored){}
        super.onTaskRemoved(root);
    }
    public void onDestroy(){running=false;
        if(orb!=null&&wm!=null){try{wm.removeView(orb);}catch(Exception ignored){}}
        super.onDestroy();}
}
