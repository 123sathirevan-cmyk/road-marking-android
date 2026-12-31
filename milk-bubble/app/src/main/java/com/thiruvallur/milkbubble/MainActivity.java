package com.thiruvallur.milkbubble;
import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;
public class MainActivity extends Activity {
    private TextView status;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 64, 48, 48);
        root.setBackgroundColor(Color.rgb(6, 18, 32));
        sv.addView(root);

        TextView title = tv("🥛 MILK", 40, Color.rgb(120,240,255), true);
        title.setGravity(Gravity.CENTER); root.addView(title);
        TextView sub = tv("Tap bubble → small panel angaye varum, pesunga\nகுமிழியைத் தட்டுங்க → சின்ன panel அங்கேயே வரும்", 17, Color.WHITE, false);
        sub.setGravity(Gravity.CENTER); root.addView(sub);

        BubbleView orb = new BubbleView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(280, 280);
        op.gravity = Gravity.CENTER_HORIZONTAL; op.setMargins(0, 32, 0, 32);
        orb.setLayoutParams(op);
        orb.setOnClickListener(v -> startActivity(new Intent(this, PanelActivity.class)));
        root.addView(orb);

        status = tv("", 16, Color.rgb(160,230,255), false);
        status.setGravity(Gravity.CENTER); root.addView(status);

        Button on = btn("🔵 BUBBLE ON / குமிழி ON");
        on.setOnClickListener(v -> bubbleOn()); root.addView(on);
        Button off = btn("BUBBLE OFF / குமிழி OFF");
        off.setOnClickListener(v -> { stopService(new Intent(this, BubbleService.class)); refresh(); });
        root.addView(off);
        Button open = btn("🥛 PANEL OPEN / panel திற");
        open.setOnClickListener(v -> startActivity(new Intent(this, PanelActivity.class))); root.addView(open);

        TextView note = tv("\nBubble-a drag panni nagathalam. Long-press panna bubble off aagum.\nகுமிழியை இழுத்து நகர்த்தலாம். நீண்ட நேரம் அழுத்தினால் off ஆகும்.", 14, Color.LTGRAY, false);
        note.setGravity(Gravity.CENTER); root.addView(note);
        setContentView(sv);
        requestPermissions(new String[]{"android.permission.RECORD_AUDIO","android.permission.CALL_PHONE","android.permission.READ_CONTACTS","android.permission.POST_NOTIFICATIONS"}, 1);
    }
    @Override protected void onResume() { super.onResume(); refresh(); }
    private void refresh() {
        boolean perm = Settings.canDrawOverlays(this);
        status.setText("Bubble: " + (BubbleService.running ? "ON ✓" : "OFF") +
            " | மேல காட்டு permission: " + (perm ? "✓" : "✗ (BUBBLE ON தட்டுங்க)"));
    }
    private void bubbleOn() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "\"மற்ற app மேல காட்டு\" ON pannitu thirumba vaanga Jack", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
            return;
        }
        Intent i = new Intent(this, BubbleService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        Toast.makeText(this, "Milk Bubble ON ✓ Home screen ponga Jack", Toast.LENGTH_SHORT).show();
        new Handler(Looper.getMainLooper()).postDelayed(this::refresh, 600);
    }
    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(0, 12, 0, 12); return t;
    }
    private Button btn(String s) {
        Button b = new Button(this); b.setText(s); b.setTextSize(17);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 14, 0, 0); b.setLayoutParams(lp); return b;
    }
}
