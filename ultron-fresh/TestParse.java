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
  // v5 wake = "Jack" only, leading word; old names must NOT wake
  eq(Commands.containsWake("Jack"),true,"wake jack");
  eq(Commands.containsWake("ஜாக்"),true,"wake tamil jack");
  eq(Commands.containsWake("ஜாக்கு"),true,"wake tamil jacku");
  eq(Commands.containsWake("Jack call Vijay"),true,"wake jack+cmd");
  eq(Commands.containsWake("ஜாக் கால் விஜய்"),true,"wake tamil jack+cmd");
  eq(Commands.containsWake("Ultron"),false,"no wake ultron");
  eq(Commands.containsWake("அல்ட்ரான்"),false,"no wake tamil ultron");
  eq(Commands.containsWake("Jarvis"),false,"no wake jarvis");
  eq(Commands.containsWake("Milk"),false,"no wake milk");
  eq(Commands.containsWake("மில்க்"),false,"no wake tamil milk");
  // false triggers: Jack inside command text / own reply
  eq(Commands.containsWake("call Jack"),false,"no false call jack");
  eq(Commands.containsWake("சொல்லு Jack"),false,"no false own reply");
  eq(Commands.containsWake("WhatsApp-la Jack hi message pannu"),false,"no false msg jack");
  eq(Commands.containsWake("jacket open pannu"),false,"no false jacket");
  eq(Commands.stripWake("Jack call Santhanam anna"),"call santhanam anna","wake+cmd");
  eq(Commands.stripWake("ஜாக் கால் விஜய்"),"call vijay","wake tamil+cmd");
  eq(Commands.stripWake("Jack"),"","wake only");
  eq(Commands.stripWake("ஜாக்"),"","wake tamil only");
  eq(Commands.stripWake("call Jack"),"call jack","strip keeps contact jack");
  t("call Santhanam anna","call"); eq(Commands.parseCall("call Santhanam anna"),"santhanam anna","call santhanam");
  t("சந்தானம் அண்ணாக்கு கால் பண்ணு","call");
  eq(Commands.parseCall("சந்தானம் அண்ணாக்கு கால் பண்ணு"),"santhanam anna","call tamil santhanam");
  eq(Commands.parseCall("call Vijay"),"vijay","call vijay");
  eq(Commands.parseCall("call Milk"),"milk","call milk");
  eq(Commands.parseCall("Jack call Vijay"),"vijay","call wake vijay");
  eq(Commands.parseCall("ஜாக் கால் விஜய்"),"vijay","call wake tamil vijay");
  eq(Commands.parseCall("call Jack"),"jack","call jack contact");
  eq(Arrays.toString(Commands.parseMessage("Jack WhatsApp-la Milk hi message pannu")),"[milk, hi]","msg wake+milk");
  eq(Arrays.toString(Commands.parseMessage("WhatsApp-la Jack hi message pannu")),"[jack, hi]","msg contact jack");
  ge(Commands.contactScore("vijay","Vijay"),92,"contact vijay");
  // v5 female voice preference
  System.out.println("voice tac="+Commands.voiceScore("ta-in-x-tac-local")
    +" tad="+Commands.voiceScore("ta-in-x-tad-network")
    +" female="+Commands.voiceScore("ta-IN-female")
    +" male="+Commands.voiceScore("ta-IN-male"));
  if(!(Commands.voiceScore("ta-in-x-tac-local")>Commands.voiceScore("ta-in-x-tad-network")))System.exit(1);
  if(!(Commands.voiceScore("ta-IN-female")>Commands.voiceScore("ta-IN-male")))System.exit(1);
  if(!(Commands.voiceScore("ta-IN-PallaviNeural")>0))System.exit(1);
  eq(Commands.containsWake("jak"),true,"wake fuzzy jak");
  eq(Commands.containsWake("ஜாக"),true,"wake fuzzy tamil jaak");
  eq(Commands.stripWake("jak call Vijay"),"call vijay","strip fuzzy jak");
  // v11 PDF ideas
  t("weather enna","weather"); t("மழை வருமா","weather"); t("வானிலை என்ன","weather");
  t("100 dollar evlo rupee","currency"); t("dollar rate enna","currency");
  eq(Arrays.toString(Commands.parseCurrency("100 dollar evlo rupee")),"[100.0, USD, dollar]","currency usd");
  eq(Commands.parseCurrency("50 euro evlo")[1],"EUR","currency eur");
  t("திருவள்ளூர் பத்தி சொல்லு","wiki"); t("who is Abdul Kalam","wiki");
  eq(Commands.parseWiki("who is Abdul Kalam"),"Abdul Kalam","wiki topic");
  eq(Commands.parseWiki("திருவள்ளூர் பத்தி சொல்லு"),"திருவள்ளூர்","wiki tamil topic");
  t("morning brief","morning_brief"); t("காலை செய்தி","morning_brief");
  t("ஞாபகம் வச்சுக்கோ நாளைக்கு site போகணும்","memory_save");
  eq(Commands.parseMemory("ஞாபகம் வச்சுக்கோ நாளைக்கு site போகணும்"),"நாளைக்கு site போகணும்","memory text");
  t("என்ன ஞாபகம் வச்சிருக்க","memory_list");
  t("ஞாபகம் delete பண்ணு","memory_delete"); t("ஞாபகம் மறந்துடு","memory_delete");
  System.out.println("ALL PASS");}}
