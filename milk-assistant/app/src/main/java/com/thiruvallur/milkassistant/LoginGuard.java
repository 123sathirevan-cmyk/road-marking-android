package com.thiruvallur.milkassistant;

import java.util.List;
import java.util.Locale;

/**
 * Pure login/OTP detection for Agent mode (unit-testable, no Android APIs).
 *
 * Rules (v1.1 fix): the agent stops ONLY on real evidence in ANOTHER app:
 * an editable password field, or an editable OTP/PIN input field.
 * Mere words like "login", "OTP" or "password" in plain text or buttons
 * never stop the agent, and Milk Assistant's own screen is always ignored
 * (its safety text itself contains those words — that was the v1 bug).
 */
public class LoginGuard {
    public static final String OWN_PACKAGE = "com.thiruvallur.milkassistant";

    public static class Field {
        public boolean editable;
        public boolean passwordFlag;   // AccessibilityNodeInfo.isPassword()
        public int inputType;          // AccessibilityNodeInfo.getInputType()
        public String label = "";      // text + description + hint
        public Field(boolean editable, boolean passwordFlag, int inputType, String label) {
            this.editable = editable; this.passwordFlag = passwordFlag;
            this.inputType = inputType; this.label = label == null ? "" : label;
        }
    }

    // InputType variation values (android.text.InputType), masked by 0x00000ff0
    static final int MASK_VARIATION = 0x00000ff0;
    static final int VAR_TEXT_PASSWORD = 0x00000080;
    static final int VAR_TEXT_VISIBLE_PASSWORD = 0x00000090;
    static final int VAR_TEXT_WEB_PASSWORD = 0x000000e0;
    static final int VAR_NUMBER_PASSWORD = 0x00000010;

    /** True only for an editable field that really takes a password/OTP/PIN. */
    public static boolean isSensitiveField(Field f) {
        if (f == null || !f.editable) return false;
        if (f.passwordFlag) return true;
        int var = f.inputType & MASK_VARIATION;
        if (var == VAR_TEXT_PASSWORD || var == VAR_TEXT_VISIBLE_PASSWORD
                || var == VAR_TEXT_WEB_PASSWORD || var == VAR_NUMBER_PASSWORD) return true;
        String all = f.label.toLowerCase(Locale.ROOT);
        return all.contains("password") || all.contains("otp")
            || all.contains("one time") || all.contains("verification code")
            || all.contains("upi pin") || all.contains("enter pin")
            || all.contains("pin code") || all.contains("பாஸ்வேர்ட்");
    }

    /** Stop the agent only for a real sensitive input in another app. */
    public static boolean shouldStop(String pkg, List<Field> fields) {
        if (pkg == null || pkg.isEmpty() || OWN_PACKAGE.equals(pkg)) return false;
        if (fields == null) return false;
        for (Field f : fields) if (isSensitiveField(f)) return true;
        return false;
    }

    /** Strip surrounding quotes/backticks Jack may paste with the goal. */
    public static String cleanGoal(String goal) {
        if (goal == null) return "";
        String g = goal.trim();
        boolean changed = true;
        while (changed && g.length() >= 2) {
            changed = false;
            char a = g.charAt(0), b = g.charAt(g.length() - 1);
            if ((a == '"' && b == '"') || (a == '\'' && b == '\'')
                    || (a == '`' && b == '`') || (a == '“' && b == '”')) {
                g = g.substring(1, g.length() - 1).trim();
                changed = true;
            }
        }
        // stray leading/trailing quote characters from copy-paste
        g = g.replaceAll("^[`\"'“”]+", "").replaceAll("[`\"'“”]+$", "").trim();
        return g;
    }

    static final String[] KNOWN_APPS = {
        "flipkart", "amazon", "youtube", "whatsapp", "instagram", "chrome",
        "google maps", "maps", "phonepe", "gpay", "google pay", "paytm",
        "meesho", "myntra", "ajio", "swiggy", "zomato", "gmail", "camera",
        "gallery", "photos", "settings", "calculator", "telegram", "facebook"
    };

    /** App named in the goal, so the agent opens it before reading any screen. */
    public static String targetAppFromGoal(String goal) {
        if (goal == null) return "";
        String g = " " + goal.toLowerCase(Locale.ROOT) + " ";
        for (String app : KNOWN_APPS) {
            if (g.contains(" " + app + " ") || g.contains(" " + app + "-")
                    || g.contains(" " + app + ",") || g.contains(" " + app + ".")
                    || g.contains(" " + app + "ல") || g.contains(" " + app + "la"))
                return app;
        }
        // "open X and ..." pattern
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("\\bopen\\s+([a-z][a-z ]{1,20}?)\\s+(and|then)\\b").matcher(g);
        if (m.find()) return m.group(1).trim();
        return "";
    }
}
