package com.thiruvallur.ultron;
import java.util.*;
public class Commands {
    static final String[][] REPL={
        {"வாட்ஸ் அப்ல","whatsapp la"},{"வாட்ஸ்அப்ல","whatsapp la"},{"வாட்ஸ் அப்","whatsapp"},
        {"வாட்ஸ்அப்","whatsapp"},{"வாட்சப்","whatsapp"},{"வாட்ஸாப்","whatsapp"},{"வாட்ஸ் ஆப்","whatsapp"},
        {"what's app","whatsapp"},{"whats app","whatsapp"},{"watsapp","whatsapp"},{"what's up","whatsapp"},
        {"இன்ஸ்டாகிராம்","instagram"},{"இன்ஸ்டகிராம்","instagram"},{"இன்ஸ்டாக்ராம்","instagram"},
        {"யூடியூப்","youtube"},{"யுடியூப்","youtube"},{"குரோம்","chrome"},{"கேமரா","camera"},
        {"செட்டிங்ஸ்","settings"},{"மேப்ஸ்","maps"},{"ஜிமெயில்","gmail"},{"டிரைவ்","drive"},
        {"பிளே ஸ்டோர்","playstore"},{"டார்ச்","torch"},{"செல்ஃபி","selfie"},{"அலாரம்","alarm"},
        {"மெசேஜ்","message"},{"மெசேஜ்","message"},{"ஓபன்","open"},{"பண்ணு","pannu"},{"பண்ணி","panni"},
        {"ஹாய்னு போடு","hi"},{"ஹாய் போடு","hi"},{"ஹாய்னு","hi"},{"ஹாய்ன்னு","hi"},{"ஹாய்","hi"},{"மில்க்குக்கு","milk ku"},{"மில்க்","milk"},{"ஜாக்கு","jack"},{"ஜாக்","jack"},{"ஜாக","jack"},{"ஜேக்","jack"},{"அல்ட்ரான்","ultron"},{"ஆல்ட்ரான்","ultron"},{"அல்ட்ரா","ultron"},
        {"ஜார்விஸ்","jarvis"},{"கால்","call"},{"பேட்டரி","battery"},{"நேரம்","time"},{"மணி","mani"},
        {"நாளைக்கு","naalaikku"},{"அண்ணாக்கு","anna ku"},{"அண்ணா","anna"},{"சந்தானம்","santhanam"},
        {"ரேவதி","revathi"},{"கீர்த்தி","keerthi"},{"ஹனிஷா","hanisha"},{"தேஷிவன்","theshivan"},
        {"வால்யூம்","volume"},{"ஃபுல்","full"},{"ரிமைண்டர்","reminder"},{"நோட்","note"},{"கேப்ஷன்","caption"},
        {"பேக்","bag"},{"எவ்ளோ","evlo"},{"எவ்வளவு","evlo"},{"சொல்லு","sollu"},{"திற","open"},
        {"போடு","podu"},{"ரோடு மார்க்கிங்","road marking"},{"ரோடு","road"},{"மார்க்கிங்","marking"},{"போட்டோ","photo"},{"கேலரி","gallery"},{"திருவள்ளூர்","thiruvallur"},{"அக்கா","akka"},{"அக்காவுக்கு","akka ku"},{"தம்பி","thambi"},{"சார்","sir"},{"மேடம்","madam"},{"திறந்து","open"},{"ஆக்டிவேட்","open"},{"activate","open"},{"பாட்டு","song"},{"தேடு","search"},{"இன்னைக்கு","today"},{"தேதி","date"},
        {"வானிலை","weather"},{"மழை","rain"},{"வருமா","varuma"},{"டாலர்","dollar"},{"யூரோ","euro"},{"பவுண்ட்","pound"},{"திர்ஹாம்","dirham"},{"ரூபாய்","rupee"},{"கரன்சி","currency"},{"ஞாபகம்","memory"},{"வச்சுக்கோ","remember"},{"வச்சிருக்க","remembered"},{"மறந்துடு","forget"},{"டெலீட்","delete"},{"காலை","morning"},{"செய்தி","brief"},{"பத்தி","pathi"},{"யார்","yaar"},{"விக்கிப்பீடியா","wikipedia"},{"விஜய்","vijay"},{"விடையூர்","vijay"},{"கூப்பிடு","call"},{"போன் பண்ணு","call"},{"அனுப்புங்க","anuppu"},{"அனுப்பு","anuppu"},{"அனுப்பிடு","anuppu"}
    };
    // v19 English+Tamil: English command = Latin letters, no Tamil script
    public static boolean hasTamil(String s){return s!=null&&s.matches(".*[\\u0B80-\\u0BFF].*");}
    public static boolean isEnglish(String s){
        if(s==null||hasTamil(s))return false;
        String n=normalize(s);
        return n.matches(".*[a-z].*")&&has(n,"open","call","whatsapp","message","send","torch","battery","time","date","weather","alarm","volume","search","help","instagram","youtube","camera","settings","please","what","who","how","turn","switch","play","remind","remember","morning");
    }
    public static String normalize(String s){
        if(s==null)return "";
        s=s.toLowerCase(Locale.ROOT).trim();
        for(String[] r:REPL)s=s.replace(r[0],r[1]);
        s=s.replaceAll("[^a-z0-9\\u0B80-\\u0BFF ]"," ").replaceAll(" +"," ").trim();
        return s;
    }
    static String squash(String s){return normalize(s).replace(" ","");}
    static boolean has(String norm,String...keys){
        String sq=norm.replace(" ","");
        for(String k:keys) if(norm.contains(k)||sq.contains(k.replace(" ","")))return true;
        return false;
    }
    public static String route(String raw){
        String n=normalize(raw);
        // v11 PDF ideas
        if(has(n,"memory")&&(has(n,"delete","forget")))return "memory_delete";
        if(has(n,"memory")&&has(n,"remembered","enna","sollu","list"))return "memory_list";
        if(has(n,"remember","memory"))return "memory_save";
        if(has(n,"morning brief","morning news","kaalai","brief"))return "morning_brief";
        if(has(n,"weather","rain"))return "weather";
        if(has(n,"currency","dollar","euro","pound","dirham","yen","riyal"))return "currency";
        if(has(n,"wikipedia","pathi","who is","yaar"))return "wiki";
        // WhatsApp/message intent always wins over a stray/misheard
        // "call" word in the same sentence -- never route it to call.
        if(has(n,"whatsapp","message","anuppu"))return "whatsapp";
        if(has(n,"instagram"))return "instagram";
        if(has(n,"youtube")&&has(n,"search","song","podu"))return "youtube_search";
        if(has(n,"youtube"))return "youtube";
        if(has(n,"chrome"))return "chrome";
        if(has(n,"camera")&&!has(n,"selfie"))return "camera";
        if(has(n,"settings"))return "settings";
        if(has(n,"maps"))return "maps";
        if(has(n,"gmail"))return "gmail";
        if(has(n,"drive"))return "drive";
        if(has(n,"playstore"))return "playstore";
        if(has(n,"selfie"))return "selfie";
        if(has(n,"torch"))return "torch";
        if(has(n,"volume"))return "volume";
        if(has(n,"alarm"))return "alarm";
        if(has(n,"reminder"))return "reminder";
        if(has(n,"caption"))return "caption";
        if(has(n,"battery"))return "battery";
        if(has(n,"bag"))return "bag";
        if(has(n,"quotation","quote"))return "quotation";
        if(has(n,"note"))return "note";
        if(has(n,"call"))return "call";
        if(has(n,"time","mani evlo"))return "time";
        if(has(n,"date","today"))return "date";
        if(has(n,"search","google"))return "search";
        if(has(n,"song"))return "youtube_search";
        if(has(n,"help","enna panna"))return "help";
        if(n.matches(".*\\d+\\s*(plus|minus|perukku|vagu|\\+|-|x).*"))return "calc";
        return "unknown";
    }
    // Clear enough to execute from a partial result without waiting for
    // the final: whatsapp needs name+message, call needs a name, other
    // known routes are complete on their own keyword.
    public static boolean isClearCommand(String raw){
        String r=route(raw);
        if(r.equals("unknown"))return false;
        if(r.equals("whatsapp"))return parseMessage(raw)!=null;
        if(r.equals("call"))return parseCall(raw)!=null;
        return true;
    }
    // returns [name, message] or null
    public static String[] parseMessage(String raw){
        String n=stripWake(raw); // leading "Ultron" wake only; contact named Jack later stays
        n=n.replace("whatsapp"," ").replace("message"," ").replace("open"," ")
           .replace("anuppu"," ").replace("send"," ")
           .replace("pannu"," ").replace("panni"," ").replace("ultron"," ").replace("jarvis"," ")
           .replaceAll(" +"," ").trim();
        // remove leading la
        if(n.startsWith("la "))n=n.substring(3);
        String[] t=n.split(" ");
        List<String> toks=new ArrayList<>();
        // "hi podu" / "ஹாய்னு போடு" = put/send hi: podu/nu are filler here
        for(String x:t)if(!x.isEmpty()&&!x.equals("la")&&!x.equals("podu"))toks.add(x);
        if(toks.size()>2&&toks.get(toks.size()-1).equals("nu"))toks.remove(toks.size()-1);
        if(toks.size()<2)return null;
        int ku=toks.indexOf("ku");
        if(ku>0&&ku<toks.size()-1){
            return new String[]{join(toks,0,ku),join(toks,ku+1,toks.size())};
        }
        // name = first token (+anna), rest = message
        int nameEnd=1;
        if(toks.size()>2&&toks.get(1).equals("anna"))nameEnd=2;
        return new String[]{join(toks,0,nameEnd),join(toks,nameEnd,toks.size())};
    }
    // ---- v5: wake word is "Jack" only (Ultron/Milk/Jarvis removed) ----
    // Word-boundary + leading position only: "Ultron" / "அல்ட்ரான்" / "Ultron call Vijay"
    // wake; "Jack" inside command text ("call Jack", "message Jack hi",
    // own reply "சொல்லு Jack") must NOT false-trigger.
    static final String[] WAKE={"ultron"};
    static boolean isWakeToken(String t){
        // fuzzy mishears of "Ultron" (Tamil accent: altron/ultran)
        return t.equals("ultron")||t.equals("altron")||t.equals("ultran")||t.equals("altran")||t.equals("ultronn");
    }
    public static boolean containsWake(String raw){
        String n=normalize(raw);
        if(n.isEmpty())return false;
        return isWakeToken(n.split(" ")[0]);
    }
    // command spoken together with wake word, or "" if wake only.
    // Non-leading words untouched (may be contact names).
    public static String stripWake(String raw){
        String n=normalize(raw);
        if(n.isEmpty())return n;
        String[] t=n.split(" ",2);
        if(isWakeToken(t[0]))return t.length>1?t[1].trim():"";
        return n;
    }
    // returns contact name to call, or null. "call Santhanam anna" / "சந்தானம் அண்ணாக்கு கால் பண்ணு" / "call Milk"
    public static String parseCall(String raw){
        String n=stripWake(raw);
        if(!has(n,"call"))return null;
        List<String> toks=new ArrayList<>();
        for(String t:n.split(" ")){
            if(t.isEmpty()||t.equals("call")||t.equals("pannu")||t.equals("panni")||t.equals("ku")
               ||t.equals("please")||t.equals("phone"))continue;
            toks.add(t);
        }
        if(toks.isEmpty())return null;
        return join(toks,0,toks.size());
    }
    static String join(List<String>t,int a,int b){StringBuilder s=new StringBuilder();
        for(int i=a;i<b;i++){if(s.length()>0)s.append(' ');s.append(t.get(i));}return s.toString();}
    public static double firstNumber(String raw){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(\\d+(\\.\\d+)?)").matcher(raw);
        return m.find()?Double.parseDouble(m.group(1)):-1;
    }
    public static double[] numbers(String raw){
        List<Double> out=new ArrayList<>();
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(\\d+(\\.\\d+)?)").matcher(raw);
        while(m.find())out.add(Double.parseDouble(m.group(1)));
        double[] r=new double[out.size()];for(int i=0;i<r.length;i++)r[i]=out.get(i);return r;
    }

