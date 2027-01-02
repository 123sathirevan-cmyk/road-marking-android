package com.thiruvallur.milkassistant;

import java.util.*;

/** Pure Gemini model fallback logic (unit-testable, no Android deps). */
public class ModelFallback {
    public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    public static final String[] FALLBACKS = {
        "gemini-3.5-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-flash-latest"
    };

    /** Configured/custom model first, then fallbacks, de-duplicated. */
    public static List<String> candidates(String configured) {
        List<String> out = new ArrayList<>();
        String c = configured == null ? "" : configured.trim();
        if (!c.isEmpty()) out.add(c);
        for (String m : FALLBACKS) if (!out.contains(m)) out.add(m);
        return out;
    }

    /** Only a 404 (model not found / not supported for this key) falls back.
     *  Auth/quota/bad-request errors must not burn quota retrying every model. */
    public static boolean shouldFallback(int httpCode) {
        return httpCode == 404;
    }
}
