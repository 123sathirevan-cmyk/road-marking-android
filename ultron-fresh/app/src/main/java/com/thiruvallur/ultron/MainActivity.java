package com.thiruvallur.ultron;
import android.Manifest; import android.app.*; import android.content.*; import android.content.pm.PackageManager;
import android.database.Cursor; import android.hardware.camera2.*; import android.media.AudioManager;
import android.net.Uri; import android.os.*; import android.provider.*; import android.speech.*;
import android.speech.tts.*; import android.view.*; import android.widget.*;
import java.net.URLEncoder; import java.text.SimpleDateFormat; import java.util.*;

public class MainActivity extends Activity {
    OrbView orb; LinesView lines; TextView status,heard,action,perm,voiceLine;
    Button micBtn,bubbleBtn,voiceBtn,dlBtn;
    SpeechRecognizer rec; TextToSpeech tts; boolean ttsReady=false,listening=false,executed=false;
    List<Voice> taVoices=new ArrayList<>(); int voiceIdx=0;
    Handler handler=new Handler(Looper.getMainLooper()); String lastPartial="";
    Runnable partialExec;

    protected void onCreate(Bundle b){
        super.onCreate(b);
        FrameLayout root=new FrameLayout(this); root.setBackgroundColor(0xFF04121E);
        lines=new LinesView(this); root.addView(lines);
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL); col.setPadding(40,30,40,30);
        ScrollView sv=new ScrollView(this); sv.addView(col); root.addView(sv);
        TextView title=tv("ULTRON",34,0xFF67E8F9,true); col.addView(title);
        col.addView(tv("Jack personal assistant — mic தட்டி பேசுங்க",15,0xFFCBD5E1,false));
        orb=new OrbView(this); LinearLayout.LayoutParams ol=new LinearLayout.LayoutParams(420,420);
        ol.gravity=Gravity.CENTER_HORIZONTAL; orb.setLayoutParams(ol); col.addView(orb);
        orb.setOnClickListener(v->toggleListen());
        status=tv("Ready Jack. Mic தட்டி பேசுங்க.",18,0xFFFFFFFF,false); col.addView(status);
        heard=tv("கேட்டது: —",16,0xFFFBBF24,false); col.addView(heard);
        action=tv("செய்தது: —",16,0xFFA7F3D0,false); col.addView(action);
        perm=tv("",14,0xFF86EFAC,false); col.addView(perm);
        voiceLine=tv("குரல்: …",13,0xFF94A3B8,false); col.addView(voiceLine);
        micBtn=btn("🎤 பேசுங்க JACK"); micBtn.setOnClickListener(v->toggleListen()); col.addView(micBtn);
        bubbleBtn=btn("🔵 BUBBLE ON (மேல மிதக்கும்)"); bubbleBtn.setOnClickListener(v->bubbleOn()); col.addView(bubbleBtn);
        Button off=btn("BUBBLE OFF"); off.setOnClickListener(v->{stopService(new Intent(this,BubbleService.class));say("Bubble off Jack");}); col.addView(off);
        voiceBtn=btn("🎙 குரல் மாத்து"); voiceBtn.setOnClickListener(v->cycleVoice()); col.addView(voiceBtn);
        dlBtn=btn("⬇ Tamil குரல் download (TTS Settings)"); dlBtn.setVisibility(View.GONE);
        dlBtn.setOnClickListener(v->{try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}}); col.addView(dlBtn);
        setContentView(root);
        requestPerms(); initTts(); updatePerm();
        if(getIntent()!=null&&getIntent().getBooleanExtra("listen",false)) handler.postDelayed(this::startListen,600);
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);
        if(i.getBooleanExtra("listen",false))handler.postDelayed(this::startListen,400);}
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
            say("மற்ற app மேல காட்டு permission ON பண்ணுங்க Jack");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
            return;}
        startForegroundService(new Intent(this,BubbleService.class)); say("Bubble on Jack");}
    // ---- TTS ----
    void initTts(){tts=new TextToSpeech(this,st->{
        if(st!=TextToSpeech.SUCCESS){voiceLine.setText("குரல்: TTS இல்ல");return;}
        ttsReady=true; tts.setLanguage(new Locale("ta","IN")); tts.setPitch(1.05f); tts.setSpeechRate(0.95f);
        taVoices.clear();
        if(tts.getVoices()!=null)for(Voice v:tts.getVoices()){
            String lang=v.getLocale().getLanguage();
            if(lang.equals("ta")&&!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))taVoices.add(v);}
        String saved=getSharedPreferences("u",0).getString("voice","");
        for(int i=0;i<taVoices.size();i++)if(taVoices.get(i).getName().equals(saved))voiceIdx=i;
        applyVoice(false);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){runOnUiThread(()->setState(2));}
            public void onDone(String id){runOnUiThread(()->{if(!listening)setState(0);});}
            public void onError(String id){runOnUiThread(()->setState(0));}});
    });}
    void applyVoice(boolean sample){
        if(taVoices.isEmpty()){voiceLine.setText("⚠ Tamil குரல் இல்ல Jack — download பண்ணுங்க");dlBtn.setVisibility(View.VISIBLE);return;}
        dlBtn.setVisibility(View.GONE);
        Voice v=taVoices.get(voiceIdx%taVoices.size());
        if(tts.setVoice(v)==TextToSpeech.SUCCESS){
            voiceLine.setText("குரல்: Tamil ✓ "+v.getName());
            getSharedPreferences("u",0).edit().putString("voice",v.getName()).apply();}
        if(sample)say("வணக்கம் Jack, இந்த குரல் நல்லா இருக்கா?");}
    void cycleVoice(){if(taVoices.isEmpty()){say("Tamil குரல் இல்ல Jack");return;}
        voiceIdx=(voiceIdx+1)%taVoices.size();applyVoice(true);}
    void say(String s){action.setText("செய்தது: "+s);status.setText(s);
        if(ttsReady)tts.speak(s,TextToSpeech.QUEUE_FLUSH,null,"u1");}
    void setState(int s){orb.setState(s);lines.setState(s);}
    // ---- Listening: tap once ----
    void toggleListen(){if(listening)stopListen();else startListen();}
    void startListen(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPerms();return;}
        if(!SpeechRecognizer.isRecognitionAvailable(this)){say("Voice recognition இல்ல Jack");return;}
        if(rec!=null)rec.destroy();
        rec=SpeechRecognizer.createSpeechRecognizer(this);
        executed=false;lastPartial="";
        rec.setRecognitionListener(new RecognitionListener(){
            public void onReadyForSpeech(Bundle p){listening=true;setState(1);status.setText("🟢 கேக்குறேன் Jack, பேசுங்க...");}
            public void onBeginningOfSpeech(){}
            public void onRmsChanged(float r){}
            public void onBufferReceived(byte[] b){}
            public void onEndOfSpeech(){}
            public void onError(int e){listening=false;
                if(!executed&&!lastPartial.isEmpty()&&!Commands.route(lastPartial).equals("unknown")){execute(lastPartial);return;}
                setState(0);status.setText("Ready Jack. Mic தட்டி பேசுங்க.");}
            public void onResults(Bundle r){
                listening=false;ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if(m==null||m.isEmpty()){setState(0);return;}
                String best=m.get(0);
                for(String alt:m)if(!Commands.route(alt).equals("unknown")){best=alt;break;}
                heard.setText("கேட்டது: "+best); execute(best);}
            public void onPartialResults(Bundle r){
                ArrayList<String> m=r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if(m==null||m.isEmpty())return;
                String p=m.get(0); heard.setText("கேட்டது: "+p);
                if(p.equals(lastPartial))return; lastPartial=p;
                if(partialExec!=null)handler.removeCallbacks(partialExec);
                if(!Commands.route(p).equals("unknown")){
                    partialExec=()->{if(!executed&&listening){listening=false;try{rec.cancel();}catch(Exception ignored){}execute(p);}};
                    handler.postDelayed(partialExec,1500);}}
            public void onEvent(int t,Bundle p){}
        });
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ta-IN");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
        rec.startListening(i);
    }
    void stopListen(){listening=false;if(rec!=null)rec.cancel();setState(0);
        status.setText("Ready Jack. Mic தட்டி பேசுங்க.");}
    // ---- Execute ----
    void execute(String raw){
        if(executed)return; executed=true;
        if(partialExec!=null)handler.removeCallbacks(partialExec);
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
            case "time": say("இப்போ நேரம் "+new SimpleDateFormat("h:mm a",Locale.ENGLISH).format(new Date())+" Jack");break;
            case "date": say("இன்னைக்கு "+new SimpleDateFormat("EEEE, d MMMM yyyy",Locale.ENGLISH).format(new Date())+" Jack");break;
            case "bag": {double m=Commands.firstNumber(raw); if(m<0){say("எத்தனை m2 Jack?");break;}
                double kg=m*5,bags=Math.ceil(kg/25); say((int)m+" m2-க்கு "+(int)kg+" kg, "+(int)bags+" bag வேணும் Jack");break;}
            case "quotation": {double[] v=Commands.numbers(raw); if(v.length<2){say("m2-ம் rate-ம் சொல்லுங்க Jack");break;}
                double tot=v[0]*v[1]; say("மொத்தம் "+(int)tot+" ரூபாய், advance "+(int)(tot/2)+", balance "+(int)(tot/2)+" Jack");break;}
            case "calc": calc(raw,n);break;
            case "caption": caption();break;
            case "note": note(raw,n);break;
            case "search": search(raw,false);break;
            case "youtube_search": search(raw,true);break;
            case "help": say("App open, call, WhatsApp message, torch, volume, selfie, alarm, battery, bag கணக்கு, caption எல்லாம் பண்ணுவேன் Jack");break;
            default: say("புரியல Jack, மறுபடி சொல்லுங்க");break;
        }}catch(Exception e){action.setText("செய்தது: error "+e.getMessage());say("முடியல Jack");}
        setState(0);
    }
    void openApp(String pkg,String web,String msg){
        Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
        if(i!=null){i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}
        else startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(web)));
        say(msg);}
    void whatsapp(String raw){
        String[] pm=Commands.parseMessage(raw);
        if(pm!=null){
            String num=findContact(pm[0]);
            if(num!=null){
                String url="https://wa.me/"+num.replaceAll("[^0-9]","")+"?text="+URLEncoder.encode(pm[1]);
                startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
                say(pm[0]+"-க்கு message ready Jack, Send தட்டுங்க");return;}
            Intent s=new Intent(Intent.ACTION_SEND);s.setType("text/plain");
            s.setPackage("com.whatsapp");s.putExtra(Intent.EXTRA_TEXT,pm[1]);
            try{startActivity(s);say("யாருக்குனு select பண்ணி Send தட்டுங்க Jack");return;}
            catch(Exception ignored){}
        }
        openApp("com.whatsapp","https://wa.me","WhatsApp திறக்குறேன் Jack");}
    String findContact(String name){
        if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return null;
        String want=name.replace(" ","");
        Cursor c=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null);
        if(c==null)return null; String best=null;int bestScore=0;
        while(c.moveToNext()){
            String dn=c.getString(0),num=c.getString(1); if(dn==null||num==null)continue;
            String cand=dn.toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");
            int score=0;
            if(cand.equals(want))score=100; else if(cand.startsWith(want))score=80;
            else if(cand.contains(want))score=60; else if(want.length()>3&&cand.contains(want.substring(0,4)))score=30;
            if(score>bestScore){bestScore=score;best=num;}}
        c.close(); return bestScore>=30?best:null;}
    void call(String raw){
        String digits=raw.replaceAll("[^0-9]","");
        String num=digits.length()>=10?digits:null;
        if(num==null){String n=Commands.normalize(raw).replace("call","").replace("pannu","").trim();
            num=findContact(n);}
        if(num==null){say("அந்த பேர் contact-ல இல்ல Jack");return;}
        if(checkSelfPermission(Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED){requestPerms();return;}
        startActivity(new Intent(Intent.ACTION_CALL,Uri.parse("tel:"+num)));say("Call பண்றேன் Jack");}
    void torch(boolean on){
        try{CameraManager cm=(CameraManager)getSystemService(CAMERA_SERVICE);
            for(String id:cm.getCameraIdList()){
                Boolean f=cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if(f!=null&&f){cm.setTorchMode(id,on);break;}}
            say(on?"Torch on Jack":"Torch off Jack");}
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
        say("Battery "+lvl+"% Jack");}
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
    protected void onDestroy(){if(rec!=null)rec.destroy();if(tts!=null)tts.shutdown();super.onDestroy();}
}
