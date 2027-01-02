import com.thiruvallur.milkassistant.Parser;
import com.thiruvallur.milkassistant.LoginGuard;
import com.thiruvallur.milkassistant.ModelFallback;
import com.thiruvallur.milkassistant.BubbleLogic;
import java.util.*;
public class TestParse {
    static int pass = 0, fail = 0;
    static void check(String input, String expect) {
        String got = Parser.parse(input).toString();
        if (got.equals(expect)) { pass++; }
        else { fail++; System.out.println("FAIL: [" + input + "] got " + got + " want " + expect); }
    }
    public static void main(String[] a) {
        check("வாட்ஸ் அப் ஓபன் பண்ணி மில்க்குக்கு ஹாய் மெசேஜ் பண்ணு", "WHATSAPP|milk|hi");
        check("வாட்ஸ் அப்ல மில்க் ஹாய் மெசேஜ் பண்ணு", "WHATSAPP|milk|hi");
        check("வாட்ஸ் அப் ஓபன் பண்ணி மில்க் ஹாய்னு போடு", "WHATSAPP|milk|hi");
        check("whatsapp milk hi message pannu", "WHATSAPP|milk|hi");
        check("சந்தோஷுக்கு கால் பண்ணு", "CALL|santhosh|");
        check("call santhosh", "CALL|santhosh|");
        check("சந்தானம் அண்ணாவுக்கு கால் பண்ணு", "CALL|santhanam anna|");
        check("இன்ஸ்டாகிராம் ஓபன் பண்ணு", "OPEN_APP|instagram|");
        check("open whatsapp", "OPEN_APP|whatsapp|");
        check("கேமரா திற", "OPEN_APP|camera|");
        check("ரோடு மார்க்கிங் ஓபன் பண்ணு", "OPEN_APP|road marking|");
        check("டார்ச் ஆன் பண்ணு", "TORCH_ON||");
        check("டார்ச் ஆஃப் பண்ணு", "TORCH_OFF||");
        check("சத்தம் அதிகம் பண்ணு", "VOLUME_FULL||");
        check("volume down", "VOLUME_DOWN||");
        check("மணி என்ன", "TIME||");
        check("பேட்டரி எவ்வளவு", "BATTERY||");
        check("வானிலை எப்படி", "WEATHER||");
        check("50 மீட்டர் பேக் எவ்வளவு", "BAG|50|");
        check("calculate 25 plus 30", "CALC|25 + 30|");
        check("6 மணிக்கு அலாரம் வை", "ALARM|6|0");
        check("மாலை 7 மணிக்கு அலாரம்", "ALARM|19|0");
        check("யூடியூப்ல பாட்டு போடு", "YOUTUBE|பாட்டு|");
        check("tap Send", "TAP|Send|");
        check("scroll down", "SCROLL_DOWN||");
        check("கீழே ஸ்க்ரோல் பண்ணு", "SCROLL_DOWN||");
        check("go back", "BACK||");
        check("read screen", "READ_SCREEN||");
        check("type hello jack", "TYPE_TEXT|hello jack|");
        check("நிறுத்து", "STOP||");
        check("stop", "STOP||");
        check("வணக்கம்", "GREET||");
        check("help", "HELP||");
        check("note நாளை வேலை இருக்கு", "NOTE|நாளை வேலை இருக்கு|");
        check("Flipkart-la poi 10000-ku keezha oru mobile venum", "GOAL|Flipkart-la poi 10000-ku keezha oru mobile venum|");
        check("agent amazon la shoes venum", "GOAL|amazon la shoes venum|");
        // dangerous label checks
        if (Parser.isDangerousLabel("Send") && Parser.isDangerousLabel("Pay now")
            && !Parser.isDangerousLabel("Search") && !Parser.isDangerousLabel("Photos")) pass++;
        else { fail++; System.out.println("FAIL dangerous labels"); }
        // ---- LoginGuard v1.1 false-positive fix ----
        // own-package safety text containing Password/OTP must never stop
        List<LoginGuard.Field> own = Arrays.asList(
            new LoginGuard.Field(false, false, 0, "Safety: Password / OTP screen vandha niruthiduven"),
            new LoginGuard.Field(true, false, 0x81, "Paste Gemini API key"));
        if (!LoginGuard.shouldStop(LoginGuard.OWN_PACKAGE, own)) pass++;
        else { fail++; System.out.println("FAIL own-package ignored"); }
        // login button / words alone in another app must not stop
        List<LoginGuard.Field> flip = Arrays.asList(
            new LoginGuard.Field(false, false, 0, "Login"),
            new LoginGuard.Field(false, false, 0, "Login for best offers"),
            new LoginGuard.Field(true, false, 0x01, "Search for products"));
        if (!LoginGuard.shouldStop("com.flipkart.android", flip)) pass++;
        else { fail++; System.out.println("FAIL login button text alone"); }
        // real password field stops (isPassword flag and inputType variation)
        if (LoginGuard.shouldStop("com.flipkart.android", Arrays.asList(
                new LoginGuard.Field(true, true, 0, "")))
            && LoginGuard.shouldStop("com.flipkart.android", Arrays.asList(
                new LoginGuard.Field(true, false, 0x00000081, "")))) pass++;
        else { fail++; System.out.println("FAIL password field stops"); }
        // OTP input field stops; OTP words in plain text do not
        if (LoginGuard.shouldStop("com.flipkart.android", Arrays.asList(
                new LoginGuard.Field(true, false, 0x00000002, "Enter OTP")))
            && !LoginGuard.shouldStop("com.flipkart.android", Arrays.asList(
                new LoginGuard.Field(false, false, 0, "Enter OTP to login")))) pass++;
        else { fail++; System.out.println("FAIL otp input stops / text does not"); }
        // goal cleaning + target app
        if (LoginGuard.cleanGoal("`Open Flipkart and search mobile phones under 25000`")
                .equals("Open Flipkart and search mobile phones under 25000")
            && LoginGuard.targetAppFromGoal("Open Flipkart and search mobile phones under 25000")
                .equals("flipkart")
            && LoginGuard.targetAppFromGoal("Flipkart-la poi mobile venum").equals("flipkart")) pass++;
        else { fail++; System.out.println("FAIL cleanGoal/targetApp"); }
        // ---- ModelFallback v1.2 ----
        // default/empty: fallback list in order, 3.5-flash-lite first
        if (ModelFallback.candidates("").equals(Arrays.asList(
                "gemini-3.5-flash-lite", "gemini-2.5-flash-lite", "gemini-2.5-flash",
                "gemini-2.0-flash", "gemini-flash-latest"))
            && ModelFallback.DEFAULT_MODEL.equals("gemini-3.5-flash-lite")) pass++;
        else { fail++; System.out.println("FAIL fallback order"); }
        // Jack's old default 404s: it is tried first, then fallbacks, no dupes
        List<String> old = ModelFallback.candidates("gemini-2.5-flash");
        if (old.get(0).equals("gemini-2.5-flash") && old.size() == 5
            && old.get(1).equals("gemini-3.5-flash-lite")
            && new HashSet<>(old).size() == 5) pass++;
        else { fail++; System.out.println("FAIL configured first dedupe: " + old); }
        // custom model first, then all fallbacks
        List<String> custom = ModelFallback.candidates("my-model");
        if (custom.get(0).equals("my-model") && custom.size() == 6) pass++;
        else { fail++; System.out.println("FAIL custom first"); }
        // only 404 falls back; auth/quota/bad-request do not
        if (ModelFallback.shouldFallback(404)
            && !ModelFallback.shouldFallback(400) && !ModelFallback.shouldFallback(401)
            && !ModelFallback.shouldFallback(403) && !ModelFallback.shouldFallback(429)
            && !ModelFallback.shouldFallback(500) && !ModelFallback.shouldFallback(200)) pass++;
        else { fail++; System.out.println("FAIL shouldFallback codes"); }
        // ---- BubbleLogic v1.2 ----
        if (BubbleLogic.decide(false) == BubbleLogic.OPEN_OVERLAY_SETTINGS
            && BubbleLogic.decide(true) == BubbleLogic.START_SERVICE) pass++;
        else { fail++; System.out.println("FAIL bubble decide"); }
        if (BubbleLogic.clamp(-50, 1080, 250) == 0
            && BubbleLogic.clamp(2000, 1080, 250) == 830
            && BubbleLogic.clamp(400, 1080, 250) == 400
            && BubbleLogic.clamp(100, 200, 250) == 0) pass++;
        else { fail++; System.out.println("FAIL bubble clamp"); }
        System.out.println("PASS " + pass + " FAIL " + fail);
        if (fail > 0) System.exit(1);
    }
}
