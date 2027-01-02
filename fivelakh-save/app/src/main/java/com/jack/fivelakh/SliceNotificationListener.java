package com.jack.fivelakh;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashSet;

/** Reads bank notifications and queues parsed events for the WebView UI.
 *  Fixes vs v1.9:
 *  - reads title + text + bigText + subText + textLines + summaryText together
 *    (v1.9 used bigText OR text, losing whichever held the balance);
 *  - title read as CharSequence (v1.9 getString could return null);
 *  - dedupe only an EXACT repeat (same notification key + post time + content),
 *    not "same amount+balance within 2 minutes" which dropped real updates;
 *  - event id is deterministic, so a repost of the same notification is
 *    recognised by the UI's processedIds instead of creating a duplicate. */
public class SliceNotificationListener extends NotificationListenerService {
    public static final String PREFS = "slice_auto";

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null) return;
            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (sp.getBoolean("paused", false)) return;
            Notification n = sbn.getNotification();
            if (n == null || n.extras == null) return;
            Bundle ex = n.extras;

            String title = cs(ex.getCharSequence(Notification.EXTRA_TITLE));
            LinkedHashSet<String> parts = new LinkedHashSet<>();
            addPart(parts, cs(ex.getCharSequence(Notification.EXTRA_TEXT)));
            addPart(parts, cs(ex.getCharSequence(Notification.EXTRA_BIG_TEXT)));
            addPart(parts, cs(ex.getCharSequence(Notification.EXTRA_SUB_TEXT)));
            addPart(parts, cs(ex.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)));
            CharSequence[] lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) for (CharSequence l : lines) addPart(parts, cs(l));
            StringBuilder sb = new StringBuilder();
            for (String part : parts) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(part);
            }
            String text = sb.toString();

            BankParser.Result r = BankParser.parse(sbn.getPackageName(), title, text);
            if (!r.isBank) return;

            long postTime = sbn.getPostTime() > 0 ? sbn.getPostTime() : System.currentTimeMillis();
            String contentKey = sbn.getPackageName() + "|" + title + "|" + text;
            String id = "n" + postTime + "_" + Math.abs(contentKey.hashCode());

            // Exact-repeat suppression only.
            String lastKey = sp.getString("lastContentKey", "");
            long lastPost = sp.getLong("lastPostTime", 0);
            if (contentKey.equals(lastKey) && postTime == lastPost) return;

            JSONArray pending;
            try { pending = new JSONArray(sp.getString("pending", "[]")); }
            catch (Exception e) { pending = new JSONArray(); }
            for (int i = 0; i < pending.length(); i++) {
                JSONObject o = pending.optJSONObject(i);
                if (o != null && id.equals(o.optString("id"))) return; // already queued
            }

            JSONObject ev = new JSONObject();
            ev.put("id", id);
            ev.put("time", postTime);
            ev.put("type", r.type);
            ev.put("bank", r.bank);
            ev.put("source", "notification");
            if (r.hasAmount) ev.put("amount", r.amount);
            if (r.hasBalance) ev.put("balance", r.balance);
            pending.put(ev);
            while (pending.length() > 200) pending.remove(0);

            SharedPreferences.Editor ed = sp.edit();
            ed.putString("pending", pending.toString());
            ed.putString("lastContentKey", contentKey);
            ed.putLong("lastPostTime", postTime);
            ed.putLong("lastTime", postTime);
            ed.putString("lastType", r.type);
            ed.putString("lastBank", r.bank);
            if (r.hasAmount) ed.putFloat("lastAmount", (float) r.amount);
            if (r.hasBalance) ed.putFloat("lastBalance", (float) r.balance);
            ed.apply();
        } catch (Exception ignored) {
        }
    }

    private static String cs(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    private static void addPart(LinkedHashSet<String> set, String s) {
        if (s != null && !s.isEmpty()) set.add(s);
    }
}
