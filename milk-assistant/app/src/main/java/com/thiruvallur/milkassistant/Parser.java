package com.thiruvallur.milkassistant;

import java.util.HashMap;
import java.util.Map;

/** Pure-Java command parser (Tamil + English). Unit-testable, no Android deps. */
public class Parser {
    public enum Type { OPEN_APP, CALL, WHATSAPP, TORCH_ON, TORCH_OFF, VOLUME_UP, VOLUME_DOWN,
        VOLUME_FULL, BRIGHTNESS_UP, BRIGHTNESS_DOWN, ALARM, TIME, DATE, BATTERY, SEARCH,
        YOUTUBE, NOTE, CALC, BAG, WEATHER, TAP, SCROLL_DOWN, SCROLL_UP, BACK, TYPE_TEXT,
        READ_SCREEN, STOP, HELP, GREET, GOAL, UNKNOWN }

    public static class Cmd {
        public Type type; public String arg1 = ""; public String arg2 = "";
        public Cmd(Type t) { type = t; }
        public Cmd(Type t, String a) { type = t; arg1 = a == null ? "" : a.trim(); }
        public Cmd(Type t, String a, String b) { type = t; arg1 = a == null ? "" : a.trim(); arg2 = b == null ? "" : b.trim(); }
        public String toString() { return type + "|" + arg1 + "|" + arg2; }
    }

    // Tamil spoken names -> English names used for app/contact matching
    static final Map<String, String> TAMIL_NAMES = new HashMap<>();
    static {
        String[][] pairs = {
            {"மில்க்","milk"},{"வாட்ஸ்அப்","whatsapp"},{"வாட்ஸ் அப்","whatsapp"},{"வாட்ஸாப்","whatsapp"},
            {"யூடியூப்","youtube"},{"கூகுள்","google"},{"கேமரா","camera"},{"போட்டோ","photo"},
            {"கேலரி","gallery"},{"போன்","phone"},{"கால்குலேட்டர்","calculator"},{"கடிகாரம்","clock"},
            {"செட்டிங்ஸ்","settings"},{"மேப்ஸ்","maps"},{"ஜிமெயில்","gmail"},{"குரோம்","chrome"},
            {"இன்ஸ்டாகிராம்","instagram"},{"பேஸ்புக்","facebook"},{"டெலிகிராம்","telegram"},
            {"சந்தோஷ்","santhosh"},{"சந்தோஷு","santhosh"},{"யூடியூப்ல","youtube"},{"சந்தானம்","santhanam"},{"விஜய்","vijay"},{"ரேவதி","revathi"},
            {"ஹனிஷா","hanisha"},{"தேஷிவன்","theshivan"},{"கீர்த்தி","keerthi"},{"ஜாக்","jack"},
            {"ரோடு மார்க்கிங்","road marking"},{"லோன்","loan"},{"அம்மா","amma"},{"அப்பா","appa"},
            {"அண்ணா","anna"},{"அக்கா","akka"},{"தம்பி","thambi"},{"நண்பா","friend"}
        };
        for (String[] p : pairs) TAMIL_NAMES.put(p[0], p[1]);
    }

    public static String translit(String s) {
        if (s == null) return "";
        String out = s.trim();
        for (Map.Entry<String, String> e : TAMIL_NAMES.entrySet())
            out = out.replace(e.getKey(), e.getValue());
        return out;
    }

    static String cleanName(String s) {
        if (s == null) return "";
        String out = translit(s).trim().toLowerCase();
        // strip Tamil case suffixes that survive transliteration / in Tamil script
        String[] suffixTa = {"கிட்ட","க்கு","கு","ஐ","அ","உடன்","கூட"};
        for (String suf : suffixTa) if (out.endsWith(suf)) out = out.substring(0, out.length() - suf.length()).trim();
        out = out.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        // drop filler words
        out = out.replaceAll("\\b(please|the|a|an|app|application)\\b", " ").replaceAll("\\s+", " ").trim();
        return out;
    }

