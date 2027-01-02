import com.jack.fivelakh.BankParser;

public class TestBankParser {
    static int pass = 0, fail = 0;

    static void check(String name, BankParser.Result r, boolean isBank, String bank,
                      String type, Double amount, Double balance) {
        boolean ok = r.isBank == isBank
                && (bank == null || bank.equals(r.bank))
                && (type == null || type.equals(r.type))
                && (amount == null ? !r.hasAmount : r.hasAmount && Math.abs(r.amount - amount) < 0.001)
                && (balance == null ? !r.hasBalance : r.hasBalance && Math.abs(r.balance - balance) < 0.001);
        if (ok) { pass++; System.out.println("PASS " + name); }
        else {
            fail++;
            System.out.println("FAIL " + name + " -> isBank=" + r.isBank + " bank=" + r.bank
                    + " type=" + r.type + " amount=" + (r.hasAmount ? r.amount : "-")
                    + " balance=" + (r.hasBalance ? r.balance : "-"));
        }
    }

    public static void main(String[] args) {
        // IDBI credit with amount AND balance — balance must not become amount
        check("idbi credit+balance",
            BankParser.parse("com.android.mms", "VM-IDBIBK",
                "Dear Customer, Rs. 6,631.00 credited to your IDBI Bank A/c XX1234. Avl Bal: Rs. 9,817.00"),
            true, "IDBI Bank", "credit", 6631.0, 9817.0);
        // IDBI debit, balance first in text
        check("idbi debit balance-first",
            BankParser.parse("com.idbi.bank", "IDBI Bank",
                "Avl Bal Rs.3,186.50. Rs.2,700 debited from A/c XX1234 towards EMI."),
            true, "IDBI Bank", "debit", 2700.0, 3186.5);
        // Balance only
        check("idbi balance only",
            BankParser.parse("com.android.mms", "AD-IDBIBN",
                "Your IDBI Bank account available balance is Rs. 12,450.75"),
            true, "IDBI Bank", "balance", null, 12450.75);
        // Axis debit with Dr and updated balance
        check("axis debit",
            BankParser.parse("com.axis.mobile", "Axis Bank",
                "INR 1,310.00 debited from Axis Bank A/c XX999. Updated balance: INR 8,507.00"),
            true, "Axis", "debit", 1310.0, 8507.0);
        // Axis credit, amount after 'credited with'
        check("axis credit",
            BankParser.parse("com.android.mms", "VM-AXISBK",
                "Your Axis Bank account has been credited with Rs. 25,000. Avl. Bal. Rs. 33,507.00"),
            true, "Axis", "credit", 25000.0, 33507.0);
        // UPI paid, no balance
        check("upi paid no balance",
            BankParser.parse("com.idbi.bank", "IDBI Bank",
                "Rs.500 paid via UPI from your IDBI Bank account."),
            true, "IDBI Bank", "debit", 500.0, null);
        // EMI debit mentioning loan — v1.9 dropped these
        check("loan emi debit kept",
            BankParser.parse("com.android.mms", "VM-IDBIBK",
                "Rs.2,385 debited from IDBI Bank A/c for loan EMI. Avl Bal Rs.7,432.00"),
            true, "IDBI Bank", "debit", 2385.0, 7432.0);
        // OTP rejected
        check("otp rejected",
            BankParser.parse("com.idbi.bank", "IDBI Bank",
                "Your OTP is 123456 for transaction of Rs.5,000. Do not share."),
            false, null, null, null, null);
        // Offer rejected
        check("offer rejected",
            BankParser.parse("com.axis.mobile", "Axis Bank",
                "Get cashback up to Rs.500 offer on your Axis Bank card. Apply now!"),
            false, null, null, null, null);
        // WhatsApp rejected even with bank words
        check("whatsapp rejected",
            BankParser.parse("com.whatsapp", "Jack",
                "IDBI Bank Rs.5,000 credited Avl Bal Rs.9,000"),
            false, null, null, null, null);
        // Balance equals amount (edge: full balance credited)
        check("amount equals balance",
            BankParser.parse("com.android.mms", "VM-IDBIBK",
                "Rs.1,000 credited to IDBI Bank A/c. Avl Bal: Rs.1,000.00"),
            true, "IDBI Bank", "credit", 1000.0, 1000.0);
        // Indian comma format lakhs
        check("lakh commas",
            BankParser.parse("com.android.mms", "AD-IDBIBK",
                "Rs.1,50,000 credited to IDBI Bank A/c. Available balance Rs.2,75,430.50"),
            true, "IDBI Bank", "credit", 150000.0, 275430.5);
        // Dr suffix
        check("dr suffix",
            BankParser.parse("com.android.mms", "VM-AXISBK",
                "Axis Bank A/c debited Rs. 750/- Dr. Bal: Rs. 4,250"),
            true, "Axis", "debit", 750.0, 4250.0);
        // Non-bank noise
        check("noise rejected",
            BankParser.parse("com.example.app", "News",
                "Gold price Rs.7,000 per gram today"),
            false, null, null, null, null);

        System.out.println(pass + "/" + (pass + fail) + " passed");
        if (fail > 0) System.exit(1);
    }
}
