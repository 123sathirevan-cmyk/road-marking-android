package com.jack.fivelakh;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses bank SMS / notification text. Pure Java so it is unit-testable.
 *  Key fix vs v1.9: the available-balance figure is found FIRST with
 *  high-priority patterns, that span is removed, and only then is the
 *  transaction amount searched — so the balance can never be mistaken
 *  for the credit/debit amount (or vice versa). */
public class BankParser {
    public static class Result {
        public boolean isBank = false;
        public String bank = "";
        public String type = "balance"; // credit | debit | balance
        public boolean hasAmount = false;
        public double amount = 0;
        public boolean hasBalance = false;
        public double balance = 0;
    }

    private static final String NUM = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String CUR = "(?:\\u20B9|Rs\\.?|INR)\\s*";

    // Balance patterns, most specific first. Group 1 = number.
    private static final Pattern[] BALANCE_PATTERNS = {
        Pattern.compile("(?i)(?:avl\\.?\\s*bal\\.?|available\\s+balance|avail\\.?\\s*bal\\.?)\\s*(?:is\\s*)?[:\\-=]?\\s*" + CUR + "?" + NUM),
        Pattern.compile("(?i)(?:updated\\s+balance|current\\s+balance|closing\\s+balance|new\\s+balance|balance\\s+amt\\.?)\\s*(?:is\\s*)?[:\\-=]?\\s*" + CUR + "?" + NUM),
        Pattern.compile("(?i)\\bbalance\\s*(?:is\\s*)?[:\\-=]\\s*" + CUR + "?" + NUM),
        Pattern.compile("(?i)\\bbal\\.?\\s*[:\\-=]\\s*" + CUR + "?" + NUM),
        Pattern.compile("(?i)\\bbalance\\s+is\\s+" + CUR + NUM),
    };

    // Transaction amount patterns (searched after balance span removed).
    private static final Pattern[] AMOUNT_PATTERNS = {
        Pattern.compile("(?i)" + CUR + NUM + "\\s*(?:/-)?\\s*(?:has been\\s+|is\\s+|was\\s+)?(credited|debited|paid|received|spent|withdrawn|deposited)"),
        Pattern.compile("(?i)(credited|debited|received|paid|deposited|withdrawn|spent|credit of|debit of|withdrawal of|deposit of|txn amount|transaction amount|amount)[^0-9\\u20B9]{0,40}" + CUR + NUM),
        Pattern.compile("(?i)(?:credited|debited|spent|paid|received)(?:\\s+(?:by|with|of))?\\s*[:\\-]?\\s*" + CUR + "?" + NUM + "\\b"),
        Pattern.compile("(?i)\\b" + NUM + "\\s*(?:has been\\s+|is\\s+|was\\s+)?(credited|debited)\\b"),
        Pattern.compile("(?i)" + CUR + NUM + "\\s*(?:/-)?\\s*(Dr|Cr)\\b"),
    };

