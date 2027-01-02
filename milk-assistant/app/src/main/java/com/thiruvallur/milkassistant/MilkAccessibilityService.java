package com.thiruvallur.milkassistant;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * Screen actions ONLY when Jack commands them by voice/button.
 * Safety: no screenshots, nothing leaves the phone, password/OTP fields are
 * never read or typed into, dangerous taps need Jack's confirmation first.
 */
public class MilkAccessibilityService extends AccessibilityService {
    public static MilkAccessibilityService instance;
    public static volatile boolean stopped = false;

    @Override public void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { /* no passive reading */ }
    @Override public void onInterrupt() { }
    @Override public boolean onUnbind(android.content.Intent i) { instance = null; return super.onUnbind(i); }

    public enum Result { OK, NOT_FOUND, NEED_CONFIRM, BLOCKED_PASSWORD, STOPPED, NO_SERVICE }
    public static class Outcome {
        public Result result; public String detail = "";
        Outcome(Result r, String d) { result = r; detail = d; }
    }

    static LoginGuard.Field fieldOf(AccessibilityNodeInfo n) {
        CharSequence hint = null;
        try { hint = n.getHintText(); } catch (Exception ignored) {}
        String label = (n.getText() == null ? "" : n.getText()) + " " +
            (n.getContentDescription() == null ? "" : n.getContentDescription()) + " " +
            (hint == null ? "" : hint);
        int inputType = 0;
        try { inputType = n.getInputType(); } catch (Exception ignored) {}
        return new LoginGuard.Field(n.isEditable(), n.isPassword(), inputType, label);
    }
    /** Only a real editable password/OTP/PIN field counts — plain text
        containing those words (e.g. our own safety note) never does. */
    static boolean isPasswordNode(AccessibilityNodeInfo n) {
        return n != null && LoginGuard.isSensitiveField(fieldOf(n));
    }
    public boolean isOwnWindow() {
        return LoginGuard.OWN_PACKAGE.equals(currentPackage());
    }

