package com.thiruvallur.milkassistant;

import android.app.Activity;
import android.app.SearchManager;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.hardware.camera2.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Executes quick commands. Returns Tamil reply; may request confirmation first. */
public class Executor {
    public interface Callback {
        void reply(String tamilText);
        void confirm(String questionTamil, Runnable onYes);
        void needPermission(String permission, String whyTamil);
    }
    final Activity act; final Callback cb;
    static boolean torchOn = false;
    public Executor(Activity a, Callback c) { act = a; cb = c; }

    public void execute(Parser.Cmd cmd) {
        switch (cmd.type) {
            case GREET: cb.reply("சொல்லு Jack"); break;
            case HELP: cb.reply("Jack, app open பண்ண, call பண்ண, WhatsApp message ready பண்ண, torch, volume, alarm, weather, screen tap/scroll எல்லாம் சொல்லலாம். பெரிய வேலைக்கு Agent mode-ல் goal சொல்லுங்க."); break;
            case STOP:
                MilkAccessibilityService.stopped = true; Agent.stop();
                cb.reply("நிறுத்திட்டேன் Jack"); break;
            case OPEN_APP: openApp(cmd.arg1); break;
            case CALL: callByName(cmd.arg1); break;
            case WHATSAPP: whatsapp(cmd.arg1, cmd.arg2); break;
            case TORCH_ON: torch(true); break;
            case TORCH_OFF: torch(false); break;
            case VOLUME_UP: volume(1); break;
            case VOLUME_DOWN: volume(-1); break;
            case VOLUME_FULL: volume(99); break;
            case BRIGHTNESS_UP: brightness(40); break;
            case BRIGHTNESS_DOWN: brightness(-40); break;
            case TIME: cb.reply("இப்போ மணி " + new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date())); break;
            case DATE: cb.reply("இன்று " + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(new Date())); break;
            case BATTERY: {
                Intent i = act.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int lvl = i == null ? -1 : i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                cb.reply(lvl < 0 ? "Battery தெரியல Jack" : "Battery " + lvl + " சதவீதம் Jack");
                break; }
            case WEATHER: weather(); break;
            case ALARM: alarm(cmd.arg1, cmd.arg2); break;
            case NOTE: saveNote(cmd.arg1); break;
            case CALC: calc(cmd.arg1); break;
            case BAG: bag(cmd.arg1); break;
            case SEARCH: {
                Intent i = new Intent(Intent.ACTION_WEB_SEARCH);
                i.putExtra(SearchManager.QUERY, cmd.arg1);
                try { act.startActivity(i); cb.reply(cmd.arg1 + " தேடுறேன் Jack"); }
                catch (Exception e) { openUrl("https://www.google.com/search?q=" + Uri.encode(cmd.arg1)); }
                break; }
            case YOUTUBE: {
                String q = cmd.arg1;
                if (q.isEmpty()) openApp("youtube");
                else { openUrl("https://www.youtube.com/results?search_query=" + Uri.encode(q));
                       cb.reply("YouTube-ல் " + q + " தேடுறேன் Jack"); }
                break; }
            case TAP: screenTap(cmd.arg1, false); break;
            case TYPE_TEXT: screenType(cmd.arg1); break;
            case SCROLL_DOWN: screenScroll(true); break;
            case SCROLL_UP: screenScroll(false); break;
            case BACK: screenBack(); break;
            case READ_SCREEN: {
                MilkAccessibilityService s = MilkAccessibilityService.instance;
                if (s == null) cb.reply("Jack, முதல்ல Settings-ல் Milk Assistant Accessibility ON பண்ணுங்க.");
                else cb.reply(s.readScreenSummary());
                break; }
            default: cb.reply("புரியல Jack. மறுபடி சொல்லுங்க, இல்ல Agent mode-ல் goal-ஆ சொல்லுங்க.");
        }
    }

    void openUrl(String url) {
        try { act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { cb.reply("Open பண்ண முடியல Jack"); }
    }

    public String findPackage(String name) {
        if (name == null || name.isEmpty()) return null;
        String want = name.toLowerCase().replaceAll("[^a-z0-9]", "");
        PackageManager pm = act.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        String best = null; int bestScore = 0;
        for (ApplicationInfo ai : apps) {
            if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            String label = pm.getApplicationLabel(ai).toString().toLowerCase().replaceAll("[^a-z0-9]", "");
            String pkg = ai.packageName.toLowerCase().replaceAll("[^a-z0-9]", "");
            int score = label.equals(want) ? 100 : label.startsWith(want) ? 80
                : label.contains(want) ? 60 : pkg.contains(want) ? 40 : 0;
            if (score > bestScore) { bestScore = score; best = ai.packageName; }
        }
        return bestScore >= 40 ? best : null;
    }

    public boolean openAppByName(String name) {
        String pkg = findPackage(name);
        if (pkg == null) return false;
        Intent i = act.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        act.startActivity(i);
        return true;
    }
    void openApp(String name) {
        if (name.isEmpty()) { cb.reply("எந்த app Jack?"); return; }
        if (openAppByName(name)) cb.reply(name + " open பண்றேன் Jack");
        else cb.reply(name + " app கிடைக்கல Jack");
    }

    static class Contact { String name, number; }
    List<Contact> findContacts(String name) {
        List<Contact> out = new ArrayList<>();
        if (act.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return out;
        String want = name.toLowerCase().replaceAll("[^a-z]", "");
        Cursor c = act.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                         ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null);
        if (c == null) return out;
        Set<String> seen = new HashSet<>();
        while (c.moveToNext()) {
            String n = c.getString(0), num = c.getString(1);
            if (n == null || num == null) continue;
            String flat = n.toLowerCase().replaceAll("[^a-z]", "");
            if (flat.contains(want) || want.contains(flat)) {
                String key = flat + num.replaceAll("[^0-9]", "");
                if (seen.add(key)) { Contact ct = new Contact(); ct.name = n; ct.number = num; out.add(ct); }
            }
        }
        c.close();
        // exact name match wins
        List<Contact> exact = new ArrayList<>();
        for (Contact ct : out) if (ct.name.toLowerCase().replaceAll("[^a-z]", "").equals(want)) exact.add(ct);
        return exact.isEmpty() ? out : exact;
    }

    void callByName(final String name) {
        if (name.isEmpty()) { cb.reply("யாருக்கு call பண்ணணும் Jack?"); return; }
        if (act.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            cb.needPermission(android.Manifest.permission.READ_CONTACTS, "பேர் சொல்லி call பண்ண contacts permission வேணும் Jack");
            return;
        }
        List<Contact> found = findContacts(name);
        if (found.isEmpty()) { cb.reply(name + " contact கிடைக்கல Jack"); return; }
        if (found.size() > 1) {
            StringBuilder sb = new StringBuilder("Jack, " + found.size() + " பேர் இருக்காங்க: ");
            for (int i = 0; i < Math.min(4, found.size()); i++) { if (i > 0) sb.append(", "); sb.append(found.get(i).name); }
            sb.append(". முழு பேர் சொல்லுங்க.");
            cb.reply(sb.toString()); return;
        }
        final Contact ct = found.get(0);
        cb.confirm(ct.name + "-க்கு call பண்ணட்டுமா Jack?", new Runnable() {
            public void run() {
                if (act.checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                    cb.needPermission(android.Manifest.permission.CALL_PHONE, "Call பண்ண phone permission வேணும் Jack");
                    // still open dialer ready
                    act.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + ct.number)));
                    return;
                }
                act.startActivity(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + ct.number)));
                cb.reply(ct.name + "-க்கு call பண்றேன் Jack");
            }
        });
    }

    void whatsapp(String name, String msg) {
        if (act.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            cb.needPermission(android.Manifest.permission.READ_CONTACTS, "WhatsApp-க்கு contacts permission வேணும் Jack");
            return;
        }
        List<Contact> found = findContacts(name);
        if (found.isEmpty()) { cb.reply(name + " contact கிடைக்கல Jack"); return; }
        if (found.size() > 1) { cb.reply("Jack, " + name + " பேர்ல " + found.size() + " பேர் இருக்காங்க. முழு பேர் சொல்லுங்க."); return; }
        String num = found.get(0).number.replaceAll("[^0-9]", "");
        if (num.length() == 10) num = "91" + num;
        String url = "https://wa.me/" + num + (msg.isEmpty() ? "" : "?text=" + Uri.encode(msg));
        openUrl(url);
        cb.reply(found.get(0).name + " WhatsApp ready Jack. Message பார்த்து நீங்களே Send அழுத்துங்க.");
    }

    void torch(boolean on) {
        try {
            CameraManager cm = (CameraManager) act.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { cm.setTorchMode(id, on); torchOn = on;
                    cb.reply(on ? "Torch ON Jack" : "Torch OFF Jack"); return; }
            }
            cb.reply("Torch இல்ல Jack");
        } catch (Exception e) { cb.reply("Torch வேலை செய்யல Jack"); }
    }

    void volume(int dir) {
        AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        if (dir == 99) am.setStreamVolume(AudioManager.STREAM_MUSIC,
            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI);
        else am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
            dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
        cb.reply(dir == 99 ? "சத்தம் full Jack" : dir > 0 ? "சத்தம் கூட்டிட்டேன் Jack" : "சத்தம் குறைச்சிட்டேன் Jack");
    }

    void brightness(int delta) {
        if (!Settings.System.canWrite(act)) {
            cb.reply("Jack, brightness மாத்த Settings-ல் allow பண்ணணும். Settings open பண்றேன்.");
            act.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + act.getPackageName())));
            return;
        }
        try {
            int cur = Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            int next = Math.max(10, Math.min(255, cur + delta));
            Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, next);
            cb.reply(delta > 0 ? "வெளிச்சம் கூட்டிட்டேன் Jack" : "வெளிச்சம் குறைச்சிட்டேன் Jack");
        } catch (Exception e) { cb.reply("Brightness மாத்த முடியல Jack"); }
    }

    void alarm(String h, String m) {
        if (h.isEmpty()) { cb.reply("எத்தனை மணிக்கு alarm Jack?"); return; }
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(h));
        i.putExtra(AlarmClock.EXTRA_MINUTES, m.isEmpty() ? 0 : Integer.parseInt(m));
        i.putExtra(AlarmClock.EXTRA_MESSAGE, "Milk Assistant");
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        try { act.startActivity(i); cb.reply(h + ":" + (m.isEmpty() ? "00" : m) + " alarm வைக்கிறேன் Jack"); }
        catch (Exception e) { cb.reply("Alarm app கிடைக்கல Jack"); }
    }

    void saveNote(String text) {
        if (text.isEmpty()) { cb.reply("என்ன note பண்ணணும் Jack?"); return; }
        SharedPreferences sp = act.getSharedPreferences("milk", Context.MODE_PRIVATE);
        String old = sp.getString("notes", "");
        String stamp = new SimpleDateFormat("d MMM h:mm a", Locale.ENGLISH).format(new Date());
        sp.edit().putString("notes", old + "\n[" + stamp + "] " + text).apply();
        cb.reply("Note பண்ணிட்டேன் Jack: " + text);
    }

    void calc(String expr) {
        try {
            double v = eval(expr);
            String out = v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
            cb.reply(expr.trim() + " = " + out + " Jack");
        } catch (Exception e) { cb.reply("கணக்கு புரியல Jack"); }
    }
    static double eval(String s) {
        s = s.replaceAll("\\s+", "");
        int[] pos = {0};
        double v = parseExpr(s, pos);
        return v;
    }
    static double parseExpr(String s, int[] p) {
        double v = parseTerm(s, p);
        while (p[0] < s.length() && (s.charAt(p[0]) == '+' || s.charAt(p[0]) == '-')) {
            char op = s.charAt(p[0]++); double r = parseTerm(s, p);
            v = op == '+' ? v + r : v - r;
        }
        return v;
    }
    static double parseTerm(String s, int[] p) {
        double v = parseFactor(s, p);
        while (p[0] < s.length() && (s.charAt(p[0]) == '*' || s.charAt(p[0]) == '/')) {
            char op = s.charAt(p[0]++); double r = parseFactor(s, p);
            v = op == '*' ? v * r : v / r;
        }
        return v;
    }
    static double parseFactor(String s, int[] p) {
        if (p[0] < s.length() && s.charAt(p[0]) == '(') { p[0]++; double v = parseExpr(s, p); p[0]++; return v; }
        if (p[0] < s.length() && s.charAt(p[0]) == '-') { p[0]++; return -parseFactor(s, p); }
        int start = p[0];
        while (p[0] < s.length() && (Character.isDigit(s.charAt(p[0])) || s.charAt(p[0]) == '.')) p[0]++;
        return Double.parseDouble(s.substring(start, p[0]));
    }

    void bag(String sqm) {
        try {
            double area = Double.parseDouble(sqm);
            double kg = area * 5.0;               // ~5 kg per sq.m thermoplastic
            double bags = kg / 25.0;              // 25 kg bag
            long bagsRound = (long) Math.ceil(bags);
            long withWastage = (long) Math.ceil(bags * 1.1);
            cb.reply(sqm + " square metre-க்கு " + (long) kg + " kg, அதாவது " + bagsRound
                + " bag Jack. Wastage சேர்த்தா " + withWastage + " bag எடுத்துக்கோங்க.");
        } catch (Exception e) { cb.reply("எத்தனை square metre Jack?"); }
    }

    void weather() {
        new Thread(new Runnable() { public void run() {
            try {
                URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=13.14&longitude=79.91&current=temperature_2m,weather_code");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = r.readLine()) != null) sb.append(line);
                String body = sb.toString();
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"temperature_2m\":([0-9.]+)").matcher(body);
                final String temp = m.find() ? m.group(1) : "?";
                act.runOnUiThread(new Runnable() { public void run() {
                    cb.reply("திருவள்ளூர் வெப்பம் " + temp + " degree Jack"); }});
            } catch (Exception e) {
                act.runOnUiThread(new Runnable() { public void run() {
                    cb.reply("Weather கிடைக்கல Jack, internet check பண்ணுங்க"); }});
            }
        }}).start();
    }

    // ---- accessibility screen actions ----
    void screenTap(final String label, boolean confirmed) {
        MilkAccessibilityService s = MilkAccessibilityService.instance;
        if (s == null) { cb.reply("Jack, முதல்ல Settings-ல் Milk Assistant Accessibility ON பண்ணுங்க."); return; }
        MilkAccessibilityService.stopped = false;
        MilkAccessibilityService.Outcome o = s.tapLabel(label, confirmed);
        if (o.result == MilkAccessibilityService.Result.NEED_CONFIRM) {
            cb.confirm("\"" + o.detail + "\" அழுத்தட்டுமா Jack? இது முக்கியமான button.", new Runnable() {
                public void run() { screenTap(label, true); } });
        } else if (o.result == MilkAccessibilityService.Result.OK) cb.reply(o.detail + " அழுத்திட்டேன் Jack");
        else cb.reply(label + " screen-ல் கிடைக்கல Jack");
    }
    void screenType(String text) {
        MilkAccessibilityService s = MilkAccessibilityService.instance;
        if (s == null) { cb.reply("Jack, முதல்ல Accessibility ON பண்ணுங்க."); return; }
        MilkAccessibilityService.stopped = false;
        MilkAccessibilityService.Outcome o = s.typeText(text);
        if (o.result == MilkAccessibilityService.Result.OK) cb.reply("Type பண்ணிட்டேன் Jack");
        else if (o.result == MilkAccessibilityService.Result.BLOCKED_PASSWORD)
            cb.reply("Jack, இது password / OTP box. அங்க நான் type பண்ண மாட்டேன். நீங்களே போடுங்க.");
        else cb.reply("Jack, முதல்ல text box-ஐ tap பண்ணுங்க, அப்புறம் சொல்லுங்க.");
    }
    void screenScroll(boolean down) {
        MilkAccessibilityService s = MilkAccessibilityService.instance;
        if (s == null) { cb.reply("Jack, முதல்ல Accessibility ON பண்ணுங்க."); return; }
        MilkAccessibilityService.stopped = false;
        MilkAccessibilityService.Outcome o = s.scroll(down);
        cb.reply(o.result == MilkAccessibilityService.Result.OK
            ? (down ? "கீழே scroll பண்ணிட்டேன் Jack" : "மேலே scroll பண்ணிட்டேன் Jack")
            : "Scroll பண்ண முடியல Jack");
    }
    void screenBack() {
        MilkAccessibilityService s = MilkAccessibilityService.instance;
        if (s == null) { cb.reply("Jack, முதல்ல Accessibility ON பண்ணுங்க."); return; }
        MilkAccessibilityService.stopped = false;
        s.back(); cb.reply("Back போயிட்டேன் Jack");
    }
}
