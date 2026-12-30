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
        {"ஹாய்","hi"},{"மில்க்குக்கு","milk ku"},{"மில்க்","milk"},{"அல்ட்ரான்","ultron"},
        {"ஜார்விஸ்","jarvis"},{"கால்","call"},{"பேட்டரி","battery"},{"நேரம்","time"},{"மணி","mani"},
        {"நாளைக்கு","naalaikku"},{"அண்ணாக்கு","anna ku"},{"அண்ணா","anna"},{"சந்தானம்","santhanam"},
        {"ரேவதி","revathi"},{"கீர்த்தி","keerthi"},{"ஹனிஷா","hanisha"},{"தேஷிவன்","theshivan"},
        {"வால்யூம்","volume"},{"ஃபுல்","full"},{"ரிமைண்டர்","reminder"},{"நோட்","note"},{"கேப்ஷன்","caption"},
        {"பேக்","bag"},{"எவ்ளோ","evlo"},{"எவ்வளவு","evlo"},{"சொல்லு","sollu"},{"திற","open"},
        {"போடு","podu"},{"பாட்டு","song"},{"தேடு","search"},{"இன்னைக்கு","today"},{"தேதி","date"}
    };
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
        if(has(n,"whatsapp"))return "whatsapp";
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
    // returns [name, message] or null
    public static String[] parseMessage(String raw){
        String n=normalize(raw);
        n=n.replace("whatsapp"," ").replace("message"," ").replace("open"," ")
           .replace("pannu"," ").replace("panni"," ").replace("ultron"," ").replace("jarvis"," ")
           .replaceAll(" +"," ").trim();
        // remove leading la
        if(n.startsWith("la "))n=n.substring(3);
        String[] t=n.split(" ");
        List<String> toks=new ArrayList<>();
        for(String x:t)if(!x.isEmpty()&&!x.equals("la"))toks.add(x);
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
}
