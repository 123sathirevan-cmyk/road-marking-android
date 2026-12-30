package com.thiruvallur.ultron;
import android.Manifest; import android.app.*; import android.content.*; import android.content.pm.PackageManager;
import android.database.Cursor; import android.hardware.camera2.*; import android.media.AudioManager;
import android.net.Uri; import android.os.*; import android.provider.*; import android.speech.*;
import android.speech.tts.*; import android.view.*; import android.widget.*;
import java.net.URLEncoder; import java.net.*; import java.io.*; import org.json.*; import java.text.SimpleDateFormat; import java.util.*;

public class MainActivity extends Activity {
    OrbView orb; LinesView lines; TextView status,heard,action,perm,voiceLine;
    Button micBtn,bubbleBtn,voiceBtn,dlBtn,wakeBtn; TextView bubbleLine; LinearLayout voiceList; TextView voiceNote; boolean pendingBubble=false;
    SpeechRecognizer rec; TextToSpeech tts; boolean ttsReady=false,listening=false,executed=false;
    List<Voice> taVoices=new ArrayList<>(); int voiceIdx=0;
    Handler handler=new Handler(Looper.getMainLooper()); String lastPartial="";
    List<String[]> pendingChoices=null; String pendingMsg=""; String pendingKind="whatsapp"; int pendingRetries=0; List<String[]> appCache=null;
    Runnable partialExec,listenTimeout; boolean listenerSet=false,sessionActive=false,beepMuted=false; int listenRetry=0;
    boolean partialScheduled=false; boolean lastEnglish=false; String listenLang="ta-IN"; boolean wakeCheck=false;

