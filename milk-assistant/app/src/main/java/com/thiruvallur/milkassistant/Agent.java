package com.thiruvallur.milkassistant;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Agent mode: Jack says a goal, the app navigates step by step.
 * Screen ELEMENT TEXT (never screenshots, never password values) + goal +
 * history go to Gemini with Jack's own API key, only while agent mode runs.
 * Hard safety: confirm before buy/pay/send/delete/call taps; login/OTP
 * screens stop the agent and hand back to Jack; max 25 steps; STOP anytime.
 */
public class Agent {
    public interface Ui {
        void progress(String tamilText);
        void confirm(String questionTamil, Runnable onYes, Runnable onNo);
        void askUser(String questionTamil);
        void finished(String tamilText);
    }
    static volatile boolean running = false;
    public static void stop() { running = false; MilkAccessibilityService.stopped = true; }
    public static boolean isRunning() { return running; }

    final Activity act; final Ui ui; final Executor executor;
    String goal; List<String> history = new ArrayList<>();
    int step = 0;
    static final int MAX_STEPS = 25;

    public Agent(Activity a, Ui u, Executor e) { act = a; ui = u; executor = e; }

    public static String apiKey(Context c) {
        return c.getSharedPreferences("milk", Context.MODE_PRIVATE).getString("gemini_key", "");
    }
    public static String model(Context c) {
        String m = c.getSharedPreferences("milk", Context.MODE_PRIVATE).getString("gemini_model", "");
        return m.isEmpty() ? ModelFallback.DEFAULT_MODEL : m;
    }

    public void start(String goalText) {
        goal = LoginGuard.cleanGoal(goalText);
        MilkAccessibilityService svc = MilkAccessibilityService.instance;
        if (svc == null) { ui.finished("Jack, Agent mode-க்கு முதல்ல Settings-ல் Milk Assistant Accessibility ON பண்ணுங்க."); return; }
        if (apiKey(act).isEmpty()) {
            ui.finished("Jack, Agent mode-க்கு உங்க சொந்த Gemini key வேணும். Google AI Studio-ல் free-ஆ key எடுத்து, கீழே இருக்குற box-ல் paste பண்ணுங்க. Quick commands key இல்லாமயே வேலை செய்யும்.");
            return;
        }
        running = true; MilkAccessibilityService.stopped = false;
        step = 0; history.clear();
        ui.progress("சரி Jack, ஆரம்பிக்கிறேன்: " + goal);
        new Thread(new Runnable() { public void run() { loop(); } }).start();
    }

