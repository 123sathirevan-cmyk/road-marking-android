package com.thiruvallur.loanreminder;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Local-only storage. Starts empty; no sample data. */
public class Db extends SQLiteOpenHelper {
    private static Db instance;

    public static synchronized Db get(Context ctx) {
        if (instance == null) instance = new Db(ctx.getApplicationContext());
        return instance;
    }

    private Db(Context ctx) {
        super(ctx, "loan_reminder.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE loans(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " amount REAL NOT NULL, due_day INTEGER NOT NULL, total_months INTEGER DEFAULT 0,"
                + " already_paid INTEGER DEFAULT 0, note TEXT DEFAULT '')");
        db.execSQL("CREATE TABLE payments(id INTEGER PRIMARY KEY AUTOINCREMENT, loan_id INTEGER NOT NULL,"
                + " period TEXT NOT NULL, amount REAL NOT NULL, paid_date TEXT NOT NULL,"
                + " UNIQUE(loan_id, period))");
        db.execSQL("CREATE TABLE money(id INTEGER PRIMARY KEY AUTOINCREMENT, direction TEXT NOT NULL,"
                + " person TEXT NOT NULL, amount REAL NOT NULL, source TEXT DEFAULT '',"
                + " linked_loan TEXT DEFAULT '', entry_date TEXT DEFAULT '', return_date TEXT DEFAULT '',"
                + " note TEXT DEFAULT '')");
        db.execSQL("CREATE TABLE returns(id INTEGER PRIMARY KEY AUTOINCREMENT, money_id INTEGER NOT NULL,"
                + " amount REAL NOT NULL, return_on TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        // v1 only for now; future migrations must be additive.
    }

    // ---------- models ----------
    public static class Loan {
        public long id; public String name; public double amount; public int dueDay;
        public int totalMonths; public int alreadyPaid; public String note;
        public int paymentsCount; public boolean paidThisMonth;
        public int paidMonths() { return alreadyPaid + paymentsCount; }
        public int remainingMonths() {
            return totalMonths > 0 ? Math.max(0, totalMonths - paidMonths()) : -1;
        }
    }

    public static class Payment {
        public long id; public String period; public double amount; public String paidDate;
    }

    public static class Money {
        public long id; public String direction; public String person; public double amount;
        public String source; public String linkedLoan; public String entryDate;
        public String returnDate; public String note; public double returned;
        public double balance() { return Math.max(0, amount - returned); }
        public boolean settled() { return balance() <= 0.005; }
        public boolean isGiven() { return "given".equals(direction); }
    }

    public static class ReturnRec {
        public long id; public double amount; public String date;
    }

    // ---------- loans ----------
    public List<Loan> loans() {
        List<Loan> out = new ArrayList<>();
        String period = DateUtil.periodOfToday();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT l.*, (SELECT COUNT(*) FROM payments p WHERE p.loan_id=l.id) AS pc,"
                + " (SELECT COUNT(*) FROM payments p WHERE p.loan_id=l.id AND p.period=?) AS ptm"
                + " FROM loans l ORDER BY l.due_day, l.name", new String[]{period});
        while (c.moveToNext()) {
            Loan l = new Loan();
            l.id = c.getLong(c.getColumnIndexOrThrow("id"));
            l.name = c.getString(c.getColumnIndexOrThrow("name"));
            l.amount = c.getDouble(c.getColumnIndexOrThrow("amount"));
            l.dueDay = c.getInt(c.getColumnIndexOrThrow("due_day"));
            l.totalMonths = c.getInt(c.getColumnIndexOrThrow("total_months"));
            l.alreadyPaid = c.getInt(c.getColumnIndexOrThrow("already_paid"));
            l.note = c.getString(c.getColumnIndexOrThrow("note"));
            l.paymentsCount = c.getInt(c.getColumnIndexOrThrow("pc"));
            l.paidThisMonth = c.getInt(c.getColumnIndexOrThrow("ptm")) > 0;
            out.add(l);
        }
        c.close();
        return out;
    }

    public long saveLoan(Loan l) {
        ContentValues v = new ContentValues();
        v.put("name", l.name); v.put("amount", l.amount); v.put("due_day", l.dueDay);
        v.put("total_months", l.totalMonths); v.put("already_paid", l.alreadyPaid);
        v.put("note", l.note == null ? "" : l.note);
        if (l.id > 0) {
            getWritableDatabase().update("loans", v, "id=?", new String[]{String.valueOf(l.id)});
            return l.id;
        }
        return getWritableDatabase().insert("loans", null, v);
    }

