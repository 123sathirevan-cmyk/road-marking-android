package com.thiruvallur.ultron;
import android.app.*; import android.content.*; import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat; import android.media.*; import android.os.*; import android.provider.Settings;
import android.speech.*; import android.speech.tts.*; import android.view.*; import android.widget.Toast;
import java.util.*;
import com.k2fsa.sherpa.onnx.*;
// v10: offline keyword spotting (sherpa-onnx) on continuous AudioRecord.
// NO SpeechRecognizer for wake -> mic indicator stays steady, no on/off cycling.
// Recognizer only opens AFTER "Ultron" spotted, for the command.
// Bubble + wake word. Wake flow: hear "Ultron" (leading word only) -> speak "சொல்லு Jack" ->
// open MainActivity listening once (same stable command path) -> back to wake listening.
// No continuous command loop here; that caused regressions in the old app.
public class BubbleService extends Service {
    private WindowManager wm; private OrbView orb; private WindowManager.LayoutParams lp;
    public static volatile boolean running=false;
    public static volatile BubbleService instance=null;
    public static volatile boolean activityForeground=false;
    public static volatile boolean activityListening=false;
    private SpeechRecognizer rec; private TextToSpeech tts; private boolean ttsReady=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean wakeListening=false, waking=false, sessionActive=false, listenerSet=false;
    private int errorStreak=0;
    private Runnable restartWake, pendingWakeCheck;
    private String pendingWakeHeard="";
    private AudioManager audio; private boolean beepMuted=false;
    // VAD wake architecture (v7): AudioRecord captures CONTINUOUSLY (steady mic
    // indicator, no on/off cycling) and a low-CPU energy VAD watches for speech.
    // Only when speech energy is detected do we hand the mic to SpeechRecognizer
    // briefly to check for "Ultron" / a command. If AudioRecord fails, fall back
    // to the v6 recognizer-loop.
    private AudioRecord vadRec; private Thread vadThread;
    private volatile boolean vadRunning=false, vadFallback=false, checkingSpeech=false;
    private int checkRetry=0;
    private KeywordSpotter kws; private volatile boolean kwsFailed=false;
    private volatile int captureGen=0; // bumped on stop: stale KWS/VAD threads must not wake/fallback
    public static volatile String wakeMode="";
    void diag(String d){getSharedPreferences("u",0).edit().putString("kwsDiag",d).apply();}
    public IBinder onBind(Intent i){return null;}
    void saveError(String e){getSharedPreferences("u",0).edit().putString("bubbleError",e).apply();}
    boolean wakeOn(){return getSharedPreferences("u",0).getBoolean("wakeOn",true);}
    void status(String st){wakeMode=st;
        getSharedPreferences("u",0).edit().putString("wakeMode",st).apply();}
    // State machine (v8): app foreground -> wake fully paused, AudioRecord
    // released (v7 kept VAD holding mic, so speaking in app with bubble ON
    // failed). App background + bubble ON -> VAD wake active.
    public void onActivityForeground(){
        // SYNCHRONOUS mic release: MainActivity command listening starts
        // right after this call; async release raced it and broke commands
        // when bubble was ON. Command path has priority over wake, always.
        activityForeground=true;
        stopWake();status("Wake: paused (app open) ✓ mic released");
    }
    public void onActivityBackground(){
        activityForeground=false; activityListening=false;
        handler.post(()->{if(running&&wakeOn()){
            // Clear any stuck flags from foreground session, retry VAD fresh
            waking=false; sessionActive=false; checkingSpeech=false; vadFallback=false; kwsFailed=false;
            stopVadCapture();
            status("Wake: starting…");scheduleWake(400);startWatchdog();}});
    }
    // Watchdog: if wake should be listening but nothing is running (paused
    // flag stuck, VAD thread died, recognizer session never called back),
    // restart it. Runs while bubble ON.
    private Runnable watchdog; private long sessionStartMs=0;
    void startWatchdog(){
        if(watchdog!=null)handler.removeCallbacks(watchdog);
        watchdog=new Runnable(){public void run(){
            if(!running)return;
            if(wakeOn()&&!activityForeground&&!activityListening&&!waking){
                if(sessionActive&&System.currentTimeMillis()-sessionStartMs>20000){
                    sessionActive=false;checkingSpeech=false;
                    if(rec!=null){try{rec.cancel();}catch(Exception ignored){}}
                    status("Wake: session timeout, restart…");}
                if(!vadRunning&&!sessionActive)startWake();
            }
            handler.postDelayed(this,4000);
        }};
        handler.postDelayed(watchdog,4000);
    }