    void loop() {
        final String targetApp = LoginGuard.targetAppFromGoal(goal);
        boolean openedTarget = false;
        int ownScreenWaits = 0;
        while (running && step < MAX_STEPS) {
            final MilkAccessibilityService svc = MilkAccessibilityService.instance;
            if (svc == null) { finish("Accessibility OFF ஆயிடுச்சு Jack, நிறுத்திட்டேன்."); return; }
            String pkgNow = svc.currentPackage();
            // Never evaluate our own screen: open the goal's app first.
            if (LoginGuard.OWN_PACKAGE.equals(pkgNow)) {
                if (!targetApp.isEmpty() && !openedTarget) {
                    openedTarget = true;
                    post(new Runnable() { public void run() {
                        if (!executor.openAppByName(targetApp))
                            ui.progress(targetApp + " app கிடைக்கல Jack, வேற வழி பாக்குறேன்");
                    }});
                    sleep(3000);
                    continue;
                }
                if (ownScreenWaits < 3) { ownScreenWaits++; sleep(1500); continue; }
                // Still on our screen with no known target: let Gemini pick open_app
                // with an empty element list (our UI text is never sent).
            } else {
                ownScreenWaits = 0;
                if (svc.looksLikeLoginOrOtp()) {
                    finish("Jack, இது login / OTP screen. இங்க நான் நிறுத்திட்டேன் — நீங்களே போடுங்க. முடிச்சதும் மறுபடி goal சொல்லுங்க.");
                    return;
                }
                // Login prompt with close/skip: dismiss and keep going.
                if (svc.dismissLoginPrompt()) { sleep(1500); continue; }
            }
            step++;
            final List<MilkAccessibilityService.El> els = svc.elementList();
            final String pkg = svc.currentPackage();
            String prompt = buildPrompt(pkg, els);
            JSONObject action;
            try {
                action = callGemini(prompt);
            } catch (final Exception e) {
                finish("Jack, Gemini connect ஆகல: " + friendlyError(e) + " Key சரியா, internet இருக்கான்னு பாருங்க.");
                return;
            }
            if (!running) { finish("நிறுத்திட்டேன் Jack"); return; }
            final String kind = action.optString("action", "ask");
            final String say = action.optString("say_tamil", "");
            if (!say.isEmpty()) post(new Runnable() { public void run() { ui.progress(say); } });
            history.add("step " + step + ": " + action.toString());

            if (kind.equals("done")) {
                finish(say.isEmpty() ? "முடிஞ்சிடுச்சு Jack" : say);
                return;
            } else if (kind.equals("ask")) {
                final String q = action.optString("question_tamil", say);
                running = false;
                post(new Runnable() { public void run() { ui.askUser(q); } });
                return;
            } else if (kind.equals("open_app")) {
                final String app = action.optString("app", "");
                post(new Runnable() { public void run() {
                    if (!executor.openAppByName(app)) ui.progress(app + " app கிடைக்கல Jack, வேற வழி பாக்குறேன்");
                }});
                sleep(2500);
            } else if (kind.equals("tap")) {
                int id = action.optInt("element_id", -1);
                MilkAccessibilityService.El el = find(els, id);
                if (el == null) { history.add("tap failed: no element " + id); sleep(800); continue; }
                final String lab = el.text.isEmpty() ? el.desc : el.text;
                if (el.password) { finish("Jack, அது password box. நான் தொட மாட்டேன்."); return; }
                if (Parser.isDangerousLabel(lab)) {
                    final MilkAccessibilityService.El target = el;
                    final boolean[] answered = {false}; final boolean[] yes = {false};
                    post(new Runnable() { public void run() {
                        ui.confirm("Jack, \"" + lab + "\" அழுத்தட்டுமா? இது முக்கியமான button.",
                            new Runnable() { public void run() { synchronized (answered) { yes[0] = true; answered[0] = true; answered.notifyAll(); } } },
                            new Runnable() { public void run() { synchronized (answered) { yes[0] = false; answered[0] = true; answered.notifyAll(); } } });
                    }});
                    synchronized (answered) {
                        long end = System.currentTimeMillis() + 120000;
                        while (!answered[0] && running && System.currentTimeMillis() < end) {
                            try { answered.wait(1000); } catch (InterruptedException ignored) {}
                        }
                    }
                    if (!yes[0]) { finish("சரி Jack, \"" + lab + "\" அழுத்தல. நிறுத்திட்டேன்."); return; }
                    svc.tapElement(target, true);
                } else {
                    svc.tapElement(el, false);
                }
                sleep(2200);
            } else if (kind.equals("type")) {
                int id = action.optInt("element_id", -1);
                String text = action.optString("text", "");
                MilkAccessibilityService.El el = find(els, id);
                if (el == null) { history.add("type failed: no element " + id); sleep(800); continue; }
                if (el.password) { finish("Jack, அது password / OTP box. நான் type பண்ண மாட்டேன்."); return; }
                svc.typeInto(el, text);
                sleep(1500);
            } else if (kind.equals("scroll_down")) { svc.scroll(true); sleep(1500); }
            else if (kind.equals("scroll_up")) { svc.scroll(false); sleep(1500); }
            else if (kind.equals("back")) { svc.back(); sleep(1500); }
            else if (kind.equals("wait")) { sleep(2500); }
            else { history.add("unknown action " + kind); sleep(800); }
        }
        if (running) finish("Jack, " + MAX_STEPS + " step முடிஞ்சிடுச்சு. இன்னும் முடியலன்னா மறுபடி goal சொல்லுங்க, இங்க இருந்து தொடர்றேன்.");
        running = false;
    }

