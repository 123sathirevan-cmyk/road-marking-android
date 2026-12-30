package com.thiruvallur.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    public static final String EXTRA_AUTOSTART_VOICE = "autostart_voice";
    private static final int REQ_PERMISSIONS = 42;

    private TextView statusView;
    private TextView heardView;
    private TextView replyView;
    private TextView orbView;
    private EditText typedView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer recognizer;
    private boolean greeted = false;
    private boolean torchOn = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        initTts();
        requestNeededPermissions();
        if (getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_AUTOSTART_VOICE, false)) {
            orbView.postDelayed(this::startListening, 700);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(EXTRA_AUTOSTART_VOICE, false)) {
            orbView.postDelayed(this::startListening, 500);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#073B5A"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(2, Color.parseColor("#00D4FF"));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#04121F"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("MILK JARVIS");
        title.setTextColor(Color.parseColor("#7DF9FF"));
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Jack sir personal assistant");
        sub.setTextColor(Color.parseColor("#B9E7F5"));
        sub.setTextSize(15);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        orbView = new TextView(this);
        orbView.setText("\uD83C\uDFA4");
        orbView.setTextSize(52);
        orbView.setGravity(Gravity.CENTER);
        GradientDrawable orbBg = new GradientDrawable();
        orbBg.setShape(GradientDrawable.OVAL);
        orbBg.setColor(Color.parseColor("#0077B6"));
        orbBg.setStroke(dp(4), Color.parseColor("#7DF9FF"));
        orbView.setBackground(orbBg);
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(dp(150), dp(150));
        orbLp.setMargins(0, dp(24), 0, dp(16));
        orbView.setLayoutParams(orbLp);
        orbView.setOnClickListener(v -> startListening());
        root.addView(orbView);

        statusView = new TextView(this);
        statusView.setText("Ready Jack sir. Mic தட்டி பேசுங்க.");
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(19);
        statusView.setGravity(Gravity.CENTER);
        root.addView(statusView);

        heardView = new TextView(this);
        heardView.setText("");
        heardView.setTextColor(Color.parseColor("#FFD166"));
        heardView.setTextSize(16);
        heardView.setGravity(Gravity.CENTER);
        heardView.setPadding(0, dp(10), 0, 0);
        root.addView(heardView);

        replyView = new TextView(this);
        replyView.setText("உதாரணம்: YouTube open pannu, 50 m2 bag evlo, time enna");
        replyView.setTextColor(Color.parseColor("#D9F6FF"));
        replyView.setTextSize(16);
        replyView.setGravity(Gravity.CENTER);
        replyView.setPadding(0, dp(8), 0, dp(10));
        root.addView(replyView);

        Button mic = makeButton("\uD83C\uDFA4 பேசுங்க Jack sir");
        mic.setOnClickListener(v -> startListening());
        root.addView(mic);

        Button bubbleOn = makeButton("\uD83D\uDD35 Bubble ON (மேல மிதக்கும்)");
        bubbleOn.setOnClickListener(v -> turnBubbleOn());
        root.addView(bubbleOn);

        Button bubbleOff = makeButton("Bubble OFF");
        bubbleOff.setOnClickListener(v -> {
            stopService(new Intent(this, BubbleService.class));
            reply("Bubble off பண்ணிட்டேன் Jack sir.");
        });
        root.addView(bubbleOff);

        Button perms = makeButton("Permission குடுங்க (Mic / Call / Contact)");
        perms.setOnClickListener(v -> requestNeededPermissions());
        root.addView(perms);

        typedView = new EditText(this);
        typedView.setHint("அல்லது இங்க type பண்ணுங்க: youtube open pannu");
        typedView.setTextColor(Color.WHITE);
        typedView.setHintTextColor(Color.parseColor("#8FB8C9"));
        typedView.setTextSize(16);
        LinearLayout.LayoutParams typeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        typeLp.setMargins(0, dp(14), 0, dp(4));
        typedView.setLayoutParams(typeLp);
        root.addView(typedView);

        Button doIt = makeButton("செய்");
        doIt.setOnClickListener(v -> {
            String text = typedView.getText() == null ? "" : typedView.getText().toString();
            if (!text.trim().isEmpty()) {
                handleCommand(text.trim());
            }
        });
        root.addView(doIt);

        setContentView(scroll);
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int result = tts.setLanguage(new Locale("ta", "IN"));
                if (result == TextToSpeech.LANG_MISSING_DATA
                        || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                tts.setSpeechRate(0.95f);
                ttsReady = true;
            }
        });
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
        }
    }

    private void reply(String text) {
        statusView.setText("Ready Jack sir");
        replyView.setText(text);
        speak(text);
    }

    private void requestNeededPermissions() {
        List<String> needed = new ArrayList<>();
        String[] wanted = {
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS
        };
        for (String p : wanted) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                needed.add(p);
            }
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
        }
    }

    private void turnBubbleOn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this)) {
            reply("Jack sir, முதல்ல மேல மிதக்க permission குடுங்க. "
                    + "Settings திறக்கும், Milk Jarvis ON பண்ணிட்டு திரும்ப வாங்க.");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(this, "Overlay permission settings திறக்க முடியல",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
        Intent service = new Intent(this, BubbleService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        reply("Bubble ON Jack sir. சின்ன வட்டம் மேல மிதக்கும். "
                + "அதை தட்டினா நான் கேப்பேன். நீளமா அழுத்தினா bubble மூடும்.");
    }

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestNeededPermissions();
            reply("Mic permission குடுங்க Jack sir, அப்புறம் பேசலாம்.");
            return;
        }
        if (!greeted) {
            greeted = true;
            speak("வணக்கம் Jack sir, நான் உங்க assistant, என்ன செய்யணும்?");
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("இந்த phone-ல voice கேக்கும் service இல்ல Jack sir. "
                    + "Google app update பண்ணி பாருங்க, அல்லது type பண்ணுங்க.");
            return;
        }
        if (recognizer != null) {
            recognizer.destroy();
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                statusView.setText("\uD83D\uDFE2 கேக்குறேன் Jack sir, பேசுங்க...");
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float rmsdB) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() {
                statusView.setText("புரிஞ்சுக்குறேன்...");
            }
            @Override public void onError(int error) {
                statusView.setText("Ready Jack sir");
                replyView.setText("சரியா கேக்கல Jack sir. Mic தட்டி மறுபடி பேசுங்க.");
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    handleCommand(matches.get(0));
                } else {
                    reply("சரியா கேக்கல Jack sir. மறுபடி பேசுங்க.");
                }
            }
            @Override public void onPartialResults(Bundle partialResults) { }
            @Override public void onEvent(int eventType, Bundle params) { }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            reply("Voice start ஆகல Jack sir. மறுபடி mic தட்டுங்க.");
        }
    }

    private List<Double> numbersIn(String text) {
        List<Double> numbers = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(text);
        while (m.find()) {
            try {
                numbers.add(Double.parseDouble(m.group()));
            } catch (Exception ignored) {
            }
        }
        return numbers;
    }

    private boolean has(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private void handleCommand(String raw) {
        String heard = raw == null ? "" : raw.trim();
        heardView.setText("கேட்டது: " + heard);
        String t = heard.toLowerCase(Locale.ROOT);
        t = t.replaceFirst("^(hey\\s+)?(jarvis|milk|ஜார்விஸ்|மில்க்)[,\\s]+", "");

        if (has(t, "bubble off", "bubble close", "பபுள் ஆஃப்", "வட்டம் மூடு")) {
            stopService(new Intent(this, BubbleService.class));
            reply("Bubble off பண்ணிட்டேன் Jack sir.");
            return;
        }
        if (has(t, "bubble on", "பபுள் ஆன்")) {
            turnBubbleOn();
            return;
        }
        if (has(t, "youtube", "யூடியூப்", "யூட்யூப்")) {
            openApp("YouTube", "com.google.android.youtube", "https://www.youtube.com");
            return;
        }
        if (has(t, "whatsapp", "வாட்ஸ்அப்", "வாட்சப்")) {
            openApp("WhatsApp", "com.whatsapp", "https://www.whatsapp.com");
            return;
        }
        if (has(t, "instagram", "இன்ஸ்டாகிராம்", "insta")) {
            openApp("Instagram", "com.instagram.android", "https://www.instagram.com");
            return;
        }
        if (has(t, "chrome", "browser", "குரோம்")) {
            openApp("Chrome", "com.android.chrome", "https://www.google.com");
            return;
        }
        if (has(t, "selfie", "செல்ஃபி", "செல்பி", "photo edu", "போட்டோ எடு")) {
            doSelfieCountdown();
            return;
        }
        if (has(t, "alarm", "அலாரம்") && !numbersIn(t).isEmpty()) {
            doAlarm(t);
            return;
        }
        if (has(t, "camera", "கேமரா")) {
            try {
                startActivity(new Intent(MediaStore.ACTION_IMAGE_CAPTURE));
                reply("Camera திறந்துட்டேன் Jack sir.");
            } catch (Exception e) {
                reply("Camera திறக்க முடியல Jack sir.");
            }
            return;
        }
        if (has(t, "settings", "செட்டிங்ஸ்")) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                reply("Settings திறந்துட்டேன் Jack sir.");
            } catch (Exception e) {
                reply("Settings திறக்க முடியல Jack sir.");
            }
            return;
        }
        if (has(t, "play store", "playstore", "பிளே ஸ்டோர்")) {
            openApp("Play Store", "com.android.vending", "https://play.google.com/store");
            return;
        }
        if (has(t, "maps", "map", "மேப்", "வழி")) {
            openApp("Maps", "com.google.android.apps.maps", "https://maps.google.com");
            return;
        }
        if (has(t, "gmail", "mail", "ஜிமெயில்", "மெயில்")) {
            openApp("Gmail", "com.google.android.gm", "https://mail.google.com");
            return;
        }
        if (has(t, "drive", "டிரைவ்")) {
            openApp("Drive", "com.google.android.apps.docs", "https://drive.google.com");
            return;
        }
        if (has(t, "calculator", "கால்குலேட்டர்")) {
            openApp("Calculator", "com.google.android.calculator", null);
            return;
        }
        if (has(t, "clock", "alarm", "அலாரம்", "கடிகாரம்")) {
            try {
                Intent i = new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS);
                startActivity(i);
                reply("Clock திறந்துட்டேன் Jack sir.");
            } catch (Exception e) {
                openApp("Clock", "com.google.android.deskclock", null);
            }
            return;
        }
        if (has(t, "torch", "flash", "டார்ச்", "விளக்கு")) {
            boolean turnOn = !has(t, "off", "ஆஃப்", "அணை");
            setTorch(turnOn);
            return;
        }
        if (has(t, "volume", "sound", "சத்தம்", "வால்யூம்")) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                if (has(t, "full", "max", "முழு", "ஃபுல்")) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC,
                            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                            AudioManager.FLAG_SHOW_UI);
                    reply("Volume full பண்ணிட்டேன் Jack sir.");
                } else if (has(t, "mute", "silent", "அமைதி", "ம்யூட்")) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, 0,
                            AudioManager.FLAG_SHOW_UI);
                    reply("Volume mute பண்ணிட்டேன் Jack sir.");
                } else {
                    int dir = has(t, "down", "குறை", "கம்மி")
                            ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE;
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir,
                            AudioManager.FLAG_SHOW_UI);
                    reply(dir == AudioManager.ADJUST_RAISE
                            ? "சத்தம் கூட்டிட்டேன் Jack sir."
                            : "சத்தம் குறைச்சுட்டேன் Jack sir.");
                }
            }
            return;
        }
        if (has(t, "time", "நேரம்", "மணி")) {
            String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
            reply("இப்போ நேரம் " + time + " Jack sir.");
            return;
        }
        if (has(t, "date", "today", "தேதி", "இன்னைக்கு")) {
            String date = new SimpleDateFormat("d MMMM yyyy, EEEE", Locale.ENGLISH)
                    .format(new Date());
            reply("இன்னைக்கு " + date + " Jack sir.");
            return;
        }
        if (has(t, "call", "phone pannu", "கால்", "போன் பண்ணு", "கூப்பிடு")) {
            doCall(heard, t);
            return;
        }
        if (has(t, "quotation", "quote", "கொட்டேஷன்", "மொத்தம்")) {
            List<Double> nums = numbersIn(t);
            if (nums.size() >= 2) {
                double area = nums.get(0);
                double rate = nums.get(1);
                double total = area * rate;
                reply(String.format(Locale.US,
                        "%.0f m², rate %.0f. மொத்தம் %.0f ரூபாய். "
                                + "Advance பாதி %.0f, balance %.0f Jack sir.",
                        area, rate, total, total / 2, total / 2));
            } else {
                reply("Quotation-க்கு m²-ம் rate-ம் சொல்லுங்க Jack sir. "
                        + "உதாரணம்: quotation 100 rate 350.");
            }
            return;
        }
        if (has(t, "bag", "பை", "மெட்டீரியல்", "material", "m2", "m²")) {
            List<Double> nums = numbersIn(t);
            if (!nums.isEmpty()) {
                double area = nums.get(0);
                double kg = area * 5;
                double bags = Math.ceil(kg / 25);
                reply(String.format(Locale.US,
                        "%.0f m²-க்கு %.0f kg வேணும். அது %.0f bag Jack sir. "
                                + "Wastage-க்கு ஒரு bag extra வச்சுக்கோங்க.",
                        area, kg, bags));
            } else {
                reply("எத்தனை m²-னு சொல்லுங்க Jack sir. உதாரணம்: 50 m2 bag evlo.");
            }
            return;
        }
        if (has(t, "வணக்கம்", "hello", "hi", "ஹாய்")) {
            reply("வணக்கம் Jack sir, என்ன செய்யணும்?");
            return;
        }
        reply("மன்னிச்சுக்கோங்க Jack sir, அது இன்னும் எனக்கு தெரியாது. "
                + "YouTube open pannu, bag கணக்கு, call, time மாதிரி சொல்லி பாருங்க.");
    }

    private void doSelfieCountdown() {
        reply("சரி Jack sir, selfie ready. மூணு...");
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> speak("ரெண்டு..."), 1000);
        handler.postDelayed(() -> speak("ஒண்ணு..."), 2000);
        handler.postDelayed(() -> {
            speak("Smile Jack sir!");
            try {
                Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                i.putExtra("android.intent.extras.CAMERA_FACING", 1);
                i.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
                i.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
                startActivity(i);
                replyView.setText("Front camera திறந்துட்டேன் Jack sir, "
                        + "photo button தட்டுங்க.");
            } catch (Exception e) {
                reply("Camera திறக்க முடியல Jack sir.");
            }
        }, 3000);
    }

    private void doAlarm(String t) {
        List<Double> nums = numbersIn(t);
        int hour = nums.get(0).intValue();
        int minute = nums.size() > 1 ? nums.get(1).intValue() : 0;
        if (has(t, "pm", "மாலை", "இரவு", "night") && hour < 12) {
            hour += 12;
        }
        if (hour > 23 || minute > 59) {
            reply("Alarm நேரம் சரியா சொல்லுங்க Jack sir. உதாரணம்: alarm 7 mani.");
            return;
        }
        try {
            Intent i = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
            i.putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour);
            i.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute);
            i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "Milk Jarvis");
            i.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
            startActivity(i);
            reply(String.format(Locale.US, "Alarm %d:%02d வச்சுட்டேன் Jack sir.",
                    hour, minute));
        } catch (Exception e) {
            reply("Alarm வைக்க முடியல Jack sir.");
        }
    }

    private void openApp(String name, String pkg, String fallbackUrl) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                reply(name + " திறந்துட்டேன் Jack sir.");
                return;
            }
        } catch (Exception ignored) {
        }
        if (fallbackUrl != null) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)));
                reply(name + " browser-ல திறந்துட்டேன் Jack sir.");
                return;
            } catch (Exception ignored) {
            }
        }
        reply(name + " app இந்த phone-ல இல்ல Jack sir.");
    }

    private void doCall(String heard, String lower) {
        String digits = heard.replaceAll("[^0-9+]", "");
        String number = null;
        if (digits.replace("+", "").length() >= 10) {
            number = digits;
        } else if (checkSelfPermission(Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
            number = findContactNumber(lower);
        }
        if (number == null || number.isEmpty()) {
            reply("யாருக்கு call பண்ணணும்னு பேரோ number-ஓ சொல்லுங்க Jack sir. "
                    + "Contact permission இருந்தா பேர் சொன்னாலே போதும்.");
            return;
        }
        try {
            Intent call;
            if (checkSelfPermission(Manifest.permission.CALL_PHONE)
                    == PackageManager.PERMISSION_GRANTED) {
                call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number));
            } else {
                call = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number));
            }
            startActivity(call);
            reply("Call போடுறேன் Jack sir.");
        } catch (Exception e) {
            reply("Call போட முடியல Jack sir.");
        }
    }

    private String findContactNumber(String lowerCommand) {
        String[] stop = {"call", "phone", "pannu", "கால்", "போன்", "பண்ணு", "கூப்பிடு",
                "ku", "க்கு", "sir", "please"};
        String query = lowerCommand;
        for (String s : stop) {
            query = query.replace(s, " ");
        }
        query = query.trim();
        if (query.length() < 2) {
            return null;
        }
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + query + "%"},
                    null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    private void setTorch(boolean on) {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cm == null || cm.getCameraIdList().length == 0) {
                reply("Torch இல்ல Jack sir.");
                return;
            }
            String cameraId = cm.getCameraIdList()[0];
            cm.setTorchMode(cameraId, on);
            torchOn = on;
            reply(on ? "Torch ON Jack sir." : "Torch OFF Jack sir.");
        } catch (CameraAccessException | IllegalArgumentException e) {
            reply("Torch மாத்த முடியல Jack sir.");
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        super.onDestroy();
    }
}
