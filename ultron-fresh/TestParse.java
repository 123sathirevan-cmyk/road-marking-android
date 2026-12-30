import com.thiruvallur.ultron.Commands; import java.util.Arrays;
public class TestParse{
 static void t(String in,String route){String r=Commands.route(in);
   System.out.println(in+" -> "+r+(r.equals(route)?" OK":" FAIL exp "+route));
   if(!r.equals(route))System.exit(1);}
 public static void main(String[]a){
  t("ஓபன் இன்ஸ்டாகிராம்","instagram");
  t("வாட்ஸ் அப்ல மில்க் ஹாய் மெசேஜ் பண்ணு","whatsapp");
  System.out.println("parse="+Arrays.toString(Commands.parseMessage("வாட்ஸ் அப்ல மில்க் ஹாய் மெசேஜ் பண்ணு")));
  t("torch on pannu","torch"); t("alarm 7 mani","alarm"); t("50 m2 bag evlo","bag");
  t("யூடியூப் ஓபன் பண்ணு","youtube"); t("battery evlo","battery");
  System.out.println("ALL PASS");}}