    public void onCreate(){
        super.onCreate();
        try{
            NotificationChannel ch=new NotificationChannel("ultron","Ultron",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
            Intent open=new Intent(this,MainActivity.class);open.putExtra("listen",true);
            PendingIntent pi=PendingIntent.getActivity(this,0,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"ultron").setContentTitle("Ultron ready")
                .setContentText("Ultron-னு கூப்பிடுங்க, அல்லது bubble tap பண்ணுங்க")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).build();
            if(Build.VERSION.SDK_INT>=34)
                startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    |ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(1,n);
            if(!Settings.canDrawOverlays(this)){saveError("Overlay permission illa");stopSelf();return;}
            wm=(WindowManager)getSystemService(WINDOW_SERVICE);
            orb=new OrbView(this); orb.setBackgroundColor(0x00000000); // transparent: round orb, no square box
            int size=(int)(60*getResources().getDisplayMetrics().density);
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
                                if(dt>700){getSharedPreferences("u",0).edit().putBoolean("bubbleOn",false).apply();Toast.makeText(BubbleService.this,"Bubble OFF",Toast.LENGTH_SHORT).show();stopSelf();}
                                else openListen(null);
                            } return true;
                    } return false;
                }});
            wm.addView(orb,lp);
            running=true; instance=this; saveError("");
            audio=(AudioManager)getSystemService(AUDIO_SERVICE);
            initTts();
            scheduleWake(1200); startWatchdog();
        }catch(Exception e){saveError(e.getClass().getSimpleName()+": "+e.getMessage());running=false;stopSelf();}
    }
    public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null&&"WAKE_OFF".equals(i.getAction())){stopWake();status("Wake: OFF");}
        else if(i!=null&&"WAKE_ON".equals(i.getAction()))scheduleWake(600);
        else if(i!=null&&"ACTIVITY_FG".equals(i.getAction()))onActivityForeground();
        else if(i!=null&&"ACTIVITY_BG".equals(i.getAction()))onActivityBackground();
        else if(i!=null&&"WAKE_TEST".equals(i.getAction())){
            // Clean wake restart + diagnostics for screenshot
            waking=false;sessionActive=false;checkingSpeech=false;vadFallback=false;kwsFailed=false;
            stopWake();
            diag("wake test: mic="+(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED?"✓":"✗")
                +" overlay="+(Settings.canDrawOverlays(this)?"✓":"✗")+" wakeOn="+wakeOn()+" fg="+activityForeground);
            status("Wake: test restart… (Ultron-னு கூப்பிடுங்க)");
            if(!activityForeground)scheduleWake(500); startWatchdog();}
        return START_STICKY;
    }
    void openListen(String command){
        stopWake(); unmuteBeep();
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
            tts.setPitch(1.15f);tts.setSpeechRate(0.92f); // soft female tone
            String saved=getSharedPreferences("u",0).getString("voice","");
            Voice best=null; int bestScore=Integer.MIN_VALUE;
            if(tts.getVoices()!=null)for(Voice v:tts.getVoices()){
                String lg=v.getLocale().getLanguage();
                if(!lg.equals("ta")&&!(lg.equals("en")&&"IN".equals(v.getLocale().getCountry())))continue;
                if(v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                if(v.getName().equals(saved)){best=v;break;} // picker choice, used everywhere
                int sc=Commands.voiceScore(v.getName())+v.getQuality()/20;
                if(sc>bestScore){bestScore=sc;best=v;}}
            if(best!=null){tts.setVoice(best);tts.setLanguage(best.getLocale());}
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
    // Recognizer beep comes on STREAM_MUSIC; mute only ~350ms around session
    // start, then restore. Never left muted: unmuteBeep() before any TTS.
    void muteBeep(){
        try{if(audio!=null&&!audio.isStreamMute(AudioManager.STREAM_MUSIC)){
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_MUTE,0);
            beepMuted=true;
            handler.postDelayed(this::unmuteBeep,350);}}catch(Exception ignored){}}
    void unmuteBeep(){
        if(!beepMuted)return; beepMuted=false;
        try{if(audio!=null)audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_UNMUTE,0);}catch(Exception ignored){}}
    void startWake(){
        if(!running||!wakeOn()||waking||sessionActive||vadRunning)return;
        if(activityForeground||activityListening){stopVadCapture();
            status("Wake: paused (app open) ✓");return;} // MainActivity owns mic; onActivityBackground resumes
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){scheduleWake(5000);return;}
        if(!kwsFailed&&startKws())return; // offline KWS: steady mic, no recognizer cycling
        if(!vadFallback&&startVad())return; // fallback continuous capture
        startRecognizerWake();
    }

    // Offline keyword spotter: AudioRecord PCM -> sherpa-onnx KWS ("Ultron").
    // Mic never cycles; recognizer is not involved until keyword spotted.
    boolean startKws(){
        try{
            int sr=16000;
            int min=AudioRecord.getMinBufferSize(sr,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new Exception("no buffer");
            vadRec=new AudioRecord(MediaRecorder.AudioSource.MIC,sr,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,sr*2));
            if(vadRec.getState()!=AudioRecord.STATE_INITIALIZED)throw new Exception("not init");
            vadRunning=true; final int gen=++captureGen; status("Wake: offline KWS starting…");
            if(orb!=null)orb.setState(1);
            vadThread=new Thread(()->{
                try{
                    if(kws==null){
                        OnlineTransducerModelConfig tr=new OnlineTransducerModelConfig();
                        tr.setEncoder("kws/encoder.int8.onnx");
                        tr.setDecoder("kws/decoder.int8.onnx");
                        tr.setJoiner("kws/joiner.int8.onnx");
                        OnlineModelConfig mc=new OnlineModelConfig();
                        mc.setTransducer(tr); mc.setTokens("kws/tokens.txt");
                        mc.setNumThreads(2); mc.setDebug(false); mc.setProvider("cpu");
                        KeywordSpotterConfig cfg=new KeywordSpotterConfig();
                        cfg.setFeatConfig(new FeatureConfig(16000,80,0.0f));
                        cfg.setModelConfig(mc); cfg.setMaxActivePaths(4);
                        cfg.setKeywordsFile("kws/keywords.txt");
                        cfg.setKeywordsScore(2.0f); cfg.setKeywordsThreshold(0.15f);
                        cfg.setNumTrailingBlanks(1);
                        kws=new KeywordSpotter(getAssets(),cfg);
                    }
                    OnlineStream stream=kws.createStream("");
                    vadRec.startRecording();
                    if(vadRec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)
                        throw new Exception("not recording");
                    handler.post(()->status("Wake: offline KWS \u2713 (Jack-\u0ba9\u0bc1 \u0b95\u0bc2\u0baa\u0bcd\u0baa\u0bbf\u0b9f\u0bc1\u0b99\u0bcd\u0b95)"));
                    short[] buf=new short[1600]; float[] samples=new float[1600]; long frames=0; int errReads=0;
                    while(vadRunning&&gen==captureGen){
                        int n=vadRec.read(buf,0,buf.length);
                        if(n<0){if(++errReads>50)throw new Exception("AudioRecord read error "+n);Thread.sleep(10);continue;}
                        if(n==0){Thread.sleep(10);continue;}
                        if(++frames%20==0){double sm=0;for(int i=0;i<n;i++)sm+=(double)buf[i]*buf[i];
                            final int rms=(int)Math.sqrt(sm/n);
                            handler.post(()->diag("KWS listening, mic level="+rms+" (pesum pothu 500+ varanum)"));}
                        for(int i=0;i<n;i++)samples[i]=buf[i]/32768.0f;
                        stream.acceptWaveform(n==buf.length?samples:java.util.Arrays.copyOf(samples,n),16000);
                        while(kws.isReady(stream)){
                            kws.decode(stream);
                            String kw=kws.getResult(stream).getKeyword();
                            if(kw!=null&&!kw.trim().isEmpty()){
                                kws.reset(stream);
                                vadRunning=false;
                                handler.post(this::wakeNow);
                                stream.release();
                                return;
                            }
                        }
                    }
                    stream.release();
                }catch(Throwable e){
                    if(vadRunning&&gen==captureGen){ // genuine failure -> v9 fallback path
                        kwsFailed=true;
                        handler.post(()->{stopVadCapture();
                            status("Wake: KWS fallback (VAD+recognizer)");diag("KWS FAIL: "+e.getClass().getSimpleName()+": "+e.getMessage());
                            scheduleWake(300);});
                    }
                }finally{if(gen==captureGen)vadRunning=false;}
            },"ultron-kws");
            vadThread.setDaemon(true); vadThread.start();
            return true;
        }catch(Throwable e){
            kwsFailed=true; diag("KWS start FAIL: "+e.getClass().getSimpleName()+": "+e.getMessage());
            stopVadCapture(); return false;
        }
    }
    // Keyword spotted offline: speak reply, then command listening opens.
    void wakeNow(){
        if(waking||activityForeground||activityListening){scheduleWake(800);return;}
        stopWake(); waking=true; status("Wake: \"Ultron\" \u0b95\u0bc7\u0b9f\u0bcd\u0b9f\u0ba4\u0bc1 \u2713 (offline KWS)");diag("last spot (KWS): "+new java.util.Date());
        if(orb!=null)orb.setState(2);
        unmuteBeep();
        if(ttsReady)tts.speak("\u0b9a\u0bca\u0bb2\u0bcd\u0bb2\u0bc1 Jack",TextToSpeech.QUEUE_FLUSH,null,"wake1");
        else{waking=false;openListen(null);}
        handler.postDelayed(()->{if(waking){waking=false;openListen(null);}},3500);
    }
    // Continuous AudioRecord + adaptive energy VAD (fallback). Mic indicator stays steady
    // ON (no tak-tak cycling). On speech onset, hand mic to recognizer check.
    boolean startVad(){
        try{
            int sr=16000;
            int min=AudioRecord.getMinBufferSize(sr,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new Exception("no buffer");
            vadRec=new AudioRecord(MediaRecorder.AudioSource.MIC,sr,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,sr));
            if(vadRec.getState()!=AudioRecord.STATE_INITIALIZED)throw new Exception("not init");
            vadRec.startRecording();
            if(vadRec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new Exception("not recording");
            vadRunning=true; final int gen=++captureGen; status("Wake: VAD கேக்குது ✓ (Ultron-னு கூப்பிடுங்க)");
            if(orb!=null)orb.setState(1);
            vadThread=new Thread(()->{
                short[] buf=new short[320]; // 20ms frames @16k
                double noise=300; int loud=0;
                while(vadRunning&&gen==captureGen){
                    int n;
                    try{n=vadRec.read(buf,0,buf.length);}catch(Exception e){break;}
                    if(n<=0){try{Thread.sleep(20);}catch(Exception ignored){}continue;}
                    double sum=0; for(int i=0;i<n;i++)sum+=(double)buf[i]*buf[i];
                    double rms=Math.sqrt(sum/n);
                    // adaptive noise floor (slow rise, fast fall)
                    if(rms<noise)noise=noise*0.95+rms*0.05;
                    else noise=noise*0.999+rms*0.001;
                    double thresh=Math.max(600,noise*2.8);
                    if(rms>thresh){if(++loud>=2){ // ~40ms: trigger fast so "Jack" onset isn't missed
                        loud=0;
                        handler.post(this::onSpeechEnergy);
                        break; // thread ends; recognizer check takes mic
                    }}else loud=0;
                }
                if(gen==captureGen)vadRunning=false; // thread ended: allow restart
            },"ultron-vad");
            vadThread.setDaemon(true); vadThread.start();
            return true;
        }catch(Exception e){
            vadFallback=true; status("Wake: recognizer loop (VAD fallback)");
            stopVadCapture(); return false;
        }
    }
    void stopVadCapture(){
        captureGen++; // invalidate any running KWS/VAD thread immediately
        vadRunning=false;
        if(vadRec!=null){try{vadRec.stop();}catch(Exception ignored){}
            try{vadRec.release();}catch(Exception ignored){} vadRec=null;}
    }
    // Speech energy heard while in wake mode: briefly check with recognizer.
    // Jack may say "Ultron" then command, or "Ultron call Vijay" in one breath;
    // recognizer may catch the tail, so a known command also counts as wake.
    void onSpeechEnergy(){
        stopVadCapture();
        if(!running||!wakeOn()||waking||activityForeground||activityListening){scheduleWake(800);return;}
        if(audio!=null&&audio.getMode()!=AudioManager.MODE_NORMAL){scheduleWake(3000);return;} // in a call
        checkingSpeech=true; checkRetry=0; status("Wake: checking… (சத்தம் கேட்டது)");
        startRecognizerWake();
    }
    void startRecognizerWake(){
        if(!SpeechRecognizer.isRecognitionAvailable(this))return;
        try{
            // Reuse ONE recognizer instance; destroy/recreate each cycle was a
            // big part of the on/off "tak tak" gap. Cancel only, destroy onDestroy.
            if(rec==null){rec=SpeechRecognizer.createSpeechRecognizer(this);listenerSet=false;}
            if(!listenerSet){listenerSet=true;
            rec.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle p){wakeListening=true;errorStreak=0;
                    if(orb!=null)orb.setState(1);} // steady green, no flicker
                public void onBeginningOfSpeech(){errorStreak=0;}
                public void onRmsChanged(float r){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onError(int e){
                    sessionActive=false; wakeListening=false;
                    if(waking)return;
                    if(checkingSpeech){
                        status("Wake: check error "+e+(checkRetry<1?", retry…":""));
                        if(checkRetry<1&&(e==SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                                ||e==SpeechRecognizer.ERROR_NO_MATCH
                                ||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)){
                            checkRetry++;
                            try{rec.cancel();}catch(Exception ignored){}
                            handler.postDelayed(()->{if(checkingSpeech&&running
                                &&!activityForeground)startRecognizerWake();},300);
                            return;}
                        checkingSpeech=false;scheduleWake(150);return;} // back to VAD
                    // Orb stays in listening state across restarts (no flicker).
                    // Silence/no-match = normal cycle: restart almost instantly.
                    // Only repeated hard errors back off, capped at 2s.
                    if(e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                            ||e==SpeechRecognizer.ERROR_NO_MATCH){errorStreak=0;scheduleWake(80);}
                    else if(e==SpeechRecognizer.ERROR_RECOGNIZER_BUSY){
                        try{rec.cancel();}catch(Exception ignored){} scheduleWake(300);}
                    else{errorStreak++;
                        scheduleWake(errorStreak<3?150:Math.min(2000,300L*errorStreak));}
                }
                public void onResults(Bundle r){
                    sessionActive=false; wakeListening=false;
                    ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    boolean wasChecking=checkingSpeech; checkingSpeech=false;
                    if(m!=null&&!m.isEmpty())status("Wake: heard \""+m.get(0)+"\"");
                    if(m!=null)for(String alt:m)if(checkWake(alt))return;
                    // VAD triggered on "Ultron ..." and recognizer caught only the
                    // command tail: a known command in wake mode = wake + command.
                    if(wasChecking&&m!=null)for(String alt:m)
                        if(!Commands.route(alt).equals("unknown")){openListen(alt);return;}
                    errorStreak=0; scheduleWake(80); // back to VAD / next session
                }
                public void onPartialResults(Bundle r){
                    // Never restart on partials. Debounce wake: one utterance,
                    // one wake, even if partials repeat/update.
                    ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(m==null||waking)return;
                    for(String alt:m){
                        if(checkingSpeech&&!Commands.containsWake(alt)
                                &&!Commands.route(alt).equals("unknown")){
                            checkingSpeech=false;stopWake();openListen(alt);return;}
                        if(!Commands.containsWake(alt))continue;
                        String rest=Commands.stripWake(alt);
                        if(!rest.isEmpty()&&!Commands.route(rest).equals("unknown")){
                            checkWake(alt);return;} // full command already heard
                        // wake word alone so far: wait 700ms for command words
                        // to follow, then wake with whatever was heard.
                        pendingWakeHeard=alt;
                        if(pendingWakeCheck==null){
                            pendingWakeCheck=()->{pendingWakeCheck=null;
                                if(!waking)checkWake(pendingWakeHeard);};
                            handler.postDelayed(pendingWakeCheck,700);}
                        return;
                    }
                }
                public void onEvent(int t,Bundle p){}
            });}
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ta-IN");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
            // Long sessions: don't cut Jack off mid-sentence / cycle so often.
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,checkingSpeech?4000:6000);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,checkingSpeech?3000:4000);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,checkingSpeech?5000:8000);
            sessionActive=true; sessionStartMs=System.currentTimeMillis();
            if(orb!=null)orb.setState(1);
            muteBeep();
            rec.startListening(i);
        }catch(Exception e){sessionActive=false;scheduleWake(500);}
    }
    boolean checkWake(String heard){
        if(waking||!Commands.containsWake(heard))return false;
        String rest=Commands.stripWake(heard);
        stopWake();
        if(!rest.isEmpty()&&!Commands.route(rest).equals("unknown")){
            openListen(rest); // "Ultron call Santhanam anna" together
            return true;
        }
        waking=true; status("Wake: \"Ultron\" கேட்டது ✓"); diag("last spot (recognizer): "+new java.util.Date());
        if(orb!=null)orb.setState(2);
        unmuteBeep();
        if(ttsReady)tts.speak("சொல்லு Jack",TextToSpeech.QUEUE_FLUSH,null,"wake1");
        else{waking=false;openListen(null);}
        // safety: if TTS callback never comes, open anyway
        handler.postDelayed(()->{if(waking){waking=false;openListen(null);}},3500);
        return true;
    }
    void stopWake(){
        wakeListening=false; sessionActive=false; checkingSpeech=false; stopVadCapture();
        if(restartWake!=null)handler.removeCallbacks(restartWake);
        if(pendingWakeCheck!=null){handler.removeCallbacks(pendingWakeCheck);pendingWakeCheck=null;}
        if(rec!=null){try{rec.cancel();}catch(Exception ignored){}}
        unmuteBeep();
        if(orb!=null&&!waking)orb.setState(0);
    }
    public void onTaskRemoved(Intent root){
        try{Intent i=new Intent(this,BubbleService.class);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
        catch(Exception ignored){}
        super.onTaskRemoved(root);
    }
    public void onDestroy(){running=false;if(instance==this)instance=null;stopWake();
        if(rec!=null)rec.destroy();
        if(tts!=null)tts.shutdown();
        if(orb!=null&&wm!=null){try{wm.removeView(orb);}catch(Exception ignored){}}
        super.onDestroy();}
}