    static boolean has(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    public static Cmd parse(String raw) {
        if (raw == null) return new Cmd(Type.UNKNOWN);
        String s = raw.trim();
        String low = s.toLowerCase();
        String squashed = low.replaceAll("[^a-z0-9\\u0B80-\\u0BFF]", "");
        if (s.isEmpty()) return new Cmd(Type.UNKNOWN);

        // STOP first — safety
        if (has(low, "நிறுத்து","ஸ்டாப்") || low.equals("stop") || low.startsWith("stop ") || squashed.equals("stop"))
            return new Cmd(Type.STOP);
        if (has(low, "வணக்கம்","ஹாய்") || low.equals("hi") || low.equals("hello") || has(low, "சொல்லு"))
            if (!has(low, "கால்","call","மெசேஜ்","message","வாட்ஸ்","whatsapp","போடு")) return new Cmd(Type.GREET);
        if (has(low, "உதவி","என்ன செய்வ") || low.contains("help") || low.contains("what can you do"))
            return new Cmd(Type.HELP);

        // Accessibility screen actions
        if (has(low, "கீழே ஸ்க்ரோல்","கீழ போ") || low.contains("scroll down")) return new Cmd(Type.SCROLL_DOWN);
        if (has(low, "மேலே ஸ்க்ரோல்","மேல போ") || low.contains("scroll up")) return new Cmd(Type.SCROLL_UP);
        if (has(low, "பின்னாடி போ","பேக் போ") || low.equals("go back") || low.equals("back")) return new Cmd(Type.BACK);
        if (has(low, "ஸ்கிரீன் படி","என்ன இருக்கு ஸ்கிரீன்ல") || low.contains("read screen") || low.contains("what is on screen"))
            return new Cmd(Type.READ_SCREEN);
        if (low.startsWith("tap ") || low.startsWith("click ") || low.startsWith("press ")) {
            String label = s.substring(s.indexOf(' ') + 1).replaceAll("(?i)\\bbutton\\b", "").trim();
            return new Cmd(Type.TAP, label);
        }
        if (has(low, "அழுத்து") && !has(low, "கால்")) {
            String label = s.replace("அழுத்து", "").trim();
            if (!label.isEmpty()) return new Cmd(Type.TAP, translit(label));
        }
        if (low.startsWith("type ")) return new Cmd(Type.TYPE_TEXT, s.substring(5).trim());
        if (has(low, "டைப் பண்ணு","எழுது")) {
            String t = s.replace("டைப் பண்ணு", "").replace("எழுது", "").trim();
            if (!t.isEmpty()) return new Cmd(Type.TYPE_TEXT, t);
        }

        // Torch
        if (has(low, "டார்ச்","torch","flashlight","லைட்")) {
            if (has(low, "ஆஃப்","அணை","off","நிறுத்து")) return new Cmd(Type.TORCH_OFF);
            return new Cmd(Type.TORCH_ON);
        }
        // Volume
        if (has(low, "சத்தம்","வால்யூம்","volume","sound")) {
            if (has(low, "ஃபுல்","full","அதிகம்","max")) return new Cmd(Type.VOLUME_FULL);
            if (has(low, "குறை","down","கம்மி","low")) return new Cmd(Type.VOLUME_DOWN);
            return new Cmd(Type.VOLUME_UP);
        }
        // Brightness
        if (has(low, "பிரைட்னஸ்","brightness","வெளிச்சம்")) {
            if (has(low, "குறை","down","கம்மி")) return new Cmd(Type.BRIGHTNESS_DOWN);
            return new Cmd(Type.BRIGHTNESS_UP);
        }
        // Battery / time / date / weather
        if (has(low, "பேட்டரி","battery","சார்ஜ் எவ்வளவு")) return new Cmd(Type.BATTERY);
        if (has(low, "வானிலை","weather","மழை வருமா")) return new Cmd(Type.WEATHER);
        if (has(low, "மணி என்ன","நேரம் என்ன","time")) return new Cmd(Type.TIME);
        if (has(low, "தேதி","date","என்ன கிழமை","today")) return new Cmd(Type.DATE);

        // Bag calculation: "50 square metre bag" / "50 மீட்டர் பேக்"
        if (has(low, "பேக்","bag","மூட்டை")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]+(\\.[0-9]+)?)").matcher(low);
            if (m.find()) return new Cmd(Type.BAG, m.group(1));
        }
        // Calculator: digits and operators
        if (has(low, "கணக்கு","calculate","plus","minus","கூட்டு","கழி") || low.matches(".*[0-9]\\s*[+\\-x*/]\\s*[0-9].*")) {
            String expr = low.replace("கணக்கு","").replace("calculate","")
                .replace("plus","+").replace("minus","-").replace("கூட்டு","+").replace("கழி","-")
                .replace("into","*").replace("times","*").replaceAll("[^0-9+\\-*/.() ]"," ").trim();
            if (expr.matches(".*[0-9].*")) return new Cmd(Type.CALC, expr);
        }
        // Alarm: "alarm 6" / "6 மணிக்கு அலாரம்"
        if (has(low, "அலாரம்","alarm","எழுப்பு")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]{1,2})(?:[:.]([0-9]{2}))?").matcher(low);
            if (m.find()) {
                int h = Integer.parseInt(m.group(1));
                int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
                if (has(low, "மாலை","evening","pm","இரவு") && h < 12) h += 12;
                return new Cmd(Type.ALARM, String.valueOf(h), String.valueOf(min));
            }
            return new Cmd(Type.ALARM, "", "");
        }
        // Note
        if (low.startsWith("note ") || has(low, "நோட் பண்ணு","குறிச்சு வை","ஞாபகம் வை")) {
            String t = s.replaceAll("(?i)^note\\s+", "").replace("நோட் பண்ணு","").replace("குறிச்சு வை","").replace("ஞாபகம் வை","").trim();
            return new Cmd(Type.NOTE, t);
        }


        // Agent goal: shopping / multi-step request
        if (has(low, "வேணும்","venum","வாங்கணும்","flipkart","amazon","மீஷோ","meesho")
            && has(low, "போய்","poi","ல","la","வேணும்","venum","கீழ","keezha","under","below"))
            return new Cmd(Type.GOAL, s.replaceAll("(?i)^agent\\s+","").trim());
        if (low.startsWith("agent ") || has(low, "ஏஜெண்ட்"))
            return new Cmd(Type.GOAL, s.replaceAll("(?i)^agent\\s+","").trim());

        boolean whatsapp = has(low, "வாட்ஸ்","whatsapp","whats app","watsapp") || squashed.contains("whatsapp");
        boolean messageWord = has(low, "மெசேஜ்","message","msg","அனுப்பு","சொல்லு","போடு","எழுது");
        // WhatsApp: name + message (never auto-send; executor only prefills)
        if (whatsapp && messageWord) {
            String work = translit(s);
            work = work.replaceAll("(?i)whats\\s?app", " ").replace("வாட்ஸ்அப்"," ")
                .replaceAll("(?i)open|pannu|பண்ணி|பண்ணு|ஓபன்|ல|message|மெசேஜ்|அனுப்பு", " ")
                .replaceAll("\\s+", " ").trim();
            // patterns: "<name> <msg>" or "<name> ku <msg>" ; msg often quoted by hi/hello or Tamil words
            String[] toks = work.split(" ");
            if (toks.length >= 2) {
                String name = cleanName(toks[0]);
                StringBuilder msg = new StringBuilder();
                for (int i = 1; i < toks.length; i++) {
                    String t = toks[i];
                    if (t.equalsIgnoreCase("ku") || t.equals("க்கு") || t.equalsIgnoreCase("to")) continue;
                    if (t.equals("ஹாய்")) t = "hi";
                    if (t.equals("ஹாய்னு") || t.equals("ஹாய்ன்னு")) t = "hi";
                    if (t.equals("போடு") || t.equals("சொல்லு")) continue;
                    if (msg.length() > 0) msg.append(' ');
                    msg.append(t);
                }
                if (!name.isEmpty()) return new Cmd(Type.WHATSAPP, name, msg.toString().trim());
            }
            if (toks.length == 1 && !toks[0].isEmpty()) return new Cmd(Type.WHATSAPP, cleanName(toks[0]), "");
        }

        // Call
        if (has(low, "கால்","call","போன் பண்ணு","phone pannu")) {
            String work = translit(s);
            work = work.replaceAll("(?i)call|கால்|பண்ணு|pannu|phone|போன்|to|ku|க்கு|கிட்ட", " ")
                .replaceAll("\\s+", " ").trim();
            String name = cleanName(work);
            if (!name.isEmpty()) return new Cmd(Type.CALL, name);
            return new Cmd(Type.CALL, "");
        }

        // YouTube / search
        if (has(low, "யூடியூப்","youtube")) {
            String q = translit(s).replaceAll("(?i)youtube|யூடியூப்|open|ஓபன்|பண்ணு|search|தேடு|play|போடு", " ")
                .replaceAll("\\s+", " ").trim();
            return new Cmd(Type.YOUTUBE, q);
        }
        if (low.startsWith("search ") || has(low, "தேடு","கூகுள்ல பாரு")) {
            String q = s.replaceAll("(?i)^search\\s+", "").replace("தேடு","").replace("கூகுள்ல பாரு","").trim();
            return new Cmd(Type.SEARCH, translit(q));
        }

        // Open app
        if (has(low, "ஓபன்","open","திற","start","launch")) {
            String work = translit(s);
            work = work.replaceAll("(?i)\\b(open|start|launch|pannu|app)\\b|ஓபன்|திற|பண்ணு", " ")
                .replaceAll("\\s+", " ").trim();
            String name = cleanName(work);
            if (!name.isEmpty()) return new Cmd(Type.OPEN_APP, name);
        }
        // Bare app name fallback (e.g. just "whatsapp" / "கேமரா")
        String bare = cleanName(translit(s));
        if (bare.matches("[a-z ]{2,30}") && bare.split(" ").length <= 3 && !bare.isEmpty())
            return new Cmd(Type.OPEN_APP, bare);
        return new Cmd(Type.UNKNOWN, s);
    }

    /** Dangerous tap labels that always need confirmation. */
    public static boolean isDangerousLabel(String label) {
        if (label == null) return false;
        String l = label.toLowerCase();
        String[] danger = {"send","pay","buy","delete","uninstall","call","confirm","transfer",
            "அனுப்பு","கட்டு","வாங்கு","நீக்கு","அழி","கால்","உறுதி","pay now","place order","checkout"};
        for (String d : danger) if (l.contains(d)) return true;
        return false;
    }
}