    protected void onCreate(Bundle b){
        super.onCreate(b);
        FrameLayout root=new FrameLayout(this); root.setBackgroundColor(0xFF04121E);
        lines=new LinesView(this); root.addView(lines);
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL); col.setPadding(40,30,40,30);
        ScrollView sv=new ScrollView(this); sv.addView(col); root.addView(sv);
        TextView title=tv("ULTRON",34,0xFF67E8F9,true); col.addView(title);
        col.addView(tv("Jack personal assistant — Tap mic / mic தட்டி பேசுங்க",15,0xFFCBD5E1,false));
        orb=new OrbView(this); LinearLayout.LayoutParams ol=new LinearLayout.LayoutParams(420,420);
        ol.gravity=Gravity.CENTER_HORIZONTAL; orb.setLayoutParams(ol); col.addView(orb);
        orb.setOnClickListener(v->toggleListen());
        status=tv("Ready Jack. Tap mic / Mic தட்டி பேசுங்க.",18,0xFFFFFFFF,false); col.addView(status);
        heard=tv("Heard / கேட்டது: —",16,0xFFFBBF24,false); col.addView(heard);
        action=tv("Done / செய்தது: —",16,0xFFA7F3D0,false); col.addView(action);
        perm=tv("",14,0xFF86EFAC,false); col.addView(perm);
        voiceLine=tv("Voice / குரல்: …",13,0xFF94A3B8,false); col.addView(voiceLine);
        bubbleLine=tv("",15,0xFF67E8F9,false); col.addView(bubbleLine);
        micBtn=btn("🎤 SPEAK / பேசுங்க JACK"); micBtn.setOnClickListener(v->toggleListen()); col.addView(micBtn);
        bubbleBtn=btn("🔵 BUBBLE ON / குமிழி ON (மேல மிதக்கும்)"); bubbleBtn.setOnClickListener(v->bubbleOn()); col.addView(bubbleBtn);
        Button off=btn("BUBBLE OFF / குமிழி OFF"); off.setOnClickListener(v->{getSharedPreferences("u",0).edit().putBoolean("bubbleOn",false).apply();stopService(new Intent(this,BubbleService.class));say("Bubble off Jack");}); col.addView(off);
        Button wakeTest=btn("🧪 WAKE TEST / சோதனை (Ultron கூப்பிடுங்க)"); wakeTest.setOnClickListener(v->wakeTest()); col.addView(wakeTest);
        wakeBtn=btn(""); wakeBtn.setOnClickListener(v->toggleWake()); col.addView(wakeBtn); updateWakeBtn();
        col.addView(tv("Wake ON: background mic steady ON / பின்னாடி mic ON-லயே இருக்கும், battery கொஞ்சம் அதிகம் use ஆகும் Jack",13,0xFF94A3B8,false));
        voiceBtn=btn("🎙 CHANGE VOICE / குரல் மாத்து"); voiceBtn.setOnClickListener(v->cycleVoice()); col.addView(voiceBtn);
        col.addView(tv("Voice list / குரல் list — tap a voice / பிடிச்ச குரலை தட்டுங்க 👇",15,0xFF67E8F9,false));
        voiceList=new LinearLayout(this); voiceList.setOrientation(LinearLayout.VERTICAL); col.addView(voiceList);
        voiceNote=tv("",13,0xFFFBBF24,false); col.addView(voiceNote);
        dlBtn=btn("⬇ Download voices / குரல் download பண்ணுங்க"); dlBtn.setBackgroundColor(0xFF7C2D12);
        dlBtn.setOnClickListener(v->{try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}}); col.addView(dlBtn);
        setContentView(root);
        requestPerms(); initTts(); updatePerm();
        handleIntent(getIntent());
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    void handleIntent(Intent i){
        if(i==null)return;
        String cmd=i.getStringExtra("command");
        if(cmd!=null&&!cmd.trim().isEmpty()){heard.setText("Heard / கேட்டது: "+cmd);
            handler.postDelayed(()->{executed=false;execute(cmd);},500);return;}
        if(i.getBooleanExtra("wakeCheck",false)){wakeCheck=true;
            status.setText("🟢 Listening / கேக்குறேன் Jack...");
            handler.postDelayed(this::startListen,350);return;}
        if(i.getBooleanExtra("listen",false))handler.postDelayed(this::startListen,350);}
    boolean wakeOn(){return getSharedPreferences("u",0).getBoolean("wakeOn",true);}
    void updateWakeBtn(){if(wakeBtn!=null)wakeBtn.setText("👂 WAKE WORD (ULTRON): "+(wakeOn()?"ON":"OFF"));}
    void toggleWake(){boolean on=!wakeOn();
        getSharedPreferences("u",0).edit().putBoolean("wakeOn",on).apply();updateWakeBtn();
        say(on?"Wake word on, Ultron-னு கூப்பிட்டா வரும்":"Wake word off Jack");
        if(BubbleService.running){Intent i=new Intent(this,BubbleService.class);
            i.setAction(on?"WAKE_ON":"WAKE_OFF");
            try{startForegroundService(i);}catch(Exception ignored){}}}
    TextView tv(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);
        t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER);t.setPadding(8,10,8,10);
        if(bold)t.setTypeface(null,android.graphics.Typeface.BOLD);return t;}
    Button btn(String s){Button b=new Button(this);b.setText(s);b.setTextSize(17);b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(0xFF0B3A54);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,130);
        lp.setMargins(0,10,0,10);b.setLayoutParams(lp);return b;}
    void requestPerms(){List<String> need=new ArrayList<>();
        for(String p:new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,Manifest.permission.CAMERA,Manifest.permission.POST_NOTIFICATIONS})
            if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)need.add(p);
        if(!need.isEmpty())requestPermissions(need.toArray(new String[0]),1);}
    public void onRequestPermissionsResult(int c,String[]p,int[]r){updatePerm();}
    void updatePerm(){perm.setText("Mic "+ok(Manifest.permission.RECORD_AUDIO)+"  Call "+ok(Manifest.permission.CALL_PHONE)
        +"  Contact "+ok(Manifest.permission.READ_CONTACTS));}
    String ok(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED?"✓":"✗";}
    void bubbleOn(){
        if(!Settings.canDrawOverlays(this)){
            pendingBubble=true; updateBubbleLine();
            say("மற்ற app மேல காட்டு permission ON பண்ணிட்டு திரும்ப வாங்க Jack, bubble தானா on ஆகும்");
            try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));}
            return;}
        startBubble();}
    void startBubble(){
        getSharedPreferences("u",0).edit().putBoolean("bubbleOn",true).apply();
        // Clean restart: after an update the old service is dead/stale;
        // stop first, then start fresh so wake state is rebuilt.
        if(BubbleService.running){stopService(new Intent(this,BubbleService.class));
            handler.postDelayed(this::startBubbleFresh,700);}
        else startBubbleFresh();
        say("Bubble on Jack, சின்ன வட்டம் மிதக்கும்");
        handler.postDelayed(this::updateBubbleLine,1600);}
    void startBubbleFresh(){
        try{startForegroundService(new Intent(this,BubbleService.class));}
        catch(Exception e){action.setText("செய்தது: bubble error "+e.getMessage());say("Bubble start முடியல Jack");}}
    void wakeTest(){
        if(!Settings.canDrawOverlays(this)){bubbleOn();return;}
        getSharedPreferences("u",0).edit().putBoolean("bubbleOn",true).putBoolean("wakeOn",true).apply();
        updateWakeBtn();
        if(BubbleService.running){Intent i=new Intent(this,BubbleService.class);
            i.setAction("WAKE_TEST");
            try{startForegroundService(i);}catch(Exception ignored){}}
        else startBubbleFresh();
        action.setText("செய்தது: Wake test — home screen போய் Ultron-னு கூப்பிடுங்க Jack");
        handler.postDelayed(this::updateBubbleLine,1200);}
    void updateBubbleLine(){
        boolean overlay=Settings.canDrawOverlays(this);
        String err=getSharedPreferences("u",0).getString("bubbleError","");
        bubbleLine.setText("Bubble: "+(BubbleService.running?"ON ✓":"OFF")
            +"  |  மேல காட்டு permission: "+(overlay?"✓":"✗")
            +(err!=null&&!err.isEmpty()?"  |  error: "+err:"")
            +"\n"+getSharedPreferences("u",0).getString("wakeMode","Wake: -")
            +"\nDiag: "+getSharedPreferences("u",0).getString("wakeDiag","-")
            +"\nSelf-check: mic "+ok(Manifest.permission.RECORD_AUDIO)
            +" recognizer "+(SpeechRecognizer.isRecognitionAvailable(this)?"✓":"✗")
            +" command-route "+(Commands.route("WhatsApp open panni message pannu").equals("whatsapp")?"✓":"✗")
            +" wake=Ultron");
        if(err!=null&&!err.isEmpty()&&!BubbleService.running)
            action.setText("செய்தது: bubble error "+err);}
    Runnable bubbleRefresh=new Runnable(){public void run(){updateBubbleLine();
        handler.postDelayed(this,2000);}};
    protected void onResume(){super.onResume();
        if(BubbleService.instance!=null)BubbleService.instance.onActivityForeground();
        else BubbleService.activityForeground=true;
        updatePerm();updateBubbleLine();updateWakeBtn();
        handler.removeCallbacks(bubbleRefresh);handler.postDelayed(bubbleRefresh,2000);
        if(pendingBubble&&Settings.canDrawOverlays(this)){pendingBubble=false;startBubble();}
        else if(getSharedPreferences("u",0).getBoolean("bubbleOn",false)
                &&Settings.canDrawOverlays(this)&&!BubbleService.running){
            startBubbleFresh(); // update/reboot killed service: bring bubble back
            handler.postDelayed(this::updateBubbleLine,1200);}}
    // ---- TTS ----
    void initTts(){tts=new TextToSpeech(this,st->{
        if(st!=TextToSpeech.SUCCESS){voiceLine.setText("குரல்: TTS இல்ல");return;}
        ttsReady=true; tts.setLanguage(new Locale("ta","IN"));
        tts.setPitch(1.15f); tts.setSpeechRate(0.92f); // soft/melting female tone
        taVoices.clear();
        if(tts.getVoices()!=null)for(Voice v:tts.getVoices()){
            String lang=v.getLocale().getLanguage();
            boolean okLang=lang.equals("ta")||(lang.equals("en")&&"IN".equals(v.getLocale().getCountry()));
            if(okLang&&!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))taVoices.add(v);}
        // Female Tamil voices first; voice-change button cycles in this order.
        Collections.sort(taVoices,(a,b)->{
            int la=a.getLocale().getLanguage().equals("ta")?0:1;
            int lb=b.getLocale().getLanguage().equals("ta")?0:1;
            if(la!=lb)return Integer.compare(la,lb); // Tamil first, en-IN after
            return Integer.compare(Commands.voiceScore(b.getName())+b.getQuality()/20,
                Commands.voiceScore(a.getName())+a.getQuality()/20);});
        String saved=getSharedPreferences("u",0).getString("voice","");
        voiceIdx=0;
        for(int i=0;i<taVoices.size();i++)if(taVoices.get(i).getName().equals(saved)){
            voiceIdx=i; break;} // Jack's picker choice persists (female or male)
        applyVoice(false);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){runOnUiThread(()->setState(2));}
            public void onDone(String id){runOnUiThread(()->{if(!listening)setState(0);});}
            public void onError(String id){runOnUiThread(()->setState(0));}});
    });}
    void buildVoiceList(){
        if(voiceList==null)return;
        voiceList.removeAllViews();
        for(int i=0;i<taVoices.size();i++){
            final int idx=i; Voice v=taVoices.get(i);
            int sc=Commands.voiceScore(v.getName());
            boolean sel=(idx==voiceIdx%Math.max(1,taVoices.size()));
            boolean isTa=v.getLocale().getLanguage().equals("ta");
            Button b=btn((sel?"✅ ":"")+(isTa?"Tamil ":"English (India) ")+(sc>0?"♀ ":sc<0?"♂ ":"• ")+v.getName());
            b.setTextSize(14);
            if(sel)b.setBackgroundColor(0xFF166534);
            b.setOnClickListener(x->{voiceIdx=idx;applyVoice(true);});
            voiceList.addView(b);
        }
        int taCount=0; for(Voice v:taVoices)if(v.getLocale().getLanguage().equals("ta"))taCount++;
        voiceNote.setText("Tamil குரல் "+taCount+" தான் இருக்கு Jack — download பண்ணா இன்னும் வரும். கீழ English (India) குரலும் இருக்கு, try பண்ணலாம்");
        dlBtn.setVisibility(View.VISIBLE);
    }
    void applyVoice(boolean sample){
        if(taVoices.isEmpty()){voiceLine.setText("⚠ Tamil குரல் இல்ல Jack — download பண்ணுங்க");
            dlBtn.setVisibility(View.VISIBLE);buildVoiceList();return;}
        buildVoiceList();
        Voice v=taVoices.get(voiceIdx%taVoices.size());
        if(tts.setVoice(v)==TextToSpeech.SUCCESS){
            tts.setLanguage(v.getLocale());
            voiceLine.setText("குரல்: "+(v.getLocale().getLanguage().equals("ta")?"Tamil":"English (India)")+" "+(Commands.voiceScore(v.getName())>0?"♀ ":"")+"✓ "+v.getName());
            getSharedPreferences("u",0).edit().putString("voice",v.getName()).apply();}
        if(sample)say("சொல்லு Jack, இந்த குரல் நல்லா இருக்கா?");}
    void cycleVoice(){if(taVoices.isEmpty()){say("Tamil குரல் இல்ல Jack");return;}
        voiceIdx=(voiceIdx+1)%taVoices.size();applyVoice(true);}
    void muteBeep(){try{AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);
        if(am!=null&&!am.isStreamMute(AudioManager.STREAM_MUSIC)){
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_MUTE,0);
            beepMuted=true;handler.postDelayed(this::unmuteBeep,350);}}catch(Exception ignored){}}
    void unmuteBeep(){if(!beepMuted)return;beepMuted=false;
        try{AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);
            if(am!=null)am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_UNMUTE,0);}catch(Exception ignored){}}
    void sayBi(String ta,String en){say(lastEnglish?en:ta);}
    void say(String s){unmuteBeep();action.setText("Done / செய்தது: "+s);status.setText(s);
        if(ttsReady){boolean en=!Commands.hasTamil(s);
            // v19: Tamil reply -> Tamil voice, English reply -> English (India) voice
            Voice best=null;int bs=Integer.MIN_VALUE;
            for(Voice v:taVoices){boolean vEn=v.getLocale().getLanguage().equals("en");
                if(vEn!=en)continue;
                int sc=Commands.voiceScore(v.getName())+v.getQuality()/20;
                if(sc>bs){bs=sc;best=v;}}
            if(best!=null){tts.setVoice(best);tts.setLanguage(best.getLocale());}
            else tts.setLanguage(en?new Locale("en","IN"):new Locale("ta","IN"));
            tts.speak(s,TextToSpeech.QUEUE_FLUSH,null,"u1");}}
    void setState(int s){orb.setState(s);lines.setState(s);}
    // ---- Listening: tap once ----
    void toggleListen(){if(listening)stopListen();else startListen();}
    protected void onPause(){handler.removeCallbacks(bubbleRefresh);super.onPause();}
    protected void onStart(){super.onStart();
        if(BubbleService.instance!=null)BubbleService.instance.onActivityForeground();
        else BubbleService.activityForeground=true;}
    protected void onStop(){
        // App truly background/home: stop command listening, resume wake VAD
        if(listening)stopListen();
        if(BubbleService.instance!=null)BubbleService.instance.onActivityBackground();
        else{BubbleService.activityForeground=false;BubbleService.activityListening=false;}
        super.onStop();}
    // Reset every listening flag/callback so UI never sticks on கேக்குறேன்.
    void finishListening(){
        listening=false;sessionActive=false;BubbleService.activityListening=false;
        partialScheduled=false;
        if(partialExec!=null)handler.removeCallbacks(partialExec);
        if(listenTimeout!=null)handler.removeCallbacks(listenTimeout);
        unmuteBeep();setState(0);}
    // v16: Jack speaks full sentence; do NOT act "tak"nu mid-sentence.
    // Clear-command partial executes only after ~2.5s with NO new
    // partial words: every changed partial resets this timer, and a
    // final result (onResults) always wins if it arrives first.
    void schedulePartialExecute(long delayMs){
        if(executed)return;
        if(partialExec!=null)handler.removeCallbacks(partialExec);
        partialScheduled=true;
        partialExec=()->{partialScheduled=false;
            if(!executed&&listening&&!lastPartial.isEmpty()
                    &&Commands.isClearCommand(lastPartial)){
                String cmd=lastPartial;finishListening();
                try{rec.cancel();}catch(Exception ignored){}
                execute(cmd);}};
        handler.postDelayed(partialExec,delayMs);}
    void startListen(){startListen(false);}
    void startListen(boolean isRetry){BubbleService.activityListening=true;
        // Command priority: service must fully release mic/recognizer NOW
        // (synchronous), whatever bubble/wake state it is in.
        if(BubbleService.instance!=null)BubbleService.instance.onActivityForeground();
        if(sessionActive)return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPerms();return;}
        if(!SpeechRecognizer.isRecognitionAvailable(this)){say("Voice recognition இல்ல Jack");return;}
        if(!isRetry){executed=false;lastPartial="";listenRetry=0;listenLang="ta-IN";partialScheduled=false;
            if(partialExec!=null)handler.removeCallbacks(partialExec);}
        // Reuse one recognizer; destroy/recreate caused mic on/off gaps.
        if(rec==null){rec=SpeechRecognizer.createSpeechRecognizer(this);listenerSet=false;}
        if(!listenerSet){listenerSet=true;
        rec.setRecognitionListener(new RecognitionListener(){
            public void onReadyForSpeech(Bundle p){listening=true;setState(1);status.setText("🟢 Listening / கேக்குறேன் Jack, speak / பேசுங்க...");}
            public void onBeginningOfSpeech(){}
            public void onRmsChanged(float r){}
            public void onBufferReceived(byte[] b){}
            public void onEndOfSpeech(){
                // Speech ended: wait 1s for the final result first;
                // only then fall back to the last clear partial.
                if(!executed&&!lastPartial.isEmpty()&&Commands.isClearCommand(lastPartial))
                    schedulePartialExecute(1000);}
            public void onError(int e){sessionActive=false;
                if(!executed&&!lastPartial.isEmpty()&&Commands.isClearCommand(lastPartial)){
                    // 1s grace for a late final before using the partial
                    schedulePartialExecute(1000);return;}
                // Gap swallowed the speech? Auto-retry once, UI stays "listening".
                if(!executed&&listenRetry<2&&(e==SpeechRecognizer.ERROR_NO_MATCH
                        ||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)){
                    listenRetry++;listenLang=listenRetry>=2?"en-IN":"ta-IN";partialScheduled=false;
                    if(partialExec!=null)handler.removeCallbacks(partialExec);
                    status.setText("🟢 Listening / கேக்குறேன் Jack, speak / பேசுங்க...");
                    handler.postDelayed(()->startListen(true),100);return;}
                finishListening();
                if(wakeCheck){wakeCheck=false;moveTaskToBack(true);return;}
                status.setText("Ready Jack. Tap mic / Mic தட்டி பேசுங்க.");}
            public void onResults(Bundle r){
                ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                finishListening();
                if(m==null||m.isEmpty()){
                    if(!executed&&!lastPartial.isEmpty()&&Commands.isClearCommand(lastPartial)){
                        heard.setText("Heard / கேட்டது: "+lastPartial);execute(lastPartial);}
                    else status.setText("Ready Jack. Tap mic / Mic தட்டி பேசுங்க.");
                    return;}
                String best=m.get(0);
                for(String alt:m)if(Commands.isClearCommand(alt)){best=alt;break;}
                heard.setText("Heard / கேட்டது: "+best); execute(best);}
            public void onPartialResults(Bundle r){
                ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if(m==null||m.isEmpty())return;
                String p=m.get(0);
                for(String alt:m)if(Commands.isClearCommand(alt)){p=alt;break;}
                heard.setText("Heard / கேட்டது: "+p);
                if(p.equals(lastPartial))return; lastPartial=p;
                // New words arrived: reset the 2.5s quiet timer so the
                // full sentence is heard before acting. If the growing
                // sentence is no longer a clear command, cancel pending.
                if(Commands.isClearCommand(p))schedulePartialExecute(2500);
                else{partialScheduled=false;
                    if(partialExec!=null)handler.removeCallbacks(partialExec);}}
            public void onEvent(int t,Bundle p){}
        });}
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,listenLang);
        i.putExtra("android.speech.extra.ADDITIONAL_LANGUAGES",new String[]{"ta-IN","en-IN"});
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
        // Silence windows: full command (name + message) gets time, but
        // final result should not lag seconds behind clear partials.
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,5000);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,4000);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,5000);
        sessionActive=true; listening=true; setState(1);
        status.setText("🟢 Listening / கேக்குறேன் Jack, speak / பேசுங்க...");
        if(listenTimeout!=null)handler.removeCallbacks(listenTimeout);
        listenTimeout=()->{if(listening&&!executed){ // never stuck green
            if(lastPartial!=null&&!lastPartial.isEmpty()
                    &&Commands.isClearCommand(lastPartial)){
                String cmd=lastPartial;finishListening();
                try{rec.cancel();}catch(Exception ignored){}execute(cmd);}
            else{stopListen();if(wakeCheck){wakeCheck=false;moveTaskToBack(true);}}}};
        handler.postDelayed(listenTimeout,14000);
        muteBeep();
        try{rec.startListening(i);}catch(Exception e){sessionActive=false;
            handler.postDelayed(()->startListen(true),300);}
    }
    void stopListen(){finishListening();
        if(rec!=null)rec.cancel();
        status.setText("Ready Jack. Tap mic / Mic தட்டி பேசுங்க.");}
    // ---- Execute ----
    void execute(String raw){
        if(wakeCheck){
            if(Commands.containsWake(raw)){
                String rest=Commands.stripWake(raw); wakeCheck=false;
                if(!rest.isEmpty()&&!Commands.route(rest).equals("unknown")){execute(rest);return;}
                say("சொல்லு Jack"); executed=false;
                handler.postDelayed(this::startListen,900); return;}
            if(Commands.route(raw).equals("unknown")){
                // Not Ultron / not a command: quietly go back to background,
                // bubble wake resumes via onStop.
                wakeCheck=false; finishListening(); moveTaskToBack(true); return;}
            wakeCheck=false; // known command spoken in background: do it
        }
        if(executed)return; executed=true;
        finishListening();
        if(pendingChoices!=null){pickPending(raw);setState(0);return;}
        lastEnglish=Commands.isEnglish(raw);
        String route=Commands.route(raw); String n=Commands.normalize(raw);
        action.setText("செய்தது: route="+route);
        try{
        switch(route){
            case "whatsapp": whatsapp(raw);break;
            case "instagram": openApp("com.instagram.android","https://instagram.com","Instagram திறக்குறேன் Jack");break;
            case "youtube": openApp("com.google.android.youtube","https://youtube.com","YouTube திறக்குறேன் Jack");break;
            case "chrome": openApp("com.android.chrome","https://google.com","Chrome திறக்குறேன் Jack");break;
            case "maps": openApp("com.google.android.apps.maps","https://maps.google.com","Maps திறக்குறேன் Jack");break;
            case "gmail": openApp("com.google.android.gm","https://mail.google.com","Gmail திறக்குறேன் Jack");break;
            case "drive": openApp("com.google.android.apps.docs","https://drive.google.com","Drive திறக்குறேன் Jack");break;
            case "playstore": openApp("com.android.vending","https://play.google.com","Play Store திறக்குறேன் Jack");break;
            case "settings": startActivity(new Intent(Settings.ACTION_SETTINGS));say("Settings திறக்குறேன் Jack");break;
            case "camera": startActivity(new Intent(MediaStore.ACTION_IMAGE_CAPTURE));say("Camera திறக்குறேன் Jack");break;
            case "selfie": selfie();break;
            case "torch": torch(!n.contains("off"));break;
            case "volume": volume(n);break;
            case "alarm": alarm(raw,false);break;
            case "reminder": alarm(raw,true);break;
            case "call": call(raw);break;
            case "battery": battery();break;
            case "time": sayBi("இப்போ நேரம் "+new SimpleDateFormat("h:mm a",Locale.ENGLISH).format(new Date())+" Jack","Time is "+new SimpleDateFormat("h:mm a",Locale.ENGLISH).format(new Date())+" Jack");break;
            case "date": sayBi("இன்னைக்கு "+new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.ENGLISH).format(new Date())+" Jack","Today is "+new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.ENGLISH).format(new Date())+" Jack");break;
            case "bag": {double m=Commands.firstNumber(raw); if(m<0){say("எத்தனை m2 Jack?");break;}
                double kg=m*5,bags=Math.ceil(kg/25); say((int)m+" m2-க்கு "+(int)kg+" kg, "+(int)bags+" bag வேணும் Jack");break;}
            case "quotation": {double[] v=Commands.numbers(raw); if(v.length<2){say("m2-ம் rate-ம் சொல்லுங்க Jack");break;}
                double tot=v[0]*v[1]; say("மொத்தம் "+(int)tot+" ரூபாய், advance "+(int)(tot/2)+", balance "+(int)(tot/2)+" Jack");break;}
            case "calc": calc(raw,n);break;
            case "caption": caption();break;
            case "note": note(raw,n);break;
            case "search": search(raw,false);break;
            case "youtube_search": search(raw,true);break;
            case "weather": weather();break;
            case "currency": currency(raw);break;
            case "wiki": wiki(raw);break;
            case "morning_brief": morningBrief();break;
            case "memory_save": memorySave(raw);break;
            case "memory_list": memoryList();break;
            case "memory_delete": memoryDelete();break;
            case "help": sayBi("App open, WhatsApp chat, call, torch, alarm, battery, bag கணக்கு, weather, dollar rate, Wikipedia, morning brief, ஞாபகம் வச்சுக்கோ எல்லாம் பண்ணுவேன் Jack","I can open apps, WhatsApp, call, torch, alarm, battery, weather and more Jack");break;
            default: if(!genericApp(raw))sayBi("புரியல Jack, மறுபடி சொல்லுங்க","Sorry Jack, please say again");break;
        }}catch(Exception e){action.setText("செய்தது: error "+e.getMessage());say("முடியல Jack");}
        setState(0);
    }
    void openApp(String pkg,String web,String msg){
        Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
        if(i!=null){i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}
        else startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(web)));
        sayBi(msg,msg.replace("திறக்குறேன் Jack","opening Jack"));}
    // ranked contacts: each [displayName, normalizedNumber, score]
    List<String[]> findContacts(String name){
        List<String[]> out=new ArrayList<>();
        if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return out;
        Cursor c=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null);
        if(c==null)return out;
        Map<String,String[]> byNum=new HashMap<>();
        while(c.moveToNext()){
            String dn=c.getString(0),num=Commands.normalizeIndianNumber(c.getString(1));
            if(dn==null||num==null)continue;
            int score=Commands.contactScore(name,dn);
            if(score<55)continue;
            String[] cur=byNum.get(num);
            if(cur==null||score>Integer.parseInt(cur[2]))
                byNum.put(num,new String[]{dn,num,String.valueOf(score)});
        }
        c.close(); out.addAll(byNum.values());
        Collections.sort(out,(a,b)->Integer.parseInt(b[2])-Integer.parseInt(a[2]));
        return out;
    }
    String findContact(String name){
        List<String[]> l=findContacts(name);
        return l.isEmpty()?null:l.get(0)[1];
    }
    // v17: strong winner -> act now; else ask only truly close (max 3)
    List<Integer> scoresOf(List<String[]> cands){
        List<Integer> sc=new ArrayList<>();
        for(String[] c:cands)sc.add(Integer.parseInt(c[2]));return sc;}
    void askChoice(List<String[]> cands,String name,String kind,String msg){
        int n=Commands.choiceCount(scoresOf(cands));
        pendingChoices=new ArrayList<>(cands.subList(0,n));
        pendingMsg=msg;pendingKind=kind;pendingRetries=0;
        StringBuilder sb=new StringBuilder("எந்த "+name+" Jack? ");
        for(int i=0;i<pendingChoices.size();i++)
            sb.append(i+1).append(" ").append(pendingChoices.get(i)[0]).append(". ");
        sb.append("Number இல்ல பேர் சொல்லுங்க");
        say(sb.toString());
        // longer: let the spoken list finish before listening
        handler.postDelayed(this::startListen,3000+1400L*pendingChoices.size());}
    void openWhatsChat(String[] contact,String msg){
        String url="https://wa.me/"+contact[1];
        if(msg!=null&&!msg.trim().isEmpty())url+="?text="+URLEncoder.encode(msg);
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));
        i.setPackage("com.whatsapp");
        try{startActivity(i);}
        catch(Exception e){startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        action.setText("செய்தது: WhatsApp chat "+contact[0]);
        say(contact[0]+" chat திறந்துட்டேன் Jack, message ready, Send தட்டுங்க");
    }
    void whatsapp(String raw){
        String[] pm=Commands.parseMessage(raw);
        if(pm!=null&&!pm[0].trim().isEmpty()){
            if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED){
                requestPerms();say("Contact permission Allow குடுங்க Jack");return;}
            List<String[]> cands=findContacts(pm[0]);
            if(!cands.isEmpty()){
                if(Commands.clearWinner(scoresOf(cands))==0){openWhatsChat(cands.get(0),pm[1]);return;}
                askChoice(cands,pm[0],"whatsapp",pm[1]);
                return;
            }
            // no contact found
            Intent sh=new Intent(Intent.ACTION_SEND);sh.setType("text/plain");
            sh.setPackage("com.whatsapp");sh.putExtra(Intent.EXTRA_TEXT,pm[1]);
            try{startActivity(sh);say(pm[0]+" contact-ல இல்ல Jack, யாருக்குனு select பண்ணி Send தட்டுங்க");return;}
            catch(Exception ignored){}
        }
        openApp("com.whatsapp","https://wa.me","WhatsApp திறக்குறேன் Jack");}
    void pickPending(String raw){
        List<String[]> choices=pendingChoices; String msg=pendingMsg;
        int idx=Commands.choiceIndex(raw,choices.size());
        if(idx<0){int bs=0;for(int i=0;i<choices.size();i++){
            int sc=Commands.contactScore(raw,choices.get(i)[0]);
            if(sc>bs){bs=sc;idx=i;}} if(bs<70)idx=-1;}
        if(idx<0||idx>=choices.size()){
            // keep the list, ask again (number or name), listen longer
            if(pendingRetries<2){pendingRetries++;
                say("புரியல Jack, ஒன்னு ரெண்டு மூணு, இல்ல பேர் சொல்லுங்க");
                handler.postDelayed(this::startListen,3600);return;}
            pendingChoices=null;pendingMsg="";
            say("சரி Jack, மறுபடி பேர் சொல்லி கூப்பிடுங்க");return;}
        pendingChoices=null;pendingMsg="";pendingRetries=0;
        if(pendingKind.equals("call"))dial(choices.get(idx));else openWhatsChat(choices.get(idx),msg);
    }
    // ---- generic installed-app launcher ----
    List<String[]> launcherApps(){
        if(appCache!=null)return appCache;
        appCache=new ArrayList<>();
        Intent q=new Intent(Intent.ACTION_MAIN);q.addCategory(Intent.CATEGORY_LAUNCHER);
        List<android.content.pm.ResolveInfo> list=getPackageManager().queryIntentActivities(q,0);
        Set<String> seen=new HashSet<>();
        for(android.content.pm.ResolveInfo ri:list){
            String pkg=ri.activityInfo.packageName;
            if(pkg.equals(getPackageName())||!seen.add(pkg))continue;
            String label=String.valueOf(ri.loadLabel(getPackageManager()));
            appCache.add(new String[]{label,pkg});
        }
        return appCache;
    }
    boolean genericApp(String raw){
        String query=Commands.appQuery(raw);
        if(query.isEmpty())return false;
        List<String[]> apps=launcherApps();
        List<String> labels=new ArrayList<>();
        for(String[] a:apps)labels.add(a[0]);
        int idx=Commands.bestApp(raw,labels);
        if(idx<0)return false;
        String[] app=apps.get(idx);
        Intent i=getPackageManager().getLaunchIntentForPackage(app[1]);
        if(i==null)return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        action.setText("செய்தது: app "+app[0]);
        say(app[0]+" திறக்குறேன் Jack");
        return true;
    }
    void dial(String[] contact){
        if(checkSelfPermission(Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED){
            requestPerms();say("Call permission Allow குடுங்க Jack");return;}
        action.setText("செய்தது: call "+contact[0]);
        say(contact[0]+"-க்கு call பண்றேன் Jack");
        handler.postDelayed(()->{try{startActivity(new Intent(Intent.ACTION_CALL,
            Uri.parse("tel:+"+contact[1])));}catch(Exception e){
            try{startActivity(new Intent(Intent.ACTION_DIAL,Uri.parse("tel:+"+contact[1])));}
            catch(Exception ignored){}}},900);}
    void call(String raw){
        String digits=raw.replaceAll("[^0-9]","");
        if(digits.length()>=10){String num=Commands.normalizeIndianNumber(digits);
            if(num!=null){dial(new String[]{digits,num,"100"});return;}}
        String name=Commands.parseCall(raw);
        if(name==null||name.trim().isEmpty()){say("யாருக்கு call பண்ணணும் Jack? பேர் சொல்லுங்க");return;}
        if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED){
            requestPerms();say("Contact permission Allow குடுங்க Jack");return;}
        List<String[]> cands=findContacts(name);
        if(cands.isEmpty()){say(name+" contact-ல இல்ல Jack");return;}
        if(Commands.clearWinner(scoresOf(cands))==0){dial(cands.get(0));return;}
        askChoice(cands,name,"call","");}
    void torch(boolean on){
        try{CameraManager cm=(CameraManager)getSystemService(CAMERA_SERVICE);
            for(String id:cm.getCameraIdList()){
                Boolean f=cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if(f!=null&&f){cm.setTorchMode(id,on);break;}}
            sayBi(on?"Torch on Jack":"Torch off Jack",on?"Torch on Jack":"Torch off Jack");}
        catch(Exception e){say("Torch முடியல Jack");}}
    void volume(String n){AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);
        int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),cur=am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if(n.contains("full"))am.setStreamVolume(AudioManager.STREAM_MUSIC,max,0);
        else if(n.contains("down")||n.contains("kammi"))am.setStreamVolume(AudioManager.STREAM_MUSIC,Math.max(0,cur-3),0);
        else am.setStreamVolume(AudioManager.STREAM_MUSIC,Math.min(max,cur+3),0);
        say("Volume மாத்திட்டேன் Jack");}
    void selfie(){say("மூணு… ரெண்டு… ஒண்ணு… Smile Jack!");
        handler.postDelayed(()->{Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra("android.intent.extras.CAMERA_FACING",1);
            try{startActivity(i);}catch(Exception ignored){}},2600);}
    void alarm(String raw,boolean reminder){
        double[] v=Commands.numbers(raw); int hour=v.length>0?(int)v[0]:7;
        int min=v.length>1?(int)v[1]:0; String n=Commands.normalize(raw);
        if((n.contains("pm")||n.contains("evening"))&&hour<12)hour+=12;
        Intent i=new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR,hour);i.putExtra(AlarmClock.EXTRA_MINUTES,min);
        i.putExtra(AlarmClock.EXTRA_MESSAGE,reminder?"Ultron reminder":"Ultron alarm");
        i.putExtra(AlarmClock.EXTRA_SKIP_UI,true);
        try{startActivity(i);say(hour+":"+String.format("%02d",min)+" alarm வச்சிட்டேன் Jack");}
        catch(Exception e){say("Alarm app இல்ல Jack");}}
    void battery(){Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int lvl=i!=null?i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1):-1;
        sayBi("Battery "+lvl+" சதவீதம் Jack","Battery is "+lvl+" percent Jack");}
    void calc(String raw,String n){double[] v=Commands.numbers(raw);if(v.length<2){say("ரெண்டு number சொல்லுங்க Jack");return;}
        double r; if(n.contains("minus"))r=v[0]-v[1];else if(n.contains("perukku")||n.contains("x"))r=v[0]*v[1];
        else if(n.contains("vagu"))r=v[1]==0?0:v[0]/v[1];else r=v[0]+v[1];
        say("பதில் "+(r==Math.floor(r)?String.valueOf((long)r):String.valueOf(r))+" Jack");}
    void caption(){String cap="சாலைக் கோடு எப்படி போடுறாங்க? 🛣️\nThermoplastic road marking — Thiruvallur Road Marking Works\nCall / WhatsApp: 76398 77589\n#RoadMarking #ThermoplasticMarking #Thiruvallur #RoadSafety";
        ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("caption",cap));
        Intent s=new Intent(Intent.ACTION_SEND);s.setType("text/plain");s.putExtra(Intent.EXTRA_TEXT,cap);
        startActivity(Intent.createChooser(s,"Caption"));say("Caption ready Jack, copy பண்ணிட்டேன்");}
    void note(String raw,String n){
        SharedPreferences sp=getSharedPreferences("u",0);
        if(n.contains("sollu")){say(sp.getString("note","Note இல்ல Jack"));return;}
        String txt=raw.replaceAll("(?i)note|save|pannu","").trim();
        sp.edit().putString("note",txt).apply();say("Note save பண்ணிட்டேன் Jack");}
    void search(String raw,boolean yt){
        String q=Commands.normalize(raw).replace("youtube","").replace("google","")
            .replace("search","").replace("song","").replace("podu","").trim();
        if(q.isEmpty())q="road marking";
        String url=yt?"https://www.youtube.com/results?search_query="+URLEncoder.encode(q)
                     :"https://www.google.com/search?q="+URLEncoder.encode(q);
        startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));say("Search பண்றேன் Jack");}

    // ---- v11: network features (background thread, Tamil offline errors) ----
    interface NetCb{void ok(String body);}
    void fetch(String url,NetCb cb){
        say("பாக்குறேன் Jack…");
        new Thread(()->{
            try{
                HttpURLConnection con=(HttpURLConnection)new URL(url).openConnection();
                con.setConnectTimeout(8000);con.setReadTimeout(8000);
                con.setRequestProperty("User-Agent","UltronFresh/2.1 (Android)");
                BufferedReader br=new BufferedReader(new InputStreamReader(con.getInputStream(),"UTF-8"));
                StringBuilder sb=new StringBuilder();String line;
                while((line=br.readLine())!=null)sb.append(line);
                br.close();String body=sb.toString();
                handler.post(()->cb.ok(body));
            }catch(Exception e){
                handler.post(()->{action.setText("செய்தது: network error");
                    say("Internet இல்ல Jack, net வந்ததும் மறுபடி கேளுங்க");});
            }
        }).start();
    }
    String weatherText(JSONObject j)throws Exception{
        JSONObject cur=j.getJSONObject("current");
        double temp=cur.getDouble("temperature_2m");int code=cur.getInt("weather_code");
        int rain=j.getJSONObject("daily").getJSONArray("precipitation_probability_max").getInt(0);
        String cond=code==0?"வானம் தெளிவா இருக்கு":code<=3?"மேகமா இருக்கு":
            (code>=51&&code<=67)||(code>=80&&code<=82)?"மழை பெய்யுது":
            code>=95?"இடி மின்னல் மழை":"மேகமா இருக்கு";
        return "திருவள்ளூர்ல இப்போ "+Math.round(temp)+" degree, "+cond+
            ". இன்னைக்கு மழை வாய்ப்பு "+rain+" சதவீதம் Jack";
    }
    void weather(){
        fetch("https://api.open-meteo.com/v1/forecast?latitude=13.1436&longitude=79.9086"+
            "&current=temperature_2m,weather_code&daily=precipitation_probability_max&timezone=Asia%2FKolkata",
            body->{try{say(weatherText(new JSONObject(body)));}
                   catch(Exception e){say("Weather கிடைக்கல Jack");}});
    }
    void currency(String raw){
        String[] p=Commands.parseCurrency(raw);
        fetch("https://api.frankfurter.dev/v1/latest?amount="+p[0]+"&base="+p[1]+"&symbols=INR",
            body->{try{double inr=new JSONObject(body).getJSONObject("rates").getDouble("INR");
                    double amt=Double.parseDouble(p[0]);
                    say((amt==Math.floor(amt)?String.valueOf((long)amt):p[0])+" "+p[2]+
                        " இன்னைக்கு "+Math.round(inr)+" ரூபாய் Jack");}
                   catch(Exception e){say("Rate கிடைக்கல Jack");}});
    }
    void wiki(String raw){
        String topic=Commands.parseWiki(raw);
        if(topic.isEmpty()){say("எதை பத்தி சொல்லணும் Jack?");return;}
        boolean tamil=topic.matches(".*[\\u0B80-\\u0BFF].*");
        String lang=tamil?"ta":"en";
        wikiSummary(lang,topic,()->wikiSearch(lang,topic));
    }
    void wikiSummary(String lang,String title,Runnable fail){
        fetchQuiet("https://"+lang+".wikipedia.org/api/rest_v1/page/summary/"+
            URLEncoder.encode(title.replace(" ","_")),
            body->{try{String ex=new JSONObject(body).optString("extract","");
                    if(ex.isEmpty()){fail.run();return;}
                    if(ex.length()>420)ex=ex.substring(0,420)+"…";
                    say(ex);}
                   catch(Exception e){fail.run();}},
            ()->fail.run());
    }
    void wikiSearch(String lang,String topic){
        fetchQuiet("https://"+lang+".wikipedia.org/w/api.php?action=opensearch&limit=1&format=json&search="+
            URLEncoder.encode(topic),
            body->{try{JSONArray a=new JSONArray(body);
                    JSONArray titles=a.getJSONArray(1);
                    if(titles.length()==0){
                        if(lang.equals("ta"))wikiSearch("en",topic);
                        else say(topic+" பத்தி கிடைக்கல Jack");
                        return;}
                    wikiSummary(lang,titles.getString(0),
                        ()->say(topic+" பத்தி கிடைக்கல Jack"));}
                   catch(Exception e){say("Wikipedia கிடைக்கல Jack");}},
            ()->say("Internet இல்ல Jack, net வந்ததும் மறுபடி கேளுங்க"));
    }
    interface NetFail{void fail();}
    void fetchQuiet(String url,NetCb cb,NetFail fail){
        new Thread(()->{
            try{
                HttpURLConnection con=(HttpURLConnection)new URL(url).openConnection();
                con.setConnectTimeout(8000);con.setReadTimeout(8000);
                con.setRequestProperty("User-Agent","UltronFresh/2.1 (Android)");
                BufferedReader br=new BufferedReader(new InputStreamReader(con.getInputStream(),"UTF-8"));
                StringBuilder sb=new StringBuilder();String line;
                while((line=br.readLine())!=null)sb.append(line);
                br.close();String body=sb.toString();
                handler.post(()->cb.ok(body));
            }catch(Exception e){handler.post(fail::fail);}
        }).start();
    }
    // ---- v11 memory ----
    void memorySave(String raw){
        String txt=Commands.parseMemory(raw);
        if(txt.isEmpty()){say("என்ன ஞாபகம் வச்சுக்கணும் Jack?");return;}
        SharedPreferences sp=getSharedPreferences("u",0);
        String old=sp.getString("memories","");
        sp.edit().putString("memories",old.isEmpty()?txt:old+"\n"+txt).apply();
        say("ஞாபகம் வச்சுக்கிட்டேன் Jack: "+txt);
    }
    void memoryList(){
        String mem=getSharedPreferences("u",0).getString("memories","");
        String note=getSharedPreferences("u",0).getString("note","");
        if(mem.isEmpty()&&note.isEmpty()){say("ஒண்ணும் ஞாபகம் வச்சுக்கல Jack");return;}
        StringBuilder sb=new StringBuilder("ஞாபகம் வச்சிருக்கேன் Jack. ");
        if(!mem.isEmpty())sb.append(mem.replace("\n",". ")).append(". ");
        if(!note.isEmpty())sb.append("Note: ").append(note);
        say(sb.toString());
    }
    void memoryDelete(){
        getSharedPreferences("u",0).edit().remove("memories").apply();
        say("ஞாபகம் எல்லாம் delete பண்ணிட்டேன் Jack");
    }
    void morningBrief(){
        String date=new SimpleDateFormat("EEEE, d MMMM",Locale.ENGLISH).format(new Date());
        Intent bi=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int lvl=bi!=null?bi.getIntExtra(BatteryManager.EXTRA_LEVEL,-1):-1;
        String mem=getSharedPreferences("u",0).getString("memories","");
        String note=getSharedPreferences("u",0).getString("note","");
        StringBuilder head=new StringBuilder("காலை வணக்கம் Jack. இன்னைக்கு "+date+
            ". Battery "+lvl+" சதவீதம். ");
        if(!mem.isEmpty())head.append("ஞாபகம்: ").append(mem.replace("\n",", ")).append(". ");
        if(!note.isEmpty())head.append("Note: ").append(note).append(". ");
        String h=head.toString();
        fetchQuiet("https://api.open-meteo.com/v1/forecast?latitude=13.1436&longitude=79.9086"+
            "&current=temperature_2m,weather_code&daily=precipitation_probability_max&timezone=Asia%2FKolkata",
            body->{try{say(h+weatherText(new JSONObject(body)));}
                   catch(Exception e){say(h);}},
            ()->say(h+"Weather net இல்லாம கிடைக்கல Jack"));
        say("Morning brief தயார் பண்றேன் Jack…");
    }
    protected void onDestroy(){if(rec!=null)rec.destroy();if(tts!=null)tts.shutdown();super.onDestroy();}
}