    public void deleteLoan(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("payments", "loan_id=?", new String[]{String.valueOf(id)});
        db.delete("loans", "id=?", new String[]{String.valueOf(id)});
    }

    public boolean isPaidForPeriod(long loanId, String period) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM payments WHERE loan_id=? AND period=?",
                new String[]{String.valueOf(loanId), period});
        boolean r = c.moveToFirst() && c.getInt(0) > 0;
        c.close();
        return r;
    }

    public void markPaid(Loan l, String period) {
        ContentValues v = new ContentValues();
        v.put("loan_id", l.id); v.put("period", period); v.put("amount", l.amount);
        v.put("paid_date", java.time.LocalDate.now().format(DateUtil.ISO));
        getWritableDatabase().insertWithOnConflict("payments", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void unmarkPaid(long loanId, String period) {
        getWritableDatabase().delete("payments", "loan_id=? AND period=?",
                new String[]{String.valueOf(loanId), period});
    }

    public List<Payment> payments(long loanId) {
        List<Payment> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM payments WHERE loan_id=? ORDER BY period DESC",
                new String[]{String.valueOf(loanId)});
        while (c.moveToNext()) {
            Payment p = new Payment();
            p.id = c.getLong(c.getColumnIndexOrThrow("id"));
            p.period = c.getString(c.getColumnIndexOrThrow("period"));
            p.amount = c.getDouble(c.getColumnIndexOrThrow("amount"));
            p.paidDate = c.getString(c.getColumnIndexOrThrow("paid_date"));
            out.add(p);
        }
        c.close();
        return out;
    }

    // ---------- money given / taken ----------
    public List<Money> money() {
        List<Money> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT m.*, COALESCE((SELECT SUM(amount) FROM returns r WHERE r.money_id=m.id),0) AS ret"
                + " FROM money m ORDER BY m.entry_date DESC, m.id DESC", null);
        while (c.moveToNext()) {
            Money m = new Money();
            m.id = c.getLong(c.getColumnIndexOrThrow("id"));
            m.direction = c.getString(c.getColumnIndexOrThrow("direction"));
            m.person = c.getString(c.getColumnIndexOrThrow("person"));
            m.amount = c.getDouble(c.getColumnIndexOrThrow("amount"));
            m.source = c.getString(c.getColumnIndexOrThrow("source"));
            m.linkedLoan = c.getString(c.getColumnIndexOrThrow("linked_loan"));
            m.entryDate = c.getString(c.getColumnIndexOrThrow("entry_date"));
            m.returnDate = c.getString(c.getColumnIndexOrThrow("return_date"));
            m.note = c.getString(c.getColumnIndexOrThrow("note"));
            m.returned = c.getDouble(c.getColumnIndexOrThrow("ret"));
            out.add(m);
        }
        c.close();
        return out;
    }

    public long saveMoney(Money m) {
        ContentValues v = new ContentValues();
        v.put("direction", m.direction); v.put("person", m.person); v.put("amount", m.amount);
        v.put("source", nz(m.source)); v.put("linked_loan", nz(m.linkedLoan));
        v.put("entry_date", nz(m.entryDate)); v.put("return_date", nz(m.returnDate));
        v.put("note", nz(m.note));
        if (m.id > 0) {
            getWritableDatabase().update("money", v, "id=?", new String[]{String.valueOf(m.id)});
            return m.id;
        }
        return getWritableDatabase().insert("money", null, v);
    }

    public void deleteMoney(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("returns", "money_id=?", new String[]{String.valueOf(id)});
        db.delete("money", "id=?", new String[]{String.valueOf(id)});
    }

    public void addReturn(long moneyId, double amount, String dateIso) {
        ContentValues v = new ContentValues();
        v.put("money_id", moneyId); v.put("amount", amount); v.put("return_on", dateIso);
        getWritableDatabase().insert("returns", null, v);
    }

    public List<ReturnRec> returns(long moneyId) {
        List<ReturnRec> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM returns WHERE money_id=? ORDER BY return_on DESC, id DESC",
                new String[]{String.valueOf(moneyId)});
        while (c.moveToNext()) {
            ReturnRec r = new ReturnRec();
            r.id = c.getLong(c.getColumnIndexOrThrow("id"));
            r.amount = c.getDouble(c.getColumnIndexOrThrow("amount"));
            r.date = c.getString(c.getColumnIndexOrThrow("return_on"));
            out.add(r);
        }
        c.close();
        return out;
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
