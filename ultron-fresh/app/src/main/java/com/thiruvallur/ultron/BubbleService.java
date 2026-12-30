package com.thiruvallur.ultron;
import android.app.*; import android.content.*; import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat; import android.os.*; import android.provider.Settings;
import android.speech.*; import android.speech.tts.*; import android.view.*; import android.widget.Toast;
import java.util.*;
// Bubble + wake word. Wake flow: hear "Ultron" -> speak "சொல்லுங்க Jack" ->
// open MainActivity listening once (same stable command path) -> back to wake listening.
// No continuous command loop here; that caused regressions in the old app.
public class BubbleService extends Service {
    private WindowManager wm; private OrbView orb; private WindowManager.LayoutParams lp;
    public static volatile boolean running=false;
    public static volatile boolean activityForeground=false;
    public static volatile boolean activityListening=false;
    private SpeechRecognizer rec; private TextToSpeech tts; private boolean ttsReady=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean wakeListening=false, waking=false;
    private long backoffMs=800;
    private Runnable restartWake;
    public IBinder onBind(Intent i){return null;}
    void saveError(String e){getSharedPreferences("u",0).edit().putString("bubbleError",e).apply();}
    boolean wakeOn(){return getSharedPreferences("u",0).getBoolean("wakeOn",true);}

    public void onCreate(){
        super.onCreate();
        try{
            NotificationChannel ch=new NotificationChannel("ultron","Ultron",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
            Intent open=new Intent(this,MainActivity.class);open.putExtra("listen",true);
            PendingIntent pi=PendingIntent.getActivity(this,0,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"ultron").setContentTitle("Ultron ready")
                .setContentText("Ultron-னு கூப்பிடுங்க Jack, அல்லது bubble tap பண்ணுங்க")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).build();
            if(Build.VERSION.SDK_INT>=34)
                startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    |ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(1,n);
            if(!Settings.canDrawOverlays(this)){saveError("Overlay permission illa");stopSelf();return;}
            wm=(WindowManager)getSystemService(WINDOW_SERVICE);
            orb=new OrbView(this); orb.setBackgroundColor(0xCC04121E);
            int size=(int)(72*getResources().getDisplayMetrics().density);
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
                                else openListen(null);
                            } return true;
                    } return false;
                }});
            wm.addView(orb,lp);
            running=true; saveError("");
            initTts();
            scheduleWake(1200);
        }catch(Exception e){saveError(e.getClass().getSimpleName()+": "+e.getMessage());running=false;stopSelf();}
    }
    public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null&&"WAKE_OFF".equals(i.getAction()))stopWake();
        else if(i!=null&&"WAKE_ON".equals(i.getAction()))scheduleWake(600);
        return START_STICKY;
    }
    void openListen(String command){
        stopWake();
        Intent i=new Intent(this,MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(command!=null&&!command.trim().isEmpty())i.putExtra("command",command);
        else i.putExtra("listen",true);
        try{startActivity(i);}catch(Exception e){saveError("open: "+e.getMessage());}
        // activity foreground pauses wake; this timer resumes if activity never came front
        scheduleWake(20000);
    }
    // ---- wake word listening (service only, bubble ON + toggle ON) ----
    void initTts(){
        tts=new TextToSpeech(this,st->{
            if(st!=TextToSpeech.SUCCESS)return;
            ttsReady=true;tts.setLanguage(new Locale("ta","IN"));
            tts.setPitch(1.05f);tts.setSpeechRate(0.95f);
            String saved=getSharedPreferences("u",0).getString("voice","");
            if(tts.getVoices()!=null)for(Voice v:tts.getVoices())
                if(v.getName().equals(saved))tts.setVoice(v);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String id){}
                public void onDone(String id){if(waking){waking=false;openListen(null);}}
                public void onError(String id){if(waking){waking=false;openListen(null);}}});
        });
    }
    void scheduleWake(long delay){
        if(restartWake!=null)handler.removeCallbacks(restartWake);
        restartWake=this::startWake;
        handler.postDelayed(restartWake,delay);
    }
    void startWake(){
        if(!running||!wakeOn()||waking)return;
        if(activityForeground||activityListening){scheduleWake(1500);return;} // MainActivity owns mic
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){scheduleWake(5000);return;}
        if(!SpeechRecognizer.isRecognitionAvailable(this))return;
        try{
            if(rec!=null)rec.destroy();
            rec=SpeechRecognizer.createSpeechRecognizer(this);
            rec.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle p){wakeListening=true;if(orb!=null)orb.setState(1);}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float r){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onError(int e){
                    wakeListening=false;if(orb!=null)orb.setState(0);
                    if(waking)return;
                    backoffMs=Math.min(5000,backoffMs*2);
                    scheduleWake(backoffMs);
                }
                public void onResults(Bundle r){
                    wakeListening=false;if(orb!=null)orb.setState(0);
                    ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(m!=null)for(String alt:m)if(checkWake(alt))return;
                    backoffMs=800;scheduleWake(500);
                }
                public void onPartialResults(Bundle r){
                    ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(m==null)return;
                    for(String alt:m){
                        // only wake on partial when a full command follows, else wait for final
                        String rest=Commands.stripWake(alt);
                        if(Commands.containsWake(alt)&&!rest.isEmpty()
                                &&!Commands.route(rest).equals("unknown")){checkWake(alt);return;}
                    }
                }
                public void onEvent(int t,Bundle p){}
            });
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ta-IN");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
            rec.startListening(i);
        }catch(Exception e){scheduleWake(3000);}
    }
    boolean checkWake(String heard){
        if(waking||!Commands.containsWake(heard))return false;
        String rest=Commands.stripWake(heard);
        stopWake();
        if(!rest.isEmpty()&&!Commands.route(rest).equals("unknown")){
            openListen(rest); // "Ultron call Santhanam anna" together
            return true;
        }
        waking=true;
        if(orb!=null)orb.setState(2);
        if(ttsReady)tts.speak("சொல்லுங்க Jack",TextToSpeech.QUEUE_FLUSH,null,"wake1");
        else{waking=false;openListen(null);}
        // safety: if TTS callback never comes, open anyway
        handler.postDelayed(()->{if(waking){waking=false;openListen(null);}},3500);
        return true;
    }
    void stopWake(){
        wakeListening=false;
        if(restartWake!=null)handler.removeCallbacks(restartWake);
        if(rec!=null){try{rec.cancel();}catch(Exception ignored){}}
        if(orb!=null)orb.setState(0);
    }
    public void onTaskRemoved(Intent root){
        try{Intent i=new Intent(this,BubbleService.class);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
        catch(Exception ignored){}
        super.onTaskRemoved(root);
    }
    public void onDestroy(){running=false;stopWake();
        if(rec!=null)rec.destroy();
        if(tts!=null)tts.shutdown();
        if(orb!=null&&wm!=null){try{wm.removeView(orb);}catch(Exception ignored){}}
        super.onDestroy();}
}