    void collect(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || out.size() > 600) return;
        out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), out, depth + 1);
    }
    List<AccessibilityNodeInfo> allNodes() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) collect(root, out, 0);
        return out;
    }
    static String labelOf(AccessibilityNodeInfo n) {
        CharSequence t = n.getText();
        if (t != null && t.length() > 0) return t.toString();
        CharSequence d = n.getContentDescription();
        return d == null ? "" : d.toString();
    }

    public Outcome tapLabel(String label, boolean confirmed) {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        String want = label.trim().toLowerCase();
        AccessibilityNodeInfo best = null; int bestScore = -1;
        for (AccessibilityNodeInfo n : allNodes()) {
            if (isPasswordNode(n)) continue;
            String lab = labelOf(n).trim().toLowerCase();
            if (lab.isEmpty()) continue;
            int score = lab.equals(want) ? 3 : lab.startsWith(want) ? 2 : lab.contains(want) ? 1 : -1;
            if (score > bestScore && (n.isClickable() || n.getParent() != null)) { bestScore = score; best = n; }
        }
        if (best == null) return new Outcome(Result.NOT_FOUND, label);
        String found = labelOf(best);
        if (!confirmed && Parser.isDangerousLabel(found))
            return new Outcome(Result.NEED_CONFIRM, found);
        AccessibilityNodeInfo target = best;
        while (target != null && !target.isClickable()) target = target.getParent();
        if (target == null) target = best;
        boolean ok = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return new Outcome(ok ? Result.OK : Result.NOT_FOUND, found);
    }

    public Outcome typeText(String text) {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        AccessibilityNodeInfo focused = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null) return new Outcome(Result.NOT_FOUND, "No text box selected. Tap the box first.");
        if (isPasswordNode(focused))
            return new Outcome(Result.BLOCKED_PASSWORD, "Password / OTP box. I will not type there.");
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
        return new Outcome(ok ? Result.OK : Result.NOT_FOUND, text);
    }

    public Outcome scroll(boolean down) {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        for (AccessibilityNodeInfo n : allNodes()) {
            if (n.isScrollable()) {
                boolean ok = n.performAction(down
                    ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                if (ok) return new Outcome(Result.OK, down ? "down" : "up");
            }
        }
        return new Outcome(Result.NOT_FOUND, "Nothing to scroll");
    }

    public Outcome back() {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        boolean ok = performGlobalAction(GLOBAL_ACTION_BACK);
        return new Outcome(ok ? Result.OK : Result.NOT_FOUND, "back");
    }

    /** Spoken summary of visible labels. Password fields are skipped, nothing is stored or sent. */
    public String readScreenSummary() {
        List<String> labels = new ArrayList<>();
        for (AccessibilityNodeInfo n : allNodes()) {
            if (isPasswordNode(n)) continue;
            String lab = labelOf(n).trim();
            if (lab.length() >= 2 && lab.length() <= 60 && !labels.contains(lab)) labels.add(lab);
            if (labels.size() >= 12) break;
        }
        if (labels.isEmpty()) return "Screen-ல் படிக்க ஒன்றும் இல்லை Jack.";
        StringBuilder sb = new StringBuilder("Screen-ல் இருக்கு: ");
        for (int i = 0; i < labels.size(); i++) { if (i > 0) sb.append(", "); sb.append(labels.get(i)); }
        return sb.toString();
    }

    // ---- Agent mode: element list (text only, no screenshots) ----
    public static class El {
        public int id; public String text=""; public String desc=""; public String cls="";
        public boolean clickable, editable, password; public android.graphics.Rect bounds=new android.graphics.Rect();
        public AccessibilityNodeInfo node;
    }
    public java.util.List<El> elementList() {
        java.util.List<El> out = new java.util.ArrayList<>();
        if (isOwnWindow()) return out; // never read/report our own screen to the agent
        int id = 0;
        for (AccessibilityNodeInfo n : allNodes()) {
            String t = n.getText()==null?"":n.getText().toString().trim();
            String d = n.getContentDescription()==null?"":n.getContentDescription().toString().trim();
            boolean pw = isPasswordNode(n);
            if (t.isEmpty() && d.isEmpty() && !n.isClickable() && !n.isEditable()) continue;
            El e = new El(); e.id = id++; e.node = n; e.password = pw;
            e.text = pw ? "[password field - hidden]" : t;
            e.desc = pw ? "" : d;
            e.cls = n.getClassName()==null?"":n.getClassName().toString();
            int dot = e.cls.lastIndexOf('.'); if (dot>=0) e.cls = e.cls.substring(dot+1);
            e.clickable = n.isClickable(); e.editable = n.isEditable();
            n.getBoundsInScreen(e.bounds);
            out.add(e);
            if (out.size() >= 80) break;
        }
        return out;
    }
    public String currentPackage() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        return (r==null||r.getPackageName()==null)?"":r.getPackageName().toString();
    }
    /** Real evidence only: editable password/OTP field in another app.
        A "Login" button or the words login/OTP/password in text do not stop us. */
    public boolean looksLikeLoginOrOtp() {
        java.util.List<LoginGuard.Field> fields = new java.util.ArrayList<>();
        for (AccessibilityNodeInfo n : allNodes()) fields.add(fieldOf(n));
        return LoginGuard.shouldStop(currentPackage(), fields);
    }
    /** Dismiss a login prompt (close/skip/not now) so the goal can continue. */
    public boolean dismissLoginPrompt() {
        if (stopped || isOwnWindow() || looksLikeLoginOrOtp()) return false;
        String[] dismiss = {"close", "skip", "not now", "later", "✕", "×", "dismiss"};
        for (AccessibilityNodeInfo n : allNodes()) {
            String lab = labelOf(n).trim().toLowerCase();
            for (String d : dismiss) {
                if (lab.equals(d)) {
                    AccessibilityNodeInfo target = n;
                    while (target != null && !target.isClickable()) target = target.getParent();
                    if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                        return true;
                }
            }
        }
        return false;
    }
    public Outcome tapElement(El e, boolean confirmed) {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        if (e == null || e.node == null) return new Outcome(Result.NOT_FOUND, "element");
        if (e.password) return new Outcome(Result.BLOCKED_PASSWORD, "password field");
        String lab = e.text.isEmpty() ? e.desc : e.text;
        if (!confirmed && Parser.isDangerousLabel(lab))
            return new Outcome(Result.NEED_CONFIRM, lab);
        AccessibilityNodeInfo target = e.node;
        while (target != null && !target.isClickable()) target = target.getParent();
        if (target == null) target = e.node;
        boolean ok = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return new Outcome(ok ? Result.OK : Result.NOT_FOUND, lab);
    }
    public Outcome typeInto(El e, String text) {
        if (stopped) return new Outcome(Result.STOPPED, "Stopped");
        if (e == null || e.node == null) return new Outcome(Result.NOT_FOUND, "element");
        if (e.password || isPasswordNode(e.node))
            return new Outcome(Result.BLOCKED_PASSWORD, "password field");
        e.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        e.node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean ok = e.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
        return new Outcome(ok ? Result.OK : Result.NOT_FOUND, text);
    }
}
