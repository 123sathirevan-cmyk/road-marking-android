package com.thiruvallur.milkbubble;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.hardware.camera2.*;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.ContactsContract;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
public class Commands {
    public interface Cb { void reply(String text); }
    private static boolean torchOn = false;
    public static void execute(Context c, String raw, Cb cb) {
        String s = raw == null ? "" : raw.trim();
        String low = s.toLowerCase(Locale.US);
        try {
            if (contains(low, "torch", "டார்ச்", "flash")) { torch(c, !contains(low,"off","ஆஃப்")); cb.reply(torchOn ? "Torch ON Jack" : "Torch OFF Jack"); return; }
            if (contains(low, "time", "மணி", "நேரம்")) { cb.reply("இப்போ " + new SimpleDateFormat("h:mm a", Locale.US).format(new Date()) + " Jack"); return; }
            if (contains(low, "date", "தேதி", "இன்னைக்கு")) { cb.reply(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(new Date())); return; }
            if (contains(low, "battery", "பேட்டரி", "charge")) {
                Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                cb.reply("Battery " + (lvl*100/sc) + "% Jack"); return;
            }
            if (contains(low, "weather", "மழை", "வானிலை")) { weather(cb); return; }
            if (contains(low, "whatsapp", "வாட்ஸ்")) { whatsapp(c, s, low, cb); return; }
            if (contains(low, "call", "கால்")) { call(c, s, low, cb); return; }
            if (contains(low, "open", "ஓபன்", "திற")) { openApp(c, s, low, cb); return; }
            cb.reply("புரியல Jack. Try: call Santhosh, open Instagram, torch on, மழை வருமா. இல்ல 'milk-kitayum kelu' தட்டுங்க.");
        } catch (Exception e) { cb.reply("Sorry Jack, mudiyala: " + e.getMessage()); }
    }
    static boolean contains(String s, String... ks) { for (String k: ks) if (s.contains(k)) return true; return false; }
    static String cleanName(String s, String... remove) {
        String r = " " + s.toLowerCase(Locale.US) + " ";
        for (String w : remove) r = r.replace(w, " ");
        return r.replaceAll("\\s+", " ").trim();
    }
    static String[] findContact(Context c, String name) {
        if (name.isEmpty()) return null;
        Cursor cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null);
        String[] best = null; int bestScore = 0;
        if (cur != null) {
            while (cur.moveToNext()) {
                String n = cur.getString(0), num = cur.getString(1);
                if (n == null || num == null) continue;
                String nl = n.toLowerCase(Locale.US);
                int score = nl.equals(name) ? 100 : nl.startsWith(name) ? 90 : nl.contains(name) ? 80 : name.contains(nl) ? 70 : 0;
                // token match
                for (String t : nl.split(" ")) if (t.equals(name)) score = Math.max(score, 95);
                if (score > bestScore) { bestScore = score; best = new String[]{n, num}; }
            }
            cur.close();
        }
        return bestScore >= 70 ? best : null;
    }
    static void call(Context c, String s, String low, Cb cb) {
        String name = cleanName(low, "call","கால்","pannu","பண்ணு","anna","அண்ணா","please");
        String[] ct = findContact(c, name);
        if (ct == null) { cb.reply(name + " contact-la illa Jack"); return; }
        Intent i = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + ct[1].replaceAll("[^0-9+]", "")));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
        cb.reply(ct[0] + "-kku call pannuren Jack");
    }
    static void whatsapp(Context c, String s, String low, Cb cb) {
        // parse: whatsapp [name] [message]
        String rest = cleanName(low, "whatsapp","வாட்ஸ் அப்","வாட்ஸ்","open","ஓபன்","panni","பண்ணி","message","மெசேஜ்","anuppu","அனுப்பு","podu","போடு","la","ல");
        String[] words = rest.split(" ");
        String name = words.length > 0 ? words[0] : "";
        String msg = words.length > 1 ? rest.substring(name.length()).trim() : "hi";
        if (msg.contains("ஹாய்") || msg.contains("hai")) msg = "hi";
        String[] ct = findContact(c, name);
        if (ct == null) { cb.reply(name + " contact-la illa Jack"); return; }
        String num = ct[1].replaceAll("[^0-9]", "");
        if (num.length() == 10) num = "91" + num;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(msg)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
        cb.reply(ct[0] + " WhatsApp chat ready Jack, Send neenga tap pannunga");
    }
    static void openApp(Context c, String s, String low, Cb cb) {
        String name = cleanName(low, "open","ஓபன்","pannu","பண்ணு","திற","app");
        name = name.replace("இன்ஸ்டாகிராம்","instagram").replace("யூடியூப்","youtube")
                   .replace("ரோடு மார்க்கிங்","road marking").replace("போட்டோ","photo");
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ResolveInfo best = null; int bestScore = 0;
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String label = String.valueOf(r.loadLabel(pm)).toLowerCase(Locale.US);
            int score = label.equals(name) ? 100 : label.contains(name) ? 85 : name.contains(label) ? 75 : 0;
            for (String t : label.split(" ")) if (t.equals(name)) score = Math.max(score, 95);
            if (name.equals("photo") && (label.contains("photo") || label.contains("gallery"))) score = 90;
            if (score > bestScore) { bestScore = score; best = r; }
        }
        if (best == null || bestScore < 70) { cb.reply(name + " app kandupidikka mudiyala Jack"); return; }
        Intent i = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
        cb.reply(best.loadLabel(pm) + " open panniten Jack");
    }
    static void torch(Context c, boolean on) throws Exception {
        CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        for (String id : cm.getCameraIdList()) {
            Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            if (flash != null && flash) { cm.setTorchMode(id, on); torchOn = on; return; }
        }
    }
    static void weather(final Cb cb) {
        new Thread(() -> {
            try {
                URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=13.14&longitude=79.91&current=temperature_2m,weather_code&daily=precipitation_probability_max&timezone=Asia%2FKolkata&forecast_days=1");
                HttpURLConnection conn = (HttpURLConnection) u.openConnection(); conn.setConnectTimeout(8000);
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = br.readLine()) != null) sb.append(line);
                String j = sb.toString();
                String temp = extract(j, "\"temperature_2m\":");
                String rain = extract(j, "\"precipitation_probability_max\":[");
                cb.reply("Thiruvallur " + temp + "°C Jack, innikku mazhai vaaippu " + rain + "%");
            } catch (Exception e) { cb.reply("Weather theriyala Jack, internet check pannunga"); }
        }).start();
    }
    static String extract(String j, String key) {
        int i = j.indexOf(key); if (i < 0) return "?";
        int s = i + key.length(), e = s;
        while (e < j.length() && "-0123456789.".indexOf(j.charAt(e)) >= 0) e++;
        return j.substring(s, e);
    }
}
