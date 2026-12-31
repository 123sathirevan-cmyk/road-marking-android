package com.thiruvallur.milkbubble;
import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import java.util.*;
// Small popup panel over other apps — NOT full app, NOT Muse app.
public class PanelActivity extends Activity {
    private TextView heard, reply;
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private String lastHeard = "";
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // small floating panel look
        Window w = getWindow();
        w.setLayout((int)(getResources().getDisplayMetrics().widthPixels * 0.92),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        w.setBackgroundDrawableResource(android.R.color.transparent);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 36);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(8, 24, 42)); bg.setCornerRadius(48);
        bg.setStroke(3, Color.rgb(64, 224, 255));
        root.setBackground(bg);

        LinearLayout top = new LinearLayout(this);
        TextView title = tv("🥛 milk — சொல்லுங்க Jack", 20, Color.rgb(120,240,255), true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(title);
        Button close = btn("✕");
        close.setOnClickListener(v -> finish());
        top.addView(close);
        root.addView(top);

        heard = tv("கேட்டது: —", 16, Color.rgb(255, 220, 130), false); root.addView(heard);
        reply = tv("Mic தட்டி பேசுங்க Jack", 17, Color.WHITE, false); root.addView(reply);

        Button mic = btn("🎤 பேசுங்க / SPEAK");
        mic.setOnClickListener(v -> listen());
        root.addView(mic);
        Button ask = btn("💬 milk-kitayum kelu / milk-கிட்டயும் கேளு");
        ask.setOnClickListener(v -> shareToMilk());
        root.addView(ask);
        TextView hint = tv("call Santhosh • open Instagram • WhatsApp Milk hi • torch on • மழை வருமா • time", 13, Color.LTGRAY, false);
        root.addView(hint);
        setContentView(root);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(new Locale("ta", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
                    tts.setLanguage(new Locale("en", "IN"));
                // pick female Tamil voice if available
                try {
                    for (android.speech.tts.Voice v : tts.getVoices()) {
                        String n = v.getName().toLowerCase(Locale.US);
                        if (v.getLocale().getLanguage().equals("ta") && n.contains("tac")) { tts.setVoice(v); break; }
                    }
                } catch (Exception ignored) {}
                tts.setPitch(1.15f); tts.setSpeechRate(0.95f);
            }
        });
        // auto-listen when panel opens from bubble tap
        new Handler(Looper.getMainLooper()).postDelayed(this::listen, 500);
    }
    private void listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { reply.setText("Mic recognition illa Jack"); return; }
        if (sr != null) { try { sr.destroy(); } catch (Exception ignored) {} }
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) { reply.setText("🟢 கேக்குறேன் Jack, பேசுங்க…"); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onError(int e) {
                if (!lastHeard.isEmpty()) { run(lastHeard); }
                else reply.setText("கேக்கல Jack, mic மறுபடி தட்டுங்க");
            }
            public void onResults(Bundle r) {
                ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) run(list.get(0));
            }
            public void onPartialResults(Bundle r) {
                ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) { lastHeard = list.get(0); heard.setText("கேட்டது: " + lastHeard); }
            }
            public void onEvent(int t, Bundle p) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        lastHeard = "";
        sr.startListening(i);
    }
    private void run(String text) {
        lastHeard = text;
        heard.setText("கேட்டது: " + text);
        Commands.execute(this, text, r -> runOnUiThread(() -> {
            reply.setText(r);
            if (tts != null) tts.speak(r, TextToSpeech.QUEUE_FLUSH, null, "milk");
        }));
    }
    private void shareToMilk() {
        String q = lastHeard.isEmpty() ? "Jack kekuraaru" : lastHeard;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain"); send.putExtra(Intent.EXTRA_TEXT, q);
        // try Muse package first
        android.content.pm.PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String label = String.valueOf(r.loadLabel(pm)).toLowerCase(Locale.US);
            if (label.equals("muse") || r.activityInfo.packageName.contains("muse")) {
                send.setPackage(r.activityInfo.packageName);
                try { startActivity(send); return; } catch (Exception ignored) { send.setPackage(null); }
            }
        }
        startActivity(Intent.createChooser(send, "milk-kitayum kelu"));
    }
    @Override protected void onDestroy() {
        if (sr != null) sr.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(0, 10, 0, 10); return t;
    }
    private Button btn(String s) {
        Button b = new Button(this); b.setText(s); b.setTextSize(16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 10, 0, 0); b.setLayoutParams(lp); return b;
    }
}