    // {display name, keywords in package/title/text, sender codes}
    private static final String[][] BANKS = {
        {"Slice", "slice", "slice"},
        {"IDBI Bank", "idbi bank,idbibank,idbi,com.idbi", "idbibk,idbibn,idbi"},
        {"SBI", "sbi,state bank", "sbiinb,sbipsg,sbibnk,sbiatm,sbicrd,sbi"},
        {"HDFC", "hdfc", "hdfcbk,hdfcbn,hdfc"},
        {"ICICI", "icici", "icicib,icicbk,icici"},
        {"Axis", "axis bank,axisbank,com.axis", "axisbk,axisbn,axis"},
        {"Kotak", "kotak", "kotakb,kotak"},
        {"PNB", "punjab national,pnb", "pnbsms,pnbbnk,pnb"},
        {"Canara", "canara", "canbnk,canara"},
        {"Indian Bank", "indian bank,indianbank,indbank", "indbnk,indian"},
        {"Bank of Baroda", "bank of baroda,bankofbaroda,bobworld", "bobtxn,bobsms,baroda,bob"},
        {"City Union Bank", "city union,cityunion", "cubank,cityunion,cub"},
        {"Union Bank", "union bank,unionbank", "unionb,uboi,union"},
        {"IDFC First", "idfcfirst,idfc first,idfc", "idfcbk,idfcfirst,idfc"},
        {"AU Bank", "au small,ausmallfinance,aubank,au bank", "aubank,au"},
        {"Federal Bank", "federal bank,federalbank", "fedbnk,federal"},
        {"IndusInd", "indusind", "indusb,indus,indusind"},
        {"Yes Bank", "yes bank,yesbank", "yesbnk,yesbank"},
        {"Paytm Payments Bank", "paytm payments bank,paytm bank", "pytmbk,paytm"},
        {"Airtel Payments Bank", "airtel payments bank,airtel bank", "airbnk,airtel"},
        {"RBL Bank", "rbl bank,rblbank", "rblbnk,rbl"},
        {"Bandhan Bank", "bandhan", "bandhn,bandhan"},
        {"Tamilnad Mercantile Bank", "tamilnad mercantile,tmbank", "tmbank,tmb"},
        {"Karur Vysya Bank", "karur vysya,kvbank", "kvbank,kvb"},
        {"DCB Bank", "dcb bank,dcbbank", "dcbbnk,dcb"},
        {"Central Bank", "central bank of india,centralbank", "cbin,central"},
        {"Bank of India", "bank of india,bankofindia", "boiind,bankofindia,boi"},
        {"Bank of Maharashtra", "bank of maharashtra,mahabank", "mahabk,mahabank"},
        {"UCO Bank", "uco bank,ucobank", "ucobnk,uco"},
        {"Punjab & Sind Bank", "punjab and sind,punjab & sind,psbindia", "psb,psbindia"},
        {"J&K Bank", "j&k bank,jkbank,jammu and kashmir bank", "jkbank"},
        {"Karnataka Bank", "karnataka bank,karnatakabank", "ktkbnk,karnataka"},
        {"South Indian Bank", "south indian bank,southindianbank", "sib,soib"},
        {"Dhanlaxmi Bank", "dhanlaxmi", "dhanbk,dhanlaxmi"},
        {"CSB Bank", "csb bank,csbbank,catholic syrian", "csbbnk,csb"},
        {"Equitas Bank", "equitas", "equitas"},
        {"Ujjivan Bank", "ujjivan", "ujjivan"},
        {"Jana Bank", "jana small,jana bank,janabank", "janabk,jana"},
        {"ESAF Bank", "esaf", "esaf"},
        {"Utkarsh Bank", "utkarsh", "utkarsh"},
        {"Suryoday Bank", "suryoday", "suryoday"},
        {"Unity Bank", "unity small,unity bank,unitybank", "unity"},
        {"Shivalik Bank", "shivalik", "shivalik"},
        {"Capital Bank", "capital small,capital bank", "capital"},
        {"Fincare Bank", "fincare", "fincare"},
        {"NSDL Payments Bank", "nsdl payments,nsdl bank", "nsdl"},
        {"Jio Payments Bank", "jio payments,jio bank", "jiobnk,jiobank"},
        {"India Post Payments Bank", "india post payments,ippb", "ippb"},
        {"Fino Payments Bank", "fino payments,fino bank", "finobk,fino"},
    };

    private static double num(String s) {
        try { return Double.parseDouble(s.replace(",", "")); }
        catch (Exception e) { return -1; }
    }

    private static boolean containsAny(String hay, String csv) {
        for (String k : csv.split(",")) {
            k = k.trim();
            if (!k.isEmpty() && hay.contains(k)) return true;
        }
        return false;
    }

    static String detectBank(String pkg, String title, String text) {
        String p = (pkg == null ? "" : pkg).toLowerCase(Locale.ROOT);
        String t = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase(Locale.ROOT);
        // Sender codes appear in SMS notification titles like "VM-IDBIBK" / "AD-AXISBK".
        String sender = (title == null ? "" : title).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", " ");
        for (String[] b : BANKS) {
            if (containsAny(p, b[1])) return b[0];
        }
        for (String[] b : BANKS) {
            for (String code : b[2].split(",")) {
                code = code.trim();
                if (code.length() >= 3 && (" " + sender + " ").contains(code)) return b[0];
            }
        }
        for (String[] b : BANKS) {
            if (containsAny(t, b[1])) return b[0];
        }
        return "";
    }

