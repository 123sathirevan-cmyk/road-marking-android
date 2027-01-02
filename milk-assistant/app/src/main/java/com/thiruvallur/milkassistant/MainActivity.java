package com.thiruvallur.milkassistant;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity implements Executor.Callback, Agent.Ui {
    static final int DARK = 0xFF14161C, CARD = 0xFF1E222E, YELLOW = 0xFFF7C948,
        WHITE = 0xFFF5F5F5, MUTED = 0xFFB9C0CC, RED = 0xFFC62828, GREEN = 0xFF2E7D32;
    VoiceEngine voice; Executor executor; Agent agent;
    OrbView orb; TextView status, heard, reply;
    EditText goalBox, keyBox, modelBox;
    LinearLayout confirmBar; TextView confirmText;
    Runnable confirmYes, confirmNo;
    boolean panelMode = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        panelMode = this instanceof PanelActivity;
        executor = new Executor(this, this);
        agent = new Agent(this, this, executor);
        voice = new VoiceEngine(this, new VoiceEngine.Listener() {
            public void onListening() { orb.setListening(true); status.setText("Listening… சொல்லு Jack"); }
            public void onHeard(String t) { heard.setText("Heard: " + t); }
            public void onFinal(String t) {
                orb.setListening(false);
                heard.setText("Heard: " + t);
                handleSpoken(t);
            }
            public void onError(String msg) { orb.setListening(false); status.setText(msg); reply(msg); }
        });
        buildUi();
        if (panelMode) {
            status.setText("சொல்லு Jack");
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                public void run() { startListening(); } }, 600);
        }
    }

    TextView tv(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(8, 6, 8, 6);
        return t;
    }
    Button btn(String text, int bg, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text); b.setTextSize(17); b.setTextColor(bg == YELLOW ? DARK : WHITE);
        b.setBackgroundColor(bg); b.setAllCaps(false);
        b.setPadding(16, 18, 16, 18);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 8, 0, 8); b.setLayoutParams(lp);
        return b;
    }
    LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(CARD); c.setPadding(24, 18, 24, 18);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 12, 0, 12); c.setLayoutParams(lp);
        if (title != null) c.addView(tv(title, 20, YELLOW, true));
        parent.addView(c);
        return c;
    }
    EditText input(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextSize(17); e.setTextColor(WHITE);
        e.setHintTextColor(MUTED); e.setBackgroundColor(0xFF262B38);
        e.setPadding(18, 18, 18, 18);
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 8, 0, 8); e.setLayoutParams(lp);
        return e;
    }

    void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(DARK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 40);
        scroll.addView(root);

        // Header: logo + name
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL); header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        header.addView(logo, new LinearLayout.LayoutParams(120, 120));
        LinearLayout htext = new LinearLayout(this); htext.setOrientation(LinearLayout.VERTICAL);
        htext.addView(tv("Milk Assistant", 26, WHITE, true));
        htext.addView(tv("Safe voice assistant • Tamil + English", 15, MUTED, false));
        header.addView(htext);
        root.addView(header);

        orb = new OrbView(this);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 460);
        orb.setLayoutParams(olp);
        orb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startListening(); } });
        root.addView(orb);
        status = tv("Tap the orb and speak • orb-ஐ tap பண்ணி பேசுங்க", 17, YELLOW, true);
        status.setGravity(Gravity.CENTER); root.addView(status);
        heard = tv("", 16, MUTED, false); root.addView(heard);
        reply = tv("", 18, WHITE, false); root.addView(reply);

        // Confirm bar (hidden until needed)
        confirmBar = new LinearLayout(this);
        confirmBar.setOrientation(LinearLayout.VERTICAL);
        confirmBar.setBackgroundColor(0xFF3A2E12); confirmBar.setPadding(20, 16, 20, 16);
        confirmBar.setVisibility(View.GONE);
        confirmText = tv("", 18, WHITE, true); confirmBar.addView(confirmText);
        LinearLayout crow = new LinearLayout(this); crow.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = btn("YES, do it", GREEN, new View.OnClickListener() {
            public void onClick(View v) { hideConfirm(); if (confirmYes != null) confirmYes.run(); } });
        Button no = btn("NO, stop", RED, new View.OnClickListener() {
            public void onClick(View v) { hideConfirm(); if (confirmNo != null) confirmNo.run();
                else reply("சரி Jack, பண்ணல."); } });
        crow.addView(yes, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        crow.addView(no, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        confirmBar.addView(crow);
        root.addView(confirmBar);

        root.addView(btn("■ STOP", RED, new View.OnClickListener() {
            public void onClick(View v) {
                Agent.stop(); voice.cancel(); orb.setListening(false);
                reply("நிறுத்திட்டேன் Jack");
            } }));

        // Agent mode
        LinearLayout agentCard = card(root, "Agent Mode — goal சொல்லுங்க, நானே step-by-step பண்றேன்");
        agentCard.addView(tv("Example: \"Flipkart-la poi 10000-ku keezha oru mobile venum\"", 15, MUTED, false));
        goalBox = input("Type your goal here (Tamil / English)", false);
        agentCard.addView(goalBox);
        agentCard.addView(btn("🎤 Speak Goal", YELLOW, new View.OnClickListener() {
            public void onClick(View v) { startListening(); } }));
        agentCard.addView(btn("▶ Start Agent", GREEN, new View.OnClickListener() {
            public void onClick(View v) { startAgent(goalBox.getText().toString()); } }));
        agentCard.addView(tv("Safety: Buy / Pay / Send button அழுத்துறதுக்கு முன்னாடி உங்ககிட்ட கேட்பேன். "
            + "Password / OTP screen வந்தா நிறுத்திட்டு உங்ககிட்ட தருவேன். Screenshot எடுக்க மாட்டேன்.", 15, MUTED, false));

        // Gemini key settings
        LinearLayout keyCard = card(root, "Gemini Key (Agent mode-க்கு மட்டும்)");
        keyCard.addView(tv("1) Google AI Studio-ல் free key எடுங்க\n2) இங்க paste பண்ணி Save அழுத்துங்க\n"
            + "Key உங்க phone-ல் மட்டும் இருக்கும். Quick commands-க்கு key வேண்டாம்.", 15, MUTED, false));
        keyBox = input("Paste Gemini API key", true);
        if (!Agent.apiKey(this).isEmpty()) keyBox.setHint("Key saved ✓ (paste new key to change)");
        keyCard.addView(keyBox);
        modelBox = input("Model (default: gemini-3.5-flash-lite, auto-change ஆகும்)", false);
        String savedModel = getSharedPreferences("milk", MODE_PRIVATE).getString("gemini_model", "");
        if (!savedModel.isEmpty()) modelBox.setText(savedModel);
        keyCard.addView(modelBox);
        keyCard.addView(btn("Save Key", YELLOW, new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor e = getSharedPreferences("milk", MODE_PRIVATE).edit();
                String k = keyBox.getText().toString().trim();
                if (!k.isEmpty()) e.putString("gemini_key", k);
                e.putString("gemini_model", modelBox.getText().toString().trim());
                e.apply(); keyBox.setText("");
                keyBox.setHint("Key saved ✓ (paste new key to change)");
                reply("Key save பண்ணிட்டேன் Jack");
            } }));
        keyCard.addView(btn("Open Google AI Studio (get free key)", CARD, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")));
            } }));

        // Permissions, explained one by one
        LinearLayout perm = card(root, "Permissions — ஒவ்வொன்னும் எதுக்கு");
        perm.addView(tv("Mic — நீங்க பேசுறத கேட்க\nContacts — பேர் சொல்லி call / WhatsApp பண்ண\n"
            + "Phone — call பண்ண\nBubble (display over apps) — home screen-ல் சின்ன orb\n"
            + "Accessibility — நீங்க சொன்னா மட்டும் screen tap/scroll/type பண்ண. "
            + "Screen text Agent mode-ல் மட்டும் Gemini-க்கு போகும், screenshot போகாது.", 15, MUTED, false));
        perm.addView(btn("Allow Mic + Contacts + Phone", YELLOW, new View.OnClickListener() {
            public void onClick(View v) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
                    Manifest.permission.POST_NOTIFICATIONS}, 1);
            } }));
        perm.addView(btn("Bubble ON (display over other apps)", YELLOW, new View.OnClickListener() {
            public void onClick(View v) { bubbleOn(); } }));
        perm.addView(btn("Bubble OFF", CARD, new View.OnClickListener() {
            public void onClick(View v) { stopService(new Intent(MainActivity.this, BubbleService.class));
                reply("Bubble OFF Jack"); } }));
        perm.addView(btn("Accessibility ON பண்ண Settings திற", YELLOW, new View.OnClickListener() {
            public void onClick(View v) {
                reply("Jack, Settings-ல் Milk Assistant select பண்ணி ON பண்ணுங்க. Restricted settings கேட்டா App info-ல் allow பண்ணுங்க.");
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } }));

        // Test buttons: button path tested separately from voice path
        LinearLayout test = card(root, "Test Buttons (button வேலை செய்யுதா பாருங்க)");
        test.addView(btn("Test: Open WhatsApp", CARD, new View.OnClickListener() {
            public void onClick(View v) { executor.execute(new Parser.Cmd(Parser.Type.OPEN_APP, "whatsapp")); } }));
        test.addView(btn("Test: Torch ON/OFF", CARD, new View.OnClickListener() {
            public void onClick(View v) {
                executor.execute(new Parser.Cmd(Executor.torchOn ? Parser.Type.TORCH_OFF : Parser.Type.TORCH_ON)); } }));
        test.addView(btn("Test: Time + Battery", CARD, new View.OnClickListener() {
            public void onClick(View v) { executor.execute(new Parser.Cmd(Parser.Type.TIME));
                executor.execute(new Parser.Cmd(Parser.Type.BATTERY)); } }));
        test.addView(btn("Test: Read Screen", CARD, new View.OnClickListener() {
            public void onClick(View v) { executor.execute(new Parser.Cmd(Parser.Type.READ_SCREEN)); } }));

        LinearLayout help = card(root, "Voice Commands — இப்படி சொல்லுங்க");
        help.addView(tv("• \"WhatsApp open pannu\" / \"கேமரா திற\"\n"
            + "• \"Santhosh-ku call pannu\"\n"
            + "• \"WhatsApp-la Milk-ku hi message pannu\" (Send நீங்களே அழுத்தணும்)\n"
            + "• \"Torch on\" • \"சத்தம் full\" • \"மணி என்ன\" • \"வானிலை\"\n"
            + "• \"50 metre bag evvalavu\" • \"6 manikku alarm\"\n"
            + "• \"Tap Search\" • \"Scroll down\" • \"Read screen\" • \"Stop\"\n"
            + "• Agent goal: \"Flipkart-la poi 10000-ku keezha mobile venum\"", 15, MUTED, false));

        if (panelMode) {
            root.addView(btn("Close", CARD, new View.OnClickListener() {
                public void onClick(View v) { finish(); } }));
        }
        setContentView(scroll);
    }

    void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            reply("Jack, mic permission Allow பண்ணுங்க");
            return;
        }
        MilkAccessibilityService.stopped = false;
        voice.stopSpeaking();
        status.setText("Listening… சொல்லு Jack");
        voice.listen();
    }

    void handleSpoken(String text) {
        String low = text.toLowerCase();
        if (Agent.isRunning() && (low.contains("stop") || text.contains("நிறுத்து") || low.contains("nillu"))) {
            Agent.stop(); reply("நிறுத்திட்டேன் Jack"); return;
        }
        Parser.Cmd cmd = Parser.parse(text);
        if (cmd.type == Parser.Type.GOAL) {
            goalBox.setText(cmd.arg1);
            startAgent(cmd.arg1);
            return;
        }
        executor.execute(cmd);
    }

    void startAgent(final String goal) {
        if (goal == null || goal.trim().isEmpty()) { reply("Jack, முதல்ல goal சொல்லுங்க / type பண்ணுங்க."); return; }
        SharedPreferences sp = getSharedPreferences("milk", MODE_PRIVATE);
        if (!sp.getBoolean("agent_notice_agreed", false)) {
            confirm("Jack, Agent mode-ல் screen-ல் இருக்குற வார்த்தைகள் மட்டும் Gemini-க்கு போகும். "
                + "Screenshot போகாது, password போகாது. சரியா?",
                new Runnable() { public void run() {
                    getSharedPreferences("milk", MODE_PRIVATE).edit()
                        .putBoolean("agent_notice_agreed", true).apply();
                    agent.start(goal.trim());
                } },
                new Runnable() { public void run() { reply("சரி Jack, Agent start பண்ணல."); } });
            return;
        }
        agent.start(goal.trim());
    }

    boolean pendingBubble = false;

    void bubbleOn() {
        if (BubbleLogic.decide(Settings.canDrawOverlays(this))
                == BubbleLogic.OPEN_OVERLAY_SETTINGS) {
            pendingBubble = true;
            reply("Jack, Settings திறக்கிறேன் — Milk Assistant-க்கு \"Allow display over other apps\" ON பண்ணிட்டு back வாங்க, Bubble தானா ON ஆகும்.");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4);
        }
        try {
            Intent i = new Intent(this, BubbleService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            reply("Bubble ON Jack. Home screen-ல் வலது பக்கம் orb தெரியும், tap பண்ணி பேசுங்க. Long-press பண்ணா OFF.");
        } catch (Exception e) {
            reply("Jack, Bubble start ஆகல: " + e.getMessage());
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (pendingBubble) {
            pendingBubble = false;
            if (Settings.canDrawOverlays(this)) bubbleOn();
            else reply("Jack, இன்னும் Allow கொடுக்கல. Bubble ON மறுபடி அழுத்தி Allow கொடுங்க.");
        }
    }

    // Executor.Callback + Agent.Ui
    public void reply(final String tamilText) {
        runOnUiThread(new Runnable() { public void run() {
            reply.setText(tamilText); status.setText("Ready");
        } });
        voice.speak(tamilText);
    }
    public void progress(String tamilText) { reply(tamilText); }
    public void finished(String tamilText) { reply(tamilText); }
    public void askUser(String questionTamil) {
        reply(questionTamil);
        status.setText("Jack, பதில் goal box-ல் type பண்ணி Start Agent அழுத்துங்க");
    }
    public void confirm(final String questionTamil, final Runnable onYes) {
        confirm(questionTamil, onYes, null);
    }
    public void confirm(final String questionTamil, final Runnable onYes, final Runnable onNo) {
        runOnUiThread(new Runnable() { public void run() {
            confirmText.setText(questionTamil);
            confirmYes = onYes; confirmNo = onNo;
            confirmBar.setVisibility(View.VISIBLE);
        } });
        voice.speak(questionTamil);
    }
    void hideConfirm() { confirmBar.setVisibility(View.GONE); }
    public void needPermission(String permission, String whyTamil) {
        reply(whyTamil);
        requestPermissions(new String[]{permission}, 3);
    }

    @Override protected void onDestroy() {
        if (voice != null) voice.shutdown();
        super.onDestroy();
    }
}
