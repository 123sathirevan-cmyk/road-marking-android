package com.thiruvallur.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements JarvisCore.Listener {
    public static final String EXTRA_AUTOSTART_VOICE = "autostart_voice";
    private static final int REQ_PERMISSIONS = 42;

    private TextView statusView;
    private TextView heardView;
    private TextView replyView;
    private TextView permView;
    private TextView voiceView;
    private OrbView orbView;
    private LinesView linesView;
    private EditText typedView;
    private Button continuousBtn;
    private Button wakeBtn;
    private Button ttsSettingsBtn;
    private JarvisCore core;
    private boolean autostartPending = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        core = new JarvisCore(this, this);
        buildUi();
        updatePermLine();
        updateToggleLabels();
        requestNeededPermissions();
        autostartPending = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_AUTOSTART_VOICE, false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(EXTRA_AUTOSTART_VOICE, false)) {
            autostartPending = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Activity in front: service wake listening pauses, activity core listens.
        BubbleService.setActivityForeground(true);
        BubbleService.pauseWake();
        if (linesView != null) linesView.setRunning(true);
        core.resumeListening();
        updatePermLine();
        updateToggleLabels();
        if (autostartPending) {
            autostartPending = false;
            orbView.postDelayed(() -> core.startCommandMode(), 500);
        } else if (core.continuousEnabled() && core.isCommandLoopActive()
                && !core.suppressResumeRestart()) {
            // Returned from WhatsApp/other app after 5s+: resume listening.
            // Within 5s of external launch, do NOT restart (focus stealing).
            orbView.postDelayed(() -> core.startCommandMode(), 600);
        }
    }

    @Override
    protected void onPause() {
        if (linesView != null) linesView.setRunning(false);
        core.pauseListening();
        // Back to background: bubble service resumes wake-word listening.
        BubbleService.setActivityForeground(false);
        BubbleService.resumeWake();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (core != null) core.shutdown();
        super.onDestroy();
    }

    // ---------- JarvisCore.Listener ----------
    @Override public void onStatus(String text) {
        runOnUiThread(() -> statusView.setText(text));
    }

    @Override public void onHeard(String text) {
        runOnUiThread(() -> heardView.setText(text));
    }

    @Override public void onReply(String text) {
        runOnUiThread(() -> replyView.setText(text));
    }

    @Override public void onVoiceChanged(String label, boolean hasTamilVoice) {
        runOnUiThread(() -> {
            voiceView.setText(label);
            voiceView.setTextColor(Color.parseColor(hasTamilVoice ? "#8FB8C9" : "#FFD166"));
            voiceView.setTextSize(hasTamilVoice ? 13 : 15);
            ttsSettingsBtn.setVisibility(hasTamilVoice ? View.GONE : View.VISIBLE);
        });
    }

    @Override public void onOrbState(int state) {
        runOnUiThread(() -> { orbView.setOrbState(state); if (linesView != null) linesView.setState(state); });
    }

    @Override public void onNeedPermissions() {
        runOnUiThread(this::requestNeededPermissions);
    }

    @Override public void onBubbleOnRequest() {
        runOnUiThread(this::turnBubbleOn);
    }

    @Override public void onBubbleOffRequest() {
        runOnUiThread(() -> stopService(new Intent(this, BubbleService.class)));
    }

    // ---------- UI ----------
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

    private TextView makeLabel(String text, int size, String color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(color));
        tv.setTextSize(size);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private void buildUi() {
        FrameLayout frame = new FrameLayout(this);
        linesView = new LinesView(this);
        frame.addView(linesView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        scroll.addView(root);

        root.addView(makeLabel("ULTRON", 34, "#7DF9FF"));
        root.addView(makeLabel("Jack personal assistant — \"Ultron\" சொல்லி கூப்பிடுங்க", 15, "#B9E7F5"));

        orbView = new OrbView(this);
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(dp(160), dp(160));
        orbLp.setMargins(0, dp(20), 0, dp(12));
        orbView.setLayoutParams(orbLp);
        orbView.setOnClickListener(v -> core.toggleCommandMode());
        root.addView(orbView);

        statusView = makeLabel("Ready Jack. Orb தட்டி பேசுங்க.", 19, "#FFFFFF");
        root.addView(statusView);

        heardView = makeLabel("", 19, "#FFD166");
        heardView.setPadding(0, dp(10), 0, 0);
        root.addView(heardView);

        replyView = makeLabel(
                "உதாரணம்: YouTube open pannu, Santhanam anna-ku call pannu, 50 m2 bag evlo",
                18, "#D9F6FF");
        replyView.setPadding(0, dp(8), 0, dp(10));
        root.addView(replyView);

        permView = makeLabel("", 15, "#9BE15D");
        permView.setPadding(0, dp(4), 0, dp(4));
        permView.setOnClickListener(v -> requestNeededPermissions());
        root.addView(permView);

        voiceView = makeLabel(core.voiceLabel(), 13, "#8FB8C9");
        voiceView.setPadding(0, dp(2), 0, dp(6));
        root.addView(voiceView);

        Button mic = makeButton("🎤 பேசுங்க Jack (மறுபடி தட்டினா நிற்கும்)");
        mic.setOnClickListener(v -> core.toggleCommandMode());
        root.addView(mic);

        LinearLayout testRow = new LinearLayout(this);
        testRow.setOrientation(LinearLayout.HORIZONTAL);
        String[][] tests = {{"📷 Instagram", "instagram"}, {"▶ YouTube", "youtube"}, {"🔦 Torch", "torch"}};
        for (String[] test : tests) {
            Button tb = makeButton(test[0]);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, dp(56), 1f);
            tlp.setMargins(dp(3), dp(6), dp(3), dp(6));
            tb.setLayoutParams(tlp);
            tb.setTextSize(14);
            final String key = test[1];
            tb.setOnClickListener(v -> core.testAction(key));
            testRow.addView(tb);
        }
        root.addView(testRow);

        root.addView(makeLabel("✨ Features — தட்டி பாருங்க, அல்லது பேசி சொல்லுங்க", 15, "#7DF9FF"));
        String[][][] chipRows = {
            {{"💬 WhatsApp msg", "whatsapp message"}, {"✉ SMS", "sms message"}, {"⏰ Reminder", "reminder"}},
            {{"📝 Note", "note save"}, {"🔍 Google search", "google search"}, {"🎵 Song", "song"}},
            {{"🔋 Battery", "battery evlo"}, {"☀ Brightness", "brightness up"}, {"📶 WiFi", "wifi"}},
            {{"🧮 கணக்கு", "calc"}, {"✍ Caption ready", "caption ready"}, {"❓ Enna panna mudiyum", "enna panna mudiyum"}},
        };
        for (String[][] row : chipRows) {
            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            for (String[] chip : row) {
                Button cb = makeButton(chip[0]);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(52), 1f);
                clp.setMargins(dp(3), dp(4), dp(3), dp(4));
                cb.setLayoutParams(clp);
                cb.setTextSize(13);
                final String cmd = chip[1];
                cb.setOnClickListener(v -> {
                    if ("whatsapp message".equals(cmd)) {
                        // Direct test: tap must land in WhatsApp.
                        core.testAction("whatsapp");
                    } else if ("sms message".equals(cmd)) {
                        replyView.setText("பேசி சொல்லுங்க Jack: SMS-la Santhanam anna-ku naalaikku varen-nu message pannu");
                        core.toggleCommandMode();
                    } else if ("reminder".equals(cmd)) {
                        replyView.setText("பேசி சொல்லுங்க Jack: reminder 7 mani site poganum");
                        core.toggleCommandMode();
                    } else if ("note save".equals(cmd)) {
                        replyView.setText("பேசி சொல்லுங்க Jack: note save pannu naalaikku material order");
                        core.toggleCommandMode();
                    } else if ("google search".equals(cmd)) {
                        replyView.setText("பேசி சொல்லுங்க Jack: google road marking rate search pannu");
                        core.toggleCommandMode();
                    } else if ("calc".equals(cmd)) {
                        replyView.setText("பேசி சொல்லுங்க Jack: 250 plus 350 evlo");
                        core.toggleCommandMode();
                    } else {
                        core.handleTyped(cmd);
                    }
                });
                chipRow.addView(cb);
            }
            root.addView(chipRow);
        }

        continuousBtn = makeButton("");
        continuousBtn.setOnClickListener(v -> {
            boolean now = !core.continuousEnabled();
            core.prefs().edit().putBoolean(JarvisCore.KEY_CONTINUOUS, now).apply();
            updateToggleLabels();
            if (!now) core.stopCommandLoop(false);
            Toast.makeText(this, now
                    ? "தொடர்ந்து கேக்கும் Jack. நிறுத்த 'நிறுத்து' சொல்லுங்க."
                    : "ஒரு தடவை மட்டும் கேக்கும் Jack.", Toast.LENGTH_LONG).show();
        });
        root.addView(continuousBtn);

        Button bubbleOn = makeButton("🔵 Bubble ON (மேல மிதக்கும்)");
        bubbleOn.setOnClickListener(v -> turnBubbleOn());
        root.addView(bubbleOn);

        wakeBtn = makeButton("");
        wakeBtn.setOnClickListener(v -> {
            boolean now = !core.wakeEnabled();
            core.prefs().edit().putBoolean(JarvisCore.KEY_WAKE, now).apply();
            updateToggleLabels();
            BubbleService.applyWakeSetting();
            Toast.makeText(this, now
                    ? "Wake word ON Jack: வேற app-ல இருந்தாலும் 'Ultron' சொன்னா கேக்கும். Battery கொஞ்சம் use ஆகும்."
                    : "Wake word OFF Jack. Bubble தட்டி பேசலாம்.", Toast.LENGTH_LONG).show();
        });
        root.addView(wakeBtn);

        root.addView(makeLabel(
                "Wake word ON-னா battery கொஞ்சம் அதிகம் use ஆகும் Jack.",
                13, "#8FB8C9"));

        Button bubbleOff = makeButton("Bubble OFF");
        bubbleOff.setOnClickListener(v -> {
            stopService(new Intent(this, BubbleService.class));
            replyView.setText("Bubble off பண்ணிட்டேன் Jack.");
        });
        root.addView(bubbleOff);

        Button voiceBtn = makeButton("🎙 குரல் மாத்து");
        voiceBtn.setOnClickListener(v -> core.cycleVoice());
        root.addView(voiceBtn);

        ttsSettingsBtn = makeButton("⬇ Tamil குரல் download பண்ணுங்க (TTS Settings)");
        ttsSettingsBtn.setVisibility(core.hasTamilVoice() ? View.GONE : View.VISIBLE);
        ttsSettingsBtn.setOnClickListener(v -> core.openTtsSettings());
        root.addView(ttsSettingsBtn);

        Button perms = makeButton("Permission குடுங்க (Mic / Call / Contact)");
        perms.setOnClickListener(v -> requestNeededPermissions());
        root.addView(perms);

        Button contactTest = makeButton("📇 Contact test");
        contactTest.setOnClickListener(v -> {
            int count = core.contactCount();
            if (count < 0) {
                replyView.setText("Jack, Contact permission இல்ல. மேல permission line தட்டி Allow குடுங்க.");
                requestNeededPermissions();
            } else {
                replyView.setText("Contact-ல " + count + " number இருக்கு Jack. "
                        + "இப்போ 'பேர் சொல்லி call pannu'னு பேசி பாருங்க.");
            }
            updatePermLine();
        });
        root.addView(contactTest);

        typedView = new EditText(this);
        typedView.setHint("அல்லது இங்க type பண்ணுங்க: santhanam anna call pannu");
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
                core.handleTyped(text.trim());
            }
        });
        root.addView(doIt);

        frame.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(frame);
    }

    private void updateToggleLabels() {
        if (continuousBtn != null) {
            continuousBtn.setText("🔁 தொடர்ந்து கேள்: "
                    + (core.continuousEnabled() ? "ON" : "OFF"));
        }
        if (wakeBtn != null) {
            wakeBtn.setText("👂 Wake word (Ultron): "
                    + (core.wakeEnabled() ? "ON" : "OFF"));
        }
    }

    private String permMark(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED ? "✓" : "✗";
    }

    private void updatePermLine() {
        if (permView == null) return;
        permView.setText("Mic " + permMark(Manifest.permission.RECORD_AUDIO)
                + "   Call " + permMark(Manifest.permission.CALL_PHONE)
                + "   Contact " + permMark(Manifest.permission.READ_CONTACTS)
                + "   (தட்டினா permission கேக்கும்)");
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
        } else {
            updatePermLine();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updatePermLine();
    }

    private void turnBubbleOn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this)) {
            replyView.setText("Jack, முதல்ல மேல மிதக்க permission குடுங்க. "
                    + "Settings திறக்கும், Ultron ON பண்ணிட்டு திரும்ப வந்து Bubble ON தட்டுங்க.");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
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
        replyView.setText("Bubble ON Jack. சின்ன orb மேல மிதக்கும். "
                + "'Ultron' சொன்னாலும் கேக்கும், orb தட்டினாலும் கேக்கும். "
                + "நீளமா அழுத்தினா bubble மூடும்.");
    }
}
