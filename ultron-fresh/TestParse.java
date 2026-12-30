import com.thiruvallur.ultron.Commands; import java.util.*;
public class TestParse{
 static void t(String in,String route){String r=Commands.route(in);
   System.out.println(in+" -> "+r+(r.equals(route)?" OK":" FAIL exp "+route));
   if(!r.equals(route))System.exit(1);}
 static void eq(Object a,Object b,String what){System.out.println(what+"="+a+(String.valueOf(a).equals(String.valueOf(b))?" OK":" FAIL exp "+b));
   if(!String.valueOf(a).equals(String.valueOf(b)))System.exit(1);}
 static void ge(int a,int min,String what){System.out.println(what+"="+a+(a>=min?" OK":" FAIL <"+min));
   if(a<min)System.exit(1);}
 public static void main(String[]a){
  t("ஓபன் இன்ஸ்டாகிராம்","instagram");
  t("வாட்ஸ் அப்ல மில்க் ஹாய் மெசேஜ் பண்ணு","whatsapp");
  eq(Arrays.toString(Commands.parseMessage("வாட்ஸ் அப்ல மில்க் ஹாய் மெசேஜ் பண்ணு")),"[milk, hi]","parse milk");
  eq(Arrays.toString(Commands.parseMessage("WhatsApp-la Santhanam anna-ku naalaikku varen-nu message pannu")),"[santhanam anna, naalaikku varen]","parse santhanam");
  t("torch on pannu","torch"); t("alarm 7 mani","alarm"); t("50 m2 bag evlo","bag");
  t("யூடியூப் ஓபன் பண்ணு","youtube"); t("battery evlo","battery");
  // contact matching
  ge(Commands.contactScore("milk","Milk"),92,"contact milk");
  ge(Commands.contactScore("santhanam anna","Santhanam"),92,"contact anna strip");
  ge(Commands.contactScore("சந்தானம்","Santhanam"),88,"contact tamil santhanam");
  ge(Commands.contactScore("குமார்","Kumar"),65,"contact tamil kumar");
  ge(Commands.contactScore("revathi","Revathi"),92,"contact revathi");
  eq(Commands.normalizeIndianNumber("76398 77589"),"917639877589","num 10");
  eq(Commands.normalizeIndianNumber("+91 76398 77589"),"917639877589","num +91");
  eq(Commands.normalizeIndianNumber("07639877589"),"917639877589","num 0");
  // generic app launcher
  List<String> labels=Arrays.asList("Thiruvallur Road Marking","Photos","Gallery","WhatsApp","Instagram","RM Owner Activation Tool","Calculator","PhonePe");
  eq(Commands.bestApp("road marking open pannu",labels),0,"app road marking");
  eq(Commands.bestApp("ரோடு மார்க்கிங் ஓபன் பண்ணு",labels),0,"app tamil road marking");
  eq(Commands.bestApp("thiruvallur road marking open",labels),0,"app full label");
  int ph=Commands.bestApp("போட்டோ ஓபன் பண்ணு",labels);
  System.out.println("app photo idx="+ph+" "+(ph==1||ph==2?"OK":"FAIL")); if(ph!=1&&ph!=2)System.exit(1);
  eq(Commands.bestApp("photo open pannu",labels),1,"app photo en");
  eq(Commands.bestApp("gallery திற",labels),2,"app gallery");
  eq(Commands.bestApp("calculator open pannu",labels),6,"app calculator");
  eq(Commands.bestApp("phonepe open",labels),7,"app phonepe");
  // v3 wake + call by name
  eq(Commands.containsWake("Ultron"),true,"wake ultron");
  eq(Commands.containsWake("அல்ட்ரான்"),true,"wake tamil");
  eq(Commands.stripWake("Ultron call Santhanam anna"),"call santhanam anna","wake+cmd");
  eq(Commands.stripWake("Ultron"),"","wake only");
  t("call Santhanam anna","call"); eq(Commands.parseCall("call Santhanam anna"),"santhanam anna","call santhanam");
  t("சந்தானம் அண்ணாக்கு கால் பண்ணு","call");
  eq(Commands.parseCall("சந்தானம் அண்ணாக்கு கால் பண்ணு"),"santhanam anna","call tamil santhanam");
  eq(Commands.parseCall("call Vijay"),"vijay","call vijay");
  eq(Commands.parseCall("call Milk"),"milk","call milk");
  eq(Commands.parseCall("Ultron call Vijay"),"vijay","call wake vijay");
  ge(Commands.contactScore("vijay","Vijay"),92,"contact vijay");
  System.out.println("ALL PASS");}}