    // ---- v2: contact matching ----
    static final String[] HONOR={"anna","akka","thambi","sir","madam","bro","brother","sister","ayya","amma","appa","uncle","aunty","ji"};
    public static String stripHonor(String name){
        String n=normalize(name); List<String> out=new ArrayList<>();
        for(String t:n.split(" ")) { boolean h=false; for(String x:HONOR) if(t.equals(x))h=true;
            if(!h&&!t.equals("ku")&&!t.isEmpty())out.add(t); }
        return join(out,0,out.size());
    }
    // basic Tamil -> Latin transliteration for names not in REPL table
    public static String translit(String s){
        if(s==null)return "";
        String[][] m={{"அ","a"},{"ஆ","aa"},{"இ","i"},{"ஈ","ee"},{"உ","u"},{"ஊ","oo"},{"எ","e"},{"ஏ","ae"},{"ஐ","ai"},{"ஒ","o"},{"ஓ","oo"},{"ஔ","au"},
        {"க","ka"},{"ங","nga"},{"ச","sa"},{"ஞ","nya"},{"ட","ta"},{"ண","na"},{"த","tha"},{"ந","na"},{"ப","pa"},{"ம","ma"},{"ய","ya"},{"ர","ra"},{"ல","la"},{"வ","va"},{"ழ","zha"},{"ள","la"},{"ற","ra"},{"ன","na"},
        {"ஜ","ja"},{"ஷ","sha"},{"ஸ","sa"},{"ஹ","ha"},{"க்ஷ","ksha"},
        {"ா","aa"},{"ி","i"},{"ீ","ee"},{"ு","u"},{"ூ","oo"},{"ெ","e"},{"ே","ae"},{"ை","ai"},{"ொ","o"},{"ோ","oo"},{"ௌ","au"},{"்",""},{"ஃ",""}};
        String out=s;
        // longest first already roughly; apply vowel signs after consonants handling: simple replace works for skeleton
        for(String[] r:m) out=out.replace(r[0],r[1]);
        return out;
    }
    static String latin(String name){
        String n=stripHonor(name);
        n=translit(n);
        return n.replaceAll("[^a-z0-9 ]"," ").replaceAll(" +"," ").trim();
    }
    static String skeleton(String s){ // consonants only, collapse doubles, unify variants
        String x=latin(s).replace(" ","")
          .replace("th","t").replace("dh","d").replace("bh","b").replace("ph","f")
          .replace("zh","l").replace("sh","s").replace("ch","s").replace("ck","k")
          .replaceAll("[aeiou]","").replaceAll("(.)\\1+","$1");
        return x;
    }
    static int edit(String a,String b){
        int[][] d=new int[a.length()+1][b.length()+1];
        for(int i=0;i<=a.length();i++)d[i][0]=i;
        for(int j=0;j<=b.length();j++)d[0][j]=j;
        for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++)
            d[i][j]=Math.min(Math.min(d[i-1][j]+1,d[i][j-1]+1),d[i-1][j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
        return d[a.length()][b.length()];
    }
    // score 0..100 spoken name vs contact display name
    public static int contactScore(String spoken,String contact){
        String a=latin(spoken), b=latin(contact);
        if(a.isEmpty()||b.isEmpty())return 0;
        String as=a.replace(" ",""), bs=b.replace(" ","");
        if(as.equals(bs))return 100;
        // token match: all spoken tokens appear in contact tokens
        String[] at=a.split(" "), bt=b.split(" ");
        int tokHit=0; for(String t:at){for(String u:bt)if(t.equals(u))tokHit++;}
        // spoken name is exactly a word in the contact ("Santhosh" in
        // "Santhosh Kumar"): near-exact, beats similar names outright
        if(tokHit==at.length&&at.length>0)return at.length==bt.length?100:98;
        if(bs.startsWith(as)||as.startsWith(bs))return 85;
        if(bs.contains(as))return 78;
        String ska=skeleton(spoken), skb=skeleton(contact);
        if(!ska.isEmpty()&&ska.equals(skb))return 88;
        if(!ska.isEmpty()&&(skb.startsWith(ska)||ska.startsWith(skb)))return 72;
        int e=edit(as,bs);
        if(e<=1&&as.length()>=4)return 75;
        if(e<=2&&as.length()>=6)return 65;
        int es=edit(ska,skb);
        if(es<=1&&ska.length()>=3)return 68;
        if(tokHit>0)return 55;
        return 0;
    }

    // v17: exact/strong winner calls directly, no 1/2/3 list.
    // scores sorted desc. Returns winner index 0, or -1 to ask.
    public static int clearWinner(List<Integer> scores){
        if(scores==null||scores.isEmpty())return -1;
        if(scores.size()==1)return 0;
        int top=scores.get(0),second=scores.get(1);
        if(top>=90&&(second<85||top-second>=8))return 0;
        if(top>=85&&top-second>=10)return 0;
        if(top>=75&&top-second>=18)return 0;
        return -1;
    }
    // Candidates worth asking about: truly close only, max 3.
    public static int choiceCount(List<Integer> scores){
        if(scores==null||scores.isEmpty())return 0;
        int top=scores.get(0),n=0;
        for(int sc:scores){if(n>=3)break;
            if(sc>=Math.max(75,top-10))n++;else break;}
        return Math.max(n,1);
    }
    // Number choice: 1 / one / ஒன்னு / ஒண்ணு / முதல் / first etc.
    // Returns 0-based index or -1.
    public static int choiceIndex(String raw,int size){
        if(raw==null)return -1;
        String r=raw.trim().toLowerCase(Locale.ROOT)
            .replace("௧","1").replace("௨","2").replace("௩","3");
        String n=normalize(r);
        String[][] words={
            {"1","one","onnu","ondru","onnu","first","mudhal","mudhalavadhu","ஒன்னு","ஒண்ணு","ஒன்று","முதல்","முதலாவது"},
            {"2","two","rendu","irandu","second","irandavadhu","ரெண்டு","இரண்டு","இரண்டாவது"},
            {"3","three","moonu","moondru","third","moondravadhu","மூணு","மூன்று","மூன்றாவது"}};
        // exact digit token first (avoid "21" matching "1")
        for(String t:(r+" "+n).split("[^a-z0-9\u0B80-\u0BFF]+")){
            for(int i=0;i<words.length&&i<size;i++)
                for(String w:words[i])if(t.equals(w))return i;
        }
        // phrase contains (e.g. "number one", "முதல் ஆள்")
        for(int i=0;i<words.length&&i<size;i++)
            for(String w:words[i])
                if(w.length()>1&&(r.contains(w)||n.contains(w)))return i;
        return -1;
    }
    public static String normalizeIndianNumber(String num){
        if(num==null)return null;
        String d=num.replaceAll("[^0-9]","");
        if(d.startsWith("00"))d=d.substring(2);
        if(d.length()==10)d="91"+d;
        else if(d.length()==11&&d.startsWith("0"))d="91"+d.substring(1);
        else if(d.length()==12&&d.startsWith("91")){/*ok*/}
        else if(d.length()<10)return null;
        return d;
    }
    // ---- v2: generic app launcher matching ----
    public static String appQuery(String raw){
        String n=stripWake(raw);
        String[] drop={"open","pannu","panni","activate","ultron","jarvis","milk","app","application","please","konjam","seekiram"};
        List<String> out=new ArrayList<>();
        for(String t:n.split(" ")){boolean d=false;for(String x:drop)if(t.equals(x))d=true;
            if(!d&&!t.isEmpty())out.add(t);}
        return join(out,0,out.size());
    }
    public static int appScore(String query,String label){
        String q=latin(query), l=latin(label);
        if(q.isEmpty()||l.isEmpty())return 0;
        String qs=q.replace(" ",""), ls=l.replace(" ","");
        if(qs.equals(ls))return 100;
        // aliases: photo <-> photos/gallery, gallery <-> photos
        if((qs.equals("photo")||qs.equals("photos"))&&ls.contains("photo"))return 95;
        if((qs.equals("photo")||qs.equals("photos"))&&ls.contains("gallery"))return 88;
        if(qs.equals("gallery")&&(ls.contains("photo")||ls.contains("gallery")))return 90;
        String[] qt=q.split(" "), lt=l.split(" ");
        int hit=0;for(String t:qt){for(String u:lt)if(t.equals(u))hit++;}
        if(hit==qt.length&&qt.length>0)return 92;
        if(ls.startsWith(qs))return 85;
        if(ls.contains(qs))return 78;
        String ska=skeleton(query),skb=skeleton(label);
        if(!ska.isEmpty()&&ska.equals(skb))return 88;
        if(!ska.isEmpty()&&skb.startsWith(ska))return 72;
        int e=edit(qs,ls);
        if(e<=1&&qs.length()>=4)return 75;
        if(e<=2&&qs.length()>=7)return 65;
        if(hit>0)return 55;
        return 0;
    }
    // ---- v5: female Tamil voice preference (soft/melting) ----
    // Google Android TTS names don't reliably encode gender; heuristic:
    // explicit female/woman hints win, ta-in-x-tac preferred, tad (Jack's
    // current voice) deprioritised, explicit male hints last.
    public static int voiceScore(String name){
        if(name==null)return 0;
        String n=name.toLowerCase(Locale.ROOT);
        int s=0;
        if(n.contains("female")||n.contains("woman")||n.contains("girl")||n.contains("lady")
            ||n.contains("pallavi")||n.contains("malar")||n.contains("meena")
            ||n.contains("kavitha")||n.contains("ananya")||n.contains("priya"))s+=100;
        else if(n.contains("male")||n.contains("man")||n.contains("boy")
            ||n.contains("valluvar")||n.contains("arun")||n.contains("kumar"))s-=100;
        if(n.contains("-x-tac-")||n.endsWith("-x-tac"))s+=80;
        else if(n.contains("-x-tae-")||n.endsWith("-x-tae"))s+=60;
        else if(n.contains("-x-taa-")||n.endsWith("-x-taa"))s+=50;
        else if(n.contains("-x-tad-")||n.endsWith("-x-tad"))s-=40;
        else if(n.contains("-x-taf-")||n.endsWith("-x-taf"))s-=30;
        else if(n.contains("-x-tab-")||n.endsWith("-x-tab"))s-=20;
        if(n.contains("-local"))s+=10; // offline, no network delay
        return s;
    }

    // ---- v11 parsers ----
    public static String[] parseCurrency(String raw){
        String n=normalize(raw);
        String code="USD",name="dollar";
        if(has(n,"euro")){code="EUR";name="euro";}
        else if(has(n,"pound")){code="GBP";name="pound";}
        else if(has(n,"dirham")){code="AED";name="dirham";}
        else if(has(n,"riyal")){code="SAR";name="riyal";}
        else if(has(n,"yen")){code="JPY";name="yen";}
        double amt=firstNumber(raw); if(amt<0)amt=1;
        return new String[]{String.valueOf(amt),code,name};
    }
    public static String parseWiki(String raw){
        String t=raw==null?"":raw.trim();
        t=t.replaceAll("(?i)wikipedia|who is|what is|pathi|sollu|yaar|enna"," ");
        t=t.replace("பத்தி"," ").replace("சொல்லு"," ").replace("யார்"," ")
           .replace("விக்கிப்பீடியா"," ").replace("என்ன"," ");
        // strip leading wake Ultron
        t=t.replaceAll("(?i)^(ultron|altron)\\s+","").replaceAll("^அல்ட்ரான்\\s+","");
        return t.replaceAll(" +"," ").trim();
    }
    public static String parseMemory(String raw){
        String t=raw==null?"":raw.trim();
        // text after remember phrase, either script
        String[] marks={"ஞாபகம் வச்சுக்கோ","ஞாபகம் வைச்சுக்கோ","remember","memory"};
        for(String m:marks){int i=t.toLowerCase(Locale.ROOT).indexOf(m);
            if(i>=0)return t.substring(i+m.length()).replaceAll("^[ :,-]+","").trim();}
        return t;
    }
    // index of best label or -1 (threshold 65)
    public static int bestApp(String raw,List<String> labels){
        String q=appQuery(raw); int best=-1,bs=0;
        for(int i=0;i<labels.size();i++){int sc=appScore(q,labels.get(i));
            if(sc>bs){bs=sc;best=i;}}
        return bs>=65?best:-1;
    }
}
