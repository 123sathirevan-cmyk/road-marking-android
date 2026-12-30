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
  t("WhatsApp open panni message pannu","whatsapp");
  t("Ultron WhatsApp open panni Milk hi message pannu","whatsapp");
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
  // v12 wake = "Ultron" only, leading word; Jack must NOT wake
  eq(Commands.containsWake("Ultron"),true,"wake ultron");
  eq(Commands.containsWake("அல்ட்ரான்"),true,"wake tamil ultron");
  eq(Commands.containsWake("Ultron call Vijay"),true,"wake ultron+cmd");
  eq(Commands.containsWake("அல்ட்ரான் கால் விஜய்"),true,"wake tamil ultron+cmd");
  eq(Commands.containsWake("altron"),true,"wake fuzzy altron");
  eq(Commands.containsWake("Jack"),false,"no wake jack");
  eq(Commands.containsWake("ஜாக்"),false,"no wake tamil jack");
  eq(Commands.containsWake("Jarvis"),false,"no wake jarvis");
  eq(Commands.containsWake("Milk"),false,"no wake milk");
  eq(Commands.containsWake("call Ultron"),false,"no false call ultron");
  eq(Commands.containsWake("சொல்லு Jack"),false,"no false own reply");
  eq(Commands.containsWake("WhatsApp-la Jack hi message pannu"),false,"no false msg jack");
  eq(Commands.stripWake("Ultron call Santhanam anna"),"call santhanam anna","wake+cmd");
  eq(Commands.stripWake("அல்ட்ரான் கால் விஜய்"),"call vijay","wake tamil+cmd");
  eq(Commands.stripWake("Ultron"),"","wake only");
  eq(Commands.stripWake("call Jack"),"call jack","strip keeps contact jack");
  t("call Santhanam anna","call"); eq(Commands.parseCall("call Santhanam anna"),"santhanam anna","call santhanam");
  t("சந்தானம் அண்ணாக்கு கால் பண்ணு","call");
  eq(Commands.parseCall("சந்தானம் அண்ணாக்கு கால் பண்ணு"),"santhanam anna","call tamil santhanam");
  eq(Commands.parseCall("call Vijay"),"vijay","call vijay");
  eq(Commands.parseCall("call Milk"),"milk","call milk");
  eq(Commands.parseCall("Ultron call Vijay"),"vijay","call wake vijay");
  eq(Commands.parseCall("அல்ட்ரான் கால் விஜய்"),"vijay","call wake tamil vijay");
  eq(Commands.parseCall("call Jack"),"jack","call jack contact");
  eq(Arrays.toString(Commands.parseMessage("Ultron WhatsApp-la Milk hi message pannu")),"[milk, hi]","msg wake+milk");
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
  eq(Commands.containsWake("ultran"),true,"wake fuzzy ultran");
  eq(Commands.stripWake("altron call Vijay"),"call vijay","strip fuzzy altron");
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
  // v15 exact Jack screenshot phrase: partial must execute, hi message to milk
  String shot="வாட்ஸ் அப் ஓபன் பண்ணி மில்க் ஹாய்னு போடு";
  t(shot,"whatsapp");
  eq(Arrays.toString(Commands.parseMessage(shot)),"[milk, hi]","parse screenshot hi podu");
  eq(Commands.isClearCommand(shot),true,"clear screenshot");
  eq(Arrays.toString(Commands.parseMessage("வாட்ஸ் அப் ஓபன் பண்ணி மில்க் ஹாய் போடு")),"[milk, hi]","parse hi podu");
  eq(Arrays.toString(Commands.parseMessage("WhatsApp open panni Milk hi podu")),"[milk, hi]","parse hi podu tanglish");
  eq(Commands.isClearCommand("வாட்ஸ் அப் ஓபன் பண்ணி"),false,"not clear whatsapp no name/msg");
  eq(Commands.isClearCommand("call Vijay"),true,"clear call");
  eq(Commands.isClearCommand("call"),false,"not clear call no name");
  
  // v16: full-sentence timing disambiguation -- whatsapp/message never call
  t("WhatsApp open panni ivangalukku message anuppu","whatsapp");
  t("வாட்ஸ் அப் ஓபன் பண்ணி மில்க்குக்கு மெசேஜ் அனுப்பு","whatsapp");
  t("Milk-ku message anuppu call","whatsapp");
  eq(Commands.isClearCommand("WhatsApp open panni message anuppu"),false,"not clear whatsapp no name");
  eq(Arrays.toString(Commands.parseMessage("WhatsApp open panni Milk hi message anuppu")),"[milk, hi]","parse anuppu hi");

  // v17 Santhosh exact wins, no list; similar names lower
  ge(Commands.contactScore("santhosh","Santhosh"),100,"santhosh exact");
  ge(Commands.contactScore("santhosh","Santhosh Kumar"),98,"santhosh token");
  System.out.println("santhosh vs santhanam="+Commands.contactScore("santhosh","Santhanam"));
  eq(Commands.clearWinner(Arrays.asList(100,72,68)),0,"winner exact vs similar");
  eq(Commands.clearWinner(Arrays.asList(98,88)),0,"winner token vs skeleton");
  eq(Commands.clearWinner(Arrays.asList(98,98)),-1,"ask two exact token");
  eq(Commands.clearWinner(Arrays.asList(88,85)),-1,"ask close");
  eq(Commands.choiceCount(Arrays.asList(88,85,80,79,78)),3,"choice max3");
  eq(Commands.choiceCount(Arrays.asList(88,60,55)),1,"choice close only");
  eq(Commands.choiceIndex("1",3),0,"choice 1");
  eq(Commands.choiceIndex("one",3),0,"choice one");
  eq(Commands.choiceIndex("ஒன்னு",3),0,"choice onnu tamil");
  eq(Commands.choiceIndex("ஒண்ணு",3),0,"choice onnu2 tamil");
  eq(Commands.choiceIndex("முதல்",3),0,"choice mudhal");
  eq(Commands.choiceIndex("ரெண்டு",3),1,"choice rendu");
  eq(Commands.choiceIndex("number three",3),2,"choice number three");
  eq(Commands.choiceIndex("மூன்றாவது",3),2,"choice moondravadhu");
  eq(Commands.choiceIndex("21",3),-1,"choice 21 no");
eq(Commands.isEnglish("open instagram"),true,"english open");
  eq(Commands.isEnglish("what is the time"),true,"english time");
  eq(Commands.isEnglish("இன்ஸ்டாகிராம் ஓபன் பண்ணு"),false,"tamil not english");
  eq(Commands.hasTamil("சொல்லு Jack"),true,"has tamil");
  System.out.println("ALL PASS");}}