    MilkAccessibilityService.El find(List<MilkAccessibilityService.El> els, int id) {
        for (MilkAccessibilityService.El e : els) if (e.id == id) return e;
        return null;
    }
    void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }
    void post(Runnable r) { act.runOnUiThread(r); }
    void finish(final String msg) {
        running = false;
        post(new Runnable() { public void run() { ui.finished(msg); } });
    }
    String friendlyError(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (m.contains("400")) return "key தப்பா இருக்கலாம் (400). Key சரியா paste பண்ணீங்களான்னு பாருங்க.";
        if (m.contains("401")) return "key சரியில்ல (401). புது key எடுத்து paste பண்ணுங்க.";
        if (m.contains("403")) return "key allow ஆகல (403). AI Studio-ல் key enable ஆயிருக்கான்னு பாருங்க.";
        if (m.contains("429")) return "free limit முடிஞ்சிடுச்சு, கொஞ்ச நேரம் கழிச்சு try பண்ணுங்க (429).";
        if (m.contains("404")) return "எந்த model-ம் இந்த key-க்கு கிடைக்கல (404).";
        return m;
    }

    String buildPrompt(String pkg, List<MilkAccessibilityService.El> els) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are a careful phone-navigation agent for Jack, a Tamil-speaking road-marking contractor in Tamil Nadu.\n");
        sb.append("GOAL (Jack's words, Tamil/English mix): ").append(goal).append("\n");
        sb.append("Current app package: ").append(pkg).append("\n");
        sb.append("Step ").append(step).append(" of ").append(MAX_STEPS).append(". History:\n");
        for (String h : history) sb.append(h).append("\n");
        sb.append("Screen elements (id | text | description | class | clickable | editable):\n");
        for (MilkAccessibilityService.El e : els) {
            sb.append(e.id).append(" | ").append(trunc(e.text, 80)).append(" | ")
              .append(trunc(e.desc, 60)).append(" | ").append(e.cls)
              .append(e.clickable ? " | clickable" : "").append(e.editable ? " | editable" : "")
              .append(e.password ? " | PASSWORD" : "").append("\n");
        }
        sb.append("\nReply with ONE JSON object only, no markdown:\n");
        sb.append("{\"action\":\"tap|type|scroll_down|scroll_up|back|open_app|wait|ask|done\",");
        sb.append("\"element_id\":0,\"text\":\"for type\",\"app\":\"for open_app\",");
        sb.append("\"say_tamil\":\"short progress update in simple Tamil script for Jack\",");
        sb.append("\"question_tamil\":\"for ask, in simple Tamil\"}\n");
        sb.append("Rules: Work step by step toward the goal (e.g. open the shopping app, tap search, type the query, use sort/filter for budget if present, scroll results, then READ OUT top options with prices in say_tamil and use ask to let Jack choose). ");
        sb.append("If the goal is ambiguous (brand, budget, size), use ask instead of guessing. ");
        sb.append("NEVER tap Buy/Pay/Place order/Checkout/Delete/Uninstall/Send/Call buttons yourself; the app will confirm with Jack, but prefer ask before reaching them. ");
        sb.append("NEVER type passwords, OTP, PIN, card or UPI details. A Login button or login prompt is NOT a stop: ignore it, tap close/skip if present, and continue the goal without logging in. Only if an actual password/OTP input blocks the goal, use ask to hand back to Jack. ");
        sb.append("If the needed app is not open, use open_app with its common English name. If results are shown, summarise the best 3 options with prices in say_tamil, then ask which one Jack wants. ");
        sb.append("Use done only when the goal is fully reached or options have been read out and Jack chose.");
        return sb.toString();
    }
    static String trunc(String s, int n) {
        if (s == null) return "";
        s = s.replace("\n", " ");
        return s.length() > n ? s.substring(0, n) : s;
    }

    static class GeminiException extends Exception {
        final int code;
        GeminiException(int code, String msg) { super(msg); this.code = code; }
    }

    JSONObject callGemini(String prompt) throws Exception {
        String configured = model(act);
        List<String> models = ModelFallback.candidates(configured);
        Exception last = null;
        for (String m : models) {
            try {
                JSONObject r = callModel(prompt, m);
                if (!m.equals(configured)) {
                    // Fallback worked: remember it so next runs go straight there.
                    act.getSharedPreferences("milk", Context.MODE_PRIVATE).edit()
                        .putString("gemini_model", m).apply();
                    final String msg = "Jack, " + m + " model connect ஆயிடுச்சு, தொடர்றேன்.";
                    post(new Runnable() { public void run() { ui.progress(msg); } });
                }
                return r;
            } catch (GeminiException e) {
                last = e;
                if (!ModelFallback.shouldFallback(e.code)) throw e;
                // 404: this model is not available for Jack's key; try next.
            }
        }
        throw last != null ? last : new Exception("Gemini connect ஆகல");
    }

    JSONObject callModel(String prompt, String modelName) throws Exception {
        String key = apiKey(act);
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
            + URLEncoder.encode(modelName, "UTF-8") + ":generateContent";
        JSONObject part = new JSONObject(); part.put("text", prompt);
        JSONObject content = new JSONObject(); content.put("parts", new JSONArray().put(part));
        JSONObject gen = new JSONObject();
        gen.put("temperature", 0.2); gen.put("responseMimeType", "application/json");
        JSONObject body = new JSONObject();
        body.put("contents", new JSONArray().put(content));
        body.put("generationConfig", gen);

        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000); c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("x-goog-api-key", key);
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes("UTF-8")); os.close();
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        String resp = readAll(in);
        if (code < 200 || code >= 300) throw new GeminiException(code, "HTTP " + code + " " + trunc(resp, 200));
        JSONObject root = new JSONObject(resp);
        String text = root.getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
        int a = text.indexOf('{'), b = text.lastIndexOf('}');
        if (a < 0 || b < a) throw new Exception("Bad reply from Gemini");
        return new JSONObject(text.substring(a, b + 1));
    }
    static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = r.readLine()) != null) sb.append(line);
        return sb.toString();
    }
}
