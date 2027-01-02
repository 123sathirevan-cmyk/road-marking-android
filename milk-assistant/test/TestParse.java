import com.thiruvallur.milkassistant.Parser;
import com.thiruvallur.milkassistant.LoginGuard;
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
        System.out.println("PASS " + pass + " FAIL " + fail);
        if (fail > 0) System.exit(1);
    }
}