    private static String extractBankName(String text) {
        if (text == null) return "";
        Matcher m = Pattern.compile("\\b([A-Z][A-Za-z&.'-]+(?: [A-Z][A-Za-z&.'-]+){0,3} Bank)\\b").matcher(text);
        if (m.find()) {
            String name = m.group(1).replaceFirst("(?i)^(dear|your|the|from|to|in|at) ", "");
            if (!name.equalsIgnoreCase("bank")) return name;
        }
        return "";
    }

    public static Result parse(String pkg, String title, String text) {
        Result r = new Result();
        if (pkg == null) pkg = "";
        if (title == null) title = "";
        if (text == null) text = "";
        String p = pkg.toLowerCase(Locale.ROOT);
        if (p.contains("whatsapp") || p.contains("telegram") || p.contains("instagram")
                || p.contains("facebook") || p.contains("messenger")) return r;

        String all = (title + " " + text).trim();
        String low = all.toLowerCase(Locale.ROOT);

        // Never record OTP / promo. (v1.9 also rejected anything with "loan",
        // which dropped real EMI-debit messages that mention a loan account.)
        if (low.contains("otp") || low.contains("one time password") || low.contains("verification code")) return r;
        boolean promo = low.contains("offer") || low.contains("cashback up to") || low.contains("pre-approved")
                || low.contains("discount") || low.contains("apply now") || low.contains("win ");
        if (low.contains("credit card") && !low.contains("credited") && !low.contains("debited")) return r;

        // 1) Balance first, most specific pattern wins.
        String rest = all;
        for (Pattern pat : BALANCE_PATTERNS) {
            Matcher m = pat.matcher(all);
            if (m.find()) {
                double v = num(m.group(1));
                if (v >= 0) {
                    r.hasBalance = true;
                    r.balance = v;
                    rest = all.substring(0, m.start()) + " " + all.substring(m.end());
                    break;
                }
            }
        }

        // 2) Transaction amount from the remaining text (balance span removed).
        String restLow = rest.toLowerCase(Locale.ROOT);
        for (Pattern pat : AMOUNT_PATTERNS) {
            Matcher m = pat.matcher(rest);
            if (m.find()) {
                // group layout differs per pattern: number is the numeric group.
                String numStr = null, word = null;
                for (int g = 1; g <= m.groupCount(); g++) {
                    String gv = m.group(g);
                    if (gv == null) continue;
                    if (gv.matches("[0-9][0-9,]*(\\.[0-9]{1,2})?")) numStr = gv;
                    else word = gv;
                }
                if (numStr == null) continue;
                double v = num(numStr);
                if (v <= 0) continue;
                r.hasAmount = true;
                r.amount = v;
                if (word != null) {
                    String w = word.toLowerCase(Locale.ROOT);
                    if (w.startsWith("credit") || w.equals("cr") || w.equals("received") || w.equals("deposited")) r.type = "credit";
                    else if (w.startsWith("debit") || w.equals("dr") || w.equals("paid") || w.equals("spent") || w.equals("withdrawn")) r.type = "debit";
                }
                break;
            }
        }

        // 3) Type from keywords if amount pattern did not carry it.
        if (r.hasAmount && r.type.equals("balance")) {
            if (restLow.contains("credited") || restLow.contains("credit of") || restLow.contains("received")
                    || restLow.contains("deposited") || restLow.contains("deposit of")) r.type = "credit";
            else if (restLow.contains("debited") || restLow.contains("debit of") || restLow.contains("spent")
                    || restLow.contains("paid") || restLow.contains("withdrawn") || restLow.contains("withdrawal of")
                    || restLow.contains("payment of") || restLow.contains("payment successful") || restLow.contains("upi")) r.type = "debit";
        }

        if (!r.hasAmount && !r.hasBalance) return r;
        if (promo && !r.hasBalance) return r;

        String bank = detectBank(pkg, title, text);
        if (bank.isEmpty()) bank = extractBankName(all);
        boolean bankish = !bank.isEmpty() || low.contains("avl bal") || low.contains("available balance")
                || low.contains("a/c") || low.contains("acct") || low.contains("account")
                || low.contains("txn") || low.contains("transaction");
        if (!bankish) return r;

        r.isBank = true;
        r.bank = bank.isEmpty() ? "Bank" : bank;
        if (!r.hasAmount) r.type = "balance";
        return r;
    }
}
