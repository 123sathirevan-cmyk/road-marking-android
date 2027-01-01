package com.thiruvallur.loanreminder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    static final int BG = Color.parseColor("#12141A");
    static final int CARD = Color.parseColor("#1E222E");
    static final int CARD2 = Color.parseColor("#262B3A");
    static final int YELLOW = Color.parseColor("#F7C948");
    static final int TEXT = Color.parseColor("#F5F6FA");
    static final int MUTED = Color.parseColor("#A8AEC2");
    static final int GREEN = Color.parseColor("#3ECF8E");
    static final int RED = Color.parseColor("#FF6B6B");

    private Db db;
    private LinearLayout content;
    private int tab = 0; // 0 dashboard, 1 EMI, 2 given/taken
    private String loanSearch = "";
    private String moneySearch = "";
    private int moneyFilter = 0; // 0 all, 1 pending, 2 settled
    private Button[] tabButtons = new Button[3];

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = Db.get(this);
        Notifier.scheduleDaily(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
        }
        buildShell();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null) refresh();
    }

    // ---------------- shell ----------------
    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(8));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        header.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(12), 0, 0, 0);
        titleBox.addView(text("Loan Reminder", 24, TEXT, true));
        titleBox.addView(text("EMI · Given · Taken", 14, MUTED, false));
        header.addView(titleBox);
        root.addView(header);

        root.addView(laneDashes());

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(12), dp(10), dp(12), dp(4));
        String[] names = {"Home", "EMI Loans", "Given · Taken"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(names[i]);
            b.setTextSize(15);
            b.setAllCaps(false);
            b.setOnClickListener(v -> { tab = idx; refresh(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.setMargins(dp(3), 0, dp(3), 0);
            tabs.addView(b, lp);
            tabButtons[i] = b;
        }
        root.addView(tabs);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(8), dp(14), dp(28));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    private View laneDashes() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(2), dp(16), dp(2));
        for (int i = 0; i < 7; i++) {
            View dash = new View(this);
            dash.setBackground(round(YELLOW, 4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(5), 1);
            lp.setMargins(dp(4), 0, dp(4), 0);
            row.addView(dash, lp);
        }
        return row;
    }

    private void refresh() {
        for (int i = 0; i < 3; i++) {
            boolean sel = i == tab;
            tabButtons[i].setBackground(round(sel ? YELLOW : CARD2, 12));
            tabButtons[i].setTextColor(sel ? Color.BLACK : TEXT);
            tabButtons[i].setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
        }
        content.removeAllViews();
        if (tab == 0) showDashboard();
        else if (tab == 1) showLoans();
        else showMoney();
    }

    // ---------------- dashboard ----------------
    private void showDashboard() {
        List<Db.Loan> loans = db.loans();
        List<Db.Money> money = db.money();
        LocalDate today = LocalDate.now();

        double monthTotal = 0, monthPaid = 0;
        for (Db.Loan l : loans) {
            if (l.totalMonths > 0 && l.remainingMonths() == 0) continue;
            monthTotal += l.amount;
            if (l.paidThisMonth) monthPaid += l.amount;
        }
        double toReceive = 0, toRepay = 0;
        int overdue = 0;
        for (Db.Money m : money) {
            if (m.settled()) continue;
            if (m.isGiven()) toReceive += m.balance(); else toRepay += m.balance();
            LocalDate rd = DateUtil.parse(m.returnDate);
            if (rd != null && rd.isBefore(today)) overdue++;
        }
        List<String[]> upcoming = upcomingDues(loans, today, 30);
        int dueSoon = 0;
        for (String[] u : upcoming) if (Long.parseLong(u[3]) <= 2) dueSoon++;

        content.addView(text("Today is " + today.format(
                java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")), 15, MUTED, false));
        addSpace(10);

        // summary cards 2x2
        LinearLayout r1 = cardRow();
        r1.addView(summaryCard("This month EMI", Notifier.money(monthTotal),
                "Paid " + Notifier.money(monthPaid) + " · Left " + Notifier.money(monthTotal - monthPaid)), weight1());
        r1.addView(summaryCard("Due soon", String.valueOf(dueSoon + overdue),
                dueSoon + " EMI soon · " + overdue + " return overdue"), weight1());
        content.addView(r1);
        LinearLayout r2 = cardRow();
        r2.addView(summaryCard("To receive", Notifier.money(toReceive), "Money you gave"), weight1());
        r2.addView(summaryCard("To repay", Notifier.money(toRepay), "Money you took"), weight1());
        content.addView(r2);
        addSpace(6);

        if (monthTotal > 0) {
            ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress((int) Math.round(monthPaid * 100.0 / monthTotal));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(YELLOW));
            content.addView(pb, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));
            content.addView(text("This month paid: " + Notifier.money(monthPaid)
                    + " of " + Notifier.money(monthTotal), 14, MUTED, false));
            addSpace(10);
        }

        content.addView(sectionTitle("Coming EMI dues (30 days)"));
        if (upcoming.isEmpty()) {
            content.addView(emptyCard(loans.isEmpty()
                    ? "No loans yet.\nTap + Add Loan and enter your first EMI."
                    : "No EMI due in the next 30 days. 🎉"));
        } else {
            for (String[] u : upcoming) {
                long days = Long.parseLong(u[3]);
                LinearLayout c = card();
                LinearLayout line = rowBetween(
                        text(u[0], 17, TEXT, true),
                        badge(DateUtil.daysLabel(days), days < 0 ? RED : (days <= 2 ? YELLOW : CARD2),
                                days <= 2 && days >= 0 ? Color.BLACK : TEXT));
                c.addView(line);
                c.addView(text(Notifier.money(Double.parseDouble(u[1])) + " · " + u[2]
                        + (u[4].equals("paid") ? " · Paid ✓" : ""), 15, MUTED, false));
                content.addView(c);
                addSpace(8);
            }
        }

        addSpace(6);
        content.addView(bigButton("+ Add Loan", v -> loanForm(null)));
        addSpace(8);
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        Button g = bigButton("+ Money Given", v -> moneyForm(null, "given"));
        Button t = bigButton("+ Money Taken", v -> moneyForm(null, "taken"));
        LinearLayout.LayoutParams lp1 = weight1(); lp1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams lp2 = weight1(); lp2.setMargins(dp(4), 0, 0, 0);
        addRow.addView(g, lp1); addRow.addView(t, lp2);
        content.addView(addRow);
        addSpace(14);

        LinearLayout info = card();
        info.addView(text("🔔 Automatic reminders", 17, TEXT, true));
        info.addView(text("Every morning at about 8:30, this app checks by itself — "
                + "you do not need to open it. If an EMI is due today or in 2 days, "
                + "or money return date is near, a notification will come. "
                + "Please allow notifications for this app.", 15, MUTED, false));
        addSpaceIn(info, 8);
        info.addView(smallButton("Allow notifications", v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
            } else {
                Toast.makeText(this, "Notifications are on.", Toast.LENGTH_SHORT).show();
            }
        }));
        addSpaceIn(info, 6);
        info.addView(smallButton("Test notification", v -> {
            List<String> lines = Notifier.dueLines(this);
            if (lines.isEmpty()) {
                Notifier.show(this, "Loan Reminder", "Test ✓ Reminders are working.",
                        "Test ✓ Reminders are working. Nothing is due in the next 2 days.");
            } else {
                Notifier.checkAndNotify(this);
            }
            Toast.makeText(this, "Notification sent. Check the top of your phone.", Toast.LENGTH_LONG).show();
        }));
        content.addView(info);
        addSpace(10);
        content.addView(smallButton("Share summary (backup)", v -> shareSummary()));
    }

    /** [name, amount, prettyDate, days, paid/unpaid] sorted by date. */
    private List<String[]> upcomingDues(List<Db.Loan> loans, LocalDate today, int withinDays) {
        List<String[]> out = new ArrayList<>();
        for (Db.Loan l : loans) {
            if (l.totalMonths > 0 && l.remainingMonths() == 0) continue;
            LocalDate last = DateUtil.lastDue(l.dueDay, today);
            boolean lastPaid = db.isPaidForPeriod(l.id, DateUtil.periodOf(last));
            if (last.isBefore(today) && !lastPaid
                    && (last.getMonthValue() == today.getMonthValue() || l.paymentsCount > 0)) {
                out.add(new String[]{l.name, String.valueOf(l.amount), DateUtil.pretty(last),
                        String.valueOf(DateUtil.daysBetween(today, last)), "unpaid"});
            }
            LocalDate next = DateUtil.nextDue(l.dueDay, today);
            long days = DateUtil.daysBetween(today, next);
            if (days <= withinDays) {
                boolean paid = db.isPaidForPeriod(l.id, DateUtil.periodOf(next));
                out.add(new String[]{l.name, String.valueOf(l.amount), DateUtil.pretty(next),
                        String.valueOf(days), paid ? "paid" : "unpaid"});
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(Long.parseLong(a[3]), Long.parseLong(b[3])));
        return out;
    }

    // ---------------- EMI loans ----------------
    private void showLoans() {
        content.addView(searchBox("Search loan name", loanSearch, s -> { loanSearch = s; refreshListOnly(); }));
        addSpace(8);
        content.addView(bigButton("+ Add Loan", v -> loanForm(null)));
        addSpace(10);
        List<Db.Loan> loans = db.loans();
        LocalDate today = LocalDate.now();
        int shown = 0;
        for (Db.Loan l : loans) {
            if (!loanSearch.isEmpty()
                    && !l.name.toLowerCase(Locale.ENGLISH).contains(loanSearch.toLowerCase(Locale.ENGLISH))) continue;
            shown++;
            content.addView(loanCard(l, today));
            addSpace(10);
        }
        if (shown == 0) {
            content.addView(emptyCard(loans.isEmpty()
                    ? "No loans yet.\nTap + Add Loan to add your first EMI."
                    : "No loan matches your search."));
        }
    }

    private View loanCard(Db.Loan l, LocalDate today) {
        LinearLayout c = card();
        LocalDate next = DateUtil.nextDue(l.dueDay, today);
        long days = DateUtil.daysBetween(today, next);
        boolean finished = l.totalMonths > 0 && l.remainingMonths() == 0;
        c.addView(rowBetween(text(l.name, 19, TEXT, true),
                finished ? badge("Finished ✓", GREEN, Color.BLACK)
                        : badge(DateUtil.daysLabel(days), days <= 2 ? YELLOW : CARD2,
                                days <= 2 ? Color.BLACK : TEXT)));
        c.addView(text("EMI " + Notifier.money(l.amount) + " · Due day " + l.dueDay
                + " · Next: " + DateUtil.pretty(next), 15, MUTED, false));
        if (l.totalMonths > 0) {
            int rem = l.remainingMonths();
            LocalDate closing = DateUtil.closingDate(l.dueDay, rem, today);
            c.addView(text("Paid " + l.paidMonths() + " of " + l.totalMonths + " months"
                    + " · Left " + rem + " months (" + Notifier.money(rem * l.amount) + ")", 15, TEXT, false));
            if (closing != null) c.addView(text("Loan ends: " + DateUtil.pretty(closing), 15, MUTED, false));
            ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(Math.max(1, l.totalMonths));
            pb.setProgress(Math.min(l.paidMonths(), l.totalMonths));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
            plp.setMargins(0, dp(6), 0, dp(2));
            c.addView(pb, plp);
        } else {
            c.addView(text("Paid " + l.paidMonths() + " months in this app", 15, MUTED, false));
        }
        if (l.note != null && !l.note.isEmpty()) c.addView(text(l.note, 14, MUTED, false));
        addSpaceIn(c, 8);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        if (!finished) {
            Button pay = smallButton(l.paidThisMonth ? "Paid ✓ (undo)" : "Mark Paid", v -> {
                if (l.paidThisMonth) db.unmarkPaid(l.id, DateUtil.periodOfToday());
                else db.markPaid(l, DateUtil.periodOfToday());
                refresh();
            });
            if (l.paidThisMonth) { pay.setBackground(round(GREEN, 10)); pay.setTextColor(Color.BLACK); }
            btns.addView(pay, weight1());
        }
        btns.addView(smallButton("History", v -> loanHistory(l)), weight1());
        btns.addView(smallButton("Edit", v -> loanForm(l)), weight1());
        btns.addView(smallButton("Delete", v -> confirm("Delete loan?",
                l.name + " and its payment history will be deleted.", () -> {
                    db.deleteLoan(l.id); refresh();
                })), weight1());
        c.addView(btns);
        return c;
    }

    private void loanForm(Db.Loan existing) {
        LinearLayout form = formBox();
        EditText name = field(form, "Loan name (example: HDB, Bike loan)", existing == null ? "" : existing.name, false);
        EditText amount = field(form, "EMI amount ₹", existing == null ? "" : num(existing.amount), true);
        EditText dueDay = field(form, "Due day (1 to 31)", existing == null ? "" : String.valueOf(existing.dueDay), true);
        EditText total = field(form, "Total months (leave empty if not known)",
                existing == null || existing.totalMonths == 0 ? "" : String.valueOf(existing.totalMonths), true);
        EditText already = field(form, "Months already paid before this app",
                existing == null ? "0" : String.valueOf(existing.alreadyPaid), true);
        EditText note = field(form, "Note (optional)", existing == null ? "" : existing.note, false);
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Add Loan" : "Edit Loan")
                .setView(scrollOf(form))
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        Db.Loan l = existing == null ? new Db.Loan() : existing;
                        l.name = name.getText().toString().trim();
                        l.amount = Double.parseDouble(amount.getText().toString().trim());
                        l.dueDay = Integer.parseInt(dueDay.getText().toString().trim());
                        String t = total.getText().toString().trim();
                        l.totalMonths = t.isEmpty() ? 0 : Integer.parseInt(t);
                        String a = already.getText().toString().trim();
                        l.alreadyPaid = a.isEmpty() ? 0 : Integer.parseInt(a);
                        l.note = note.getText().toString().trim();
                        if (l.name.isEmpty() || l.amount <= 0 || l.dueDay < 1 || l.dueDay > 31
                                || l.totalMonths < 0 || l.alreadyPaid < 0) throw new Exception();
                        db.saveLoan(l);
                        Notifier.scheduleDaily(this);
                        refresh();
                    } catch (Exception e) {
                        Toast.makeText(this, "Please check: name, EMI amount and due day 1-31.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loanHistory(Db.Loan l) {
        List<Db.Payment> ps = db.payments(l.id);
        StringBuilder sb = new StringBuilder();
        if (l.alreadyPaid > 0) sb.append("Before this app: ").append(l.alreadyPaid).append(" months paid\n\n");
        if (ps.isEmpty()) sb.append("No payments marked in this app yet.");
        for (Db.Payment p : ps) {
            sb.append(p.period).append("  ·  ").append(Notifier.money(p.amount))
                    .append("  ·  paid on ").append(DateUtil.prettyIso(p.paidDate)).append("\n");
        }
        new AlertDialog.Builder(this).setTitle(l.name + " — History")
                .setMessage(sb.toString()).setPositiveButton("Close", null).show();
    }

    // ---------------- given / taken ----------------
    private void showMoney() {
        List<Db.Money> all = db.money();
        double toReceive = 0, toRepay = 0;
        for (Db.Money m : all) {
            if (m.settled()) continue;
            if (m.isGiven()) toReceive += m.balance(); else toRepay += m.balance();
        }
        LinearLayout r = cardRow();
        r.addView(summaryCard("To receive", Notifier.money(toReceive), "You gave"), weight1());
        r.addView(summaryCard("To repay", Notifier.money(toRepay), "You took"), weight1());
        content.addView(r);
        addSpace(6);
        content.addView(searchBox("Search person name", moneySearch, s -> { moneySearch = s; refreshListOnly(); }));
        addSpace(8);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"All", "Pending", "Settled"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button b = smallButton(labels[i], v -> { moneyFilter = idx; refresh(); });
            if (moneyFilter == i) { b.setBackground(round(YELLOW, 10)); b.setTextColor(Color.BLACK); }
            chips.addView(b, weight1());
        }
        content.addView(chips);
        addSpace(8);
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        Button g = bigButton("+ Money Given", v -> moneyForm(null, "given"));
        Button t = bigButton("+ Money Taken", v -> moneyForm(null, "taken"));
        LinearLayout.LayoutParams lp1 = weight1(); lp1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams lp2 = weight1(); lp2.setMargins(dp(4), 0, 0, 0);
        addRow.addView(g, lp1); addRow.addView(t, lp2);
        content.addView(addRow);
        addSpace(10);

        LocalDate today = LocalDate.now();
        int shown = 0;
        for (Db.Money m : all) {
            if (moneyFilter == 1 && m.settled()) continue;
            if (moneyFilter == 2 && !m.settled()) continue;
            if (!moneySearch.isEmpty()
                    && !m.person.toLowerCase(Locale.ENGLISH).contains(moneySearch.toLowerCase(Locale.ENGLISH))) continue;
            shown++;
            content.addView(moneyCard(m, today));
            addSpace(10);
        }
        if (shown == 0) {
            content.addView(emptyCard(all.isEmpty()
                    ? "Nothing here yet.\nMoney you give or take — add it here."
                    : "Nothing matches."));
        }
    }

    private View moneyCard(Db.Money m, LocalDate today) {
        LinearLayout c = card();
        LocalDate rd = DateUtil.parse(m.returnDate);
        boolean overdue = !m.settled() && rd != null && rd.isBefore(today);
        c.addView(rowBetween(
                text((m.isGiven() ? "➜ Gave to " : "⬅ Took from ") + m.person, 18, TEXT, true),
                m.settled() ? badge("Settled ✓", GREEN, Color.BLACK)
                        : overdue ? badge("Overdue", RED, Color.WHITE)
                        : badge(Notifier.money(m.balance()) + " left", YELLOW, Color.BLACK)));
        c.addView(text("Amount " + Notifier.money(m.amount)
                + (m.returned > 0 ? " · Returned " + Notifier.money(m.returned) : "")
                + " · " + m.source, 15, TEXT, false));
        StringBuilder meta = new StringBuilder();
        if (m.entryDate != null && !m.entryDate.isEmpty())
            meta.append(m.isGiven() ? "Given on " : "Taken on ").append(DateUtil.prettyIso(m.entryDate));
        if (rd != null) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(m.isGiven() ? "Return by " : "Repay by ").append(DateUtil.pretty(rd))
                    .append(" (").append(DateUtil.daysLabel(DateUtil.daysBetween(today, rd))).append(")");
        }
        if (m.linkedLoan != null && !m.linkedLoan.isEmpty()) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append("Loan: ").append(m.linkedLoan);
        }
        if (meta.length() > 0) c.addView(text(meta.toString(), 14, overdue ? RED : MUTED, false));
        if (m.note != null && !m.note.isEmpty()) c.addView(text(m.note, 14, MUTED, false));
        addSpaceIn(c, 8);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        if (!m.settled()) {
            btns.addView(smallButton(m.isGiven() ? "Money Returned" : "I Repaid", v -> returnForm(m)), weight1());
        }
        btns.addView(smallButton("History", v -> moneyHistory(m)), weight1());
        btns.addView(smallButton("Edit", v -> moneyForm(m, m.direction)), weight1());
        btns.addView(smallButton("Delete", v -> confirm("Delete record?",
                m.person + " record will be deleted.", () -> { db.deleteMoney(m.id); refresh(); })), weight1());
        c.addView(btns);
        return c;
    }

    private void moneyForm(Db.Money existing, String direction) {
        boolean given = "given".equals(direction);
        LinearLayout form = formBox();
        EditText person = field(form, given ? "Given to whom? (name)" : "Taken from whom? (name / bank)",
                existing == null ? "" : existing.person, false);
        EditText amount = field(form, "Amount ₹", existing == null ? "" : num(existing.amount), true);
        form.addView(text(given ? "Where did this money come from?" : "What type is this?", 15, MUTED, false));
        Spinner source = new Spinner(this);
        String[] options = given
                ? new String[]{"My own money", "Loan money", "Hand loan", "Other"}
                : new String[]{"Loan", "Hand loan", "Other"};
        source.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options));
        if (existing != null) {
            for (int i = 0; i < options.length; i++) if (options[i].equals(existing.source)) source.setSelection(i);
        }
        form.addView(source);
        EditText linked = null;
        if (given) {
            linked = field(form, "Which loan? (only if loan money, optional)",
                    existing == null ? "" : existing.linkedLoan, false);
        }
        EditText date = dateField(form, given ? "Date given" : "Date taken",
                existing == null || existing.entryDate == null || existing.entryDate.isEmpty()
                        ? LocalDate.now().format(DateUtil.ISO) : existing.entryDate);
        EditText retDate = dateField(form, given ? "Expected return date (optional)" : "Expected repay date (optional)",
                existing == null ? "" : existing.returnDate);
        EditText note = field(form, "Note (optional)", existing == null ? "" : existing.note, false);
        final EditText linkedF = linked;
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? (given ? "Money Given" : "Money Taken") : "Edit Record")
                .setView(scrollOf(form))
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        Db.Money m = existing == null ? new Db.Money() : existing;
                        m.direction = direction;
                        m.person = person.getText().toString().trim();
                        m.amount = Double.parseDouble(amount.getText().toString().trim());
                        m.source = String.valueOf(source.getSelectedItem());
                        m.linkedLoan = linkedF == null ? "" : linkedF.getText().toString().trim();
                        m.entryDate = date.getText().toString().trim();
                        m.returnDate = retDate.getText().toString().trim();
                        m.note = note.getText().toString().trim();
                        if (m.person.isEmpty() || m.amount <= 0) throw new Exception();
                        if (!m.entryDate.isEmpty() && DateUtil.parse(m.entryDate) == null) throw new Exception();
                        if (!m.returnDate.isEmpty() && DateUtil.parse(m.returnDate) == null) throw new Exception();
                        db.saveMoney(m);
                        Notifier.scheduleDaily(this);
                        refresh();
                    } catch (Exception e) {
                        Toast.makeText(this, "Please check name, amount and dates (yyyy-mm-dd).", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void returnForm(Db.Money m) {
        LinearLayout form = formBox();
        form.addView(text("Balance left: " + Notifier.money(m.balance()), 16, TEXT, true));
        EditText amount = field(form, m.isGiven() ? "Returned amount ₹" : "Repaid amount ₹", num(m.balance()), true);
        EditText date = dateField(form, "Date", LocalDate.now().format(DateUtil.ISO));
        new AlertDialog.Builder(this)
                .setTitle(m.isGiven() ? "Money Returned" : "I Repaid")
                .setView(scrollOf(form))
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        double a = Double.parseDouble(amount.getText().toString().trim());
                        String dt = date.getText().toString().trim();
                        if (a <= 0 || DateUtil.parse(dt) == null) throw new Exception();
                        db.addReturn(m.id, a, dt);
                        refresh();
                    } catch (Exception e) {
                        Toast.makeText(this, "Please check amount and date.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void moneyHistory(Db.Money m) {
        List<Db.ReturnRec> rs = db.returns(m.id);
        StringBuilder sb = new StringBuilder();
        sb.append(m.isGiven() ? "Gave " : "Took ").append(Notifier.money(m.amount))
                .append(" · ").append(m.source).append("\n\n");
        if (rs.isEmpty()) sb.append("No return recorded yet.");
        for (Db.ReturnRec r : rs) {
            sb.append(DateUtil.prettyIso(r.date)).append("  ·  ").append(Notifier.money(r.amount)).append("\n");
        }
        sb.append("\nBalance left: ").append(Notifier.money(m.balance()));
        new AlertDialog.Builder(this).setTitle(m.person + " — History")
                .setMessage(sb.toString()).setPositiveButton("Close", null).show();
    }

    // ---------------- share ----------------
    private void shareSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("Loan Reminder — ").append(DateUtil.pretty(LocalDate.now())).append("\n\nEMI LOANS\n");
        List<Db.Loan> loans = db.loans();
        if (loans.isEmpty()) sb.append("(none)\n");
        for (Db.Loan l : loans) {
            sb.append("• ").append(l.name).append(" — EMI ").append(Notifier.money(l.amount))
                    .append(", due day ").append(l.dueDay)
                    .append(", paid ").append(l.paidMonths());
            if (l.totalMonths > 0) sb.append("/").append(l.totalMonths)
                    .append(" months, left ").append(l.remainingMonths());
            sb.append(l.paidThisMonth ? " · this month Paid ✓" : " · this month not paid").append("\n");
        }
        sb.append("\nGIVEN · TAKEN\n");
        List<Db.Money> money = db.money();
        if (money.isEmpty()) sb.append("(none)\n");
        for (Db.Money m : money) {
            sb.append(m.isGiven() ? "• Gave to " : "• Took from ").append(m.person)
                    .append(" — ").append(Notifier.money(m.amount)).append(" (").append(m.source)
                    .append("), balance ").append(Notifier.money(m.balance()));
            if (m.returnDate != null && !m.returnDate.isEmpty())
                sb.append(", return by ").append(DateUtil.prettyIso(m.returnDate));
            sb.append("\n");
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Loan Reminder summary");
        send.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(send, "Share summary"));
    }

    // ---------------- ui helpers ----------------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private TextView sectionTitle(String s) {
        TextView t = text(s, 18, YELLOW, true);
        t.setPadding(0, dp(6), 0, dp(8));
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 16));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }

    private LinearLayout cardRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private View summaryCard(String label, String value, String sub) {
        LinearLayout c = card();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        c.setLayoutParams(lp);
        c.addView(text(label, 14, MUTED, false));
        c.addView(text(value, 24, YELLOW, true));
        c.addView(text(sub, 13, MUTED, false));
        return c;
    }

    private View emptyCard(String msg) {
        LinearLayout c = card();
        TextView t = text(msg, 16, MUTED, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(18), dp(8), dp(18));
        c.addView(t);
        return c;
    }

    private LinearLayout rowBetween(View left, View right) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(right);
        return r;
    }

    private TextView badge(String s, int bg, int fg) {
        TextView t = text(s, 13, fg, true);
        t.setBackground(round(bg, 10));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        return t;
    }

    private Button bigButton(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(round(YELLOW, 14));
        b.setTextColor(Color.BLACK);
        b.setMinHeight(dp(56));
        b.setOnClickListener(click);
        return b;
    }

    private Button smallButton(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackground(round(CARD2, 10));
        b.setTextColor(TEXT);
        b.setMinHeight(dp(48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private LinearLayout.LayoutParams weight1() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private void addSpace(int h) {
        View v = new View(this);
        content.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(h)));
    }

    private void addSpaceIn(LinearLayout parent, int h) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(h)));
    }

    private EditText searchBox(String hint, String value, java.util.function.Consumer<String> onChange) {
        EditText e = new EditText(this);
        e.setHint("🔍 " + hint);
        e.setText(value);
        e.setSelection(value.length());
        e.setTextSize(16);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setBackground(round(CARD, 12));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setSingleLine(true);
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { onChange.accept(s.toString()); }
        });
        return e;
    }

    /** Rebuild list but keep search focus: only refresh when tab content, restore focus+cursor. */
    private void refreshListOnly() {
        // Simple approach: rebuild; search box is recreated with same text.
        // To avoid keyboard flicker while typing, debounce via post.
        content.removeCallbacks(refreshRunnable);
        content.postDelayed(refreshRunnable, 350);
    }
    private final Runnable refreshRunnable = () -> {
        View focused = getCurrentFocus();
        boolean wasSearch = focused instanceof EditText;
        refresh();
        if (wasSearch) {
            // focus first EditText (search box) again
            EditText first = findFirstEditText(content);
            if (first != null) {
                first.requestFocus();
                first.setSelection(first.getText().length());
            }
        }
    };

    private EditText findFirstEditText(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText r = findFirstEditText(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private LinearLayout formBox() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), dp(4));
        return f;
    }

    private ScrollView scrollOf(View v) {
        ScrollView s = new ScrollView(this);
        s.addView(v);
        return s;
    }

    private EditText field(LinearLayout form, String label, String value, boolean number) {
        form.addView(text(label, 15, MUTED, false));
        EditText e = new EditText(this);
        e.setText(value == null ? "" : value);
        e.setTextSize(17);
        e.setSingleLine(true);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(e);
        addSpaceIn(form, 8);
        return e;
    }

    private EditText dateField(LinearLayout form, String label, String value) {
        form.addView(text(label + " (tap to pick)", 15, MUTED, false));
        EditText e = new EditText(this);
        e.setText(value == null ? "" : value);
        e.setHint("yyyy-mm-dd");
        e.setTextSize(17);
        e.setSingleLine(true);
        e.setFocusable(false);
        e.setOnClickListener(v -> {
            LocalDate base = DateUtil.parse(e.getText().toString());
            if (base == null) base = LocalDate.now();
            new DatePickerDialog(this, (view, y, mo, d) ->
                    e.setText(LocalDate.of(y, mo + 1, d).format(DateUtil.ISO)),
                    base.getYear(), base.getMonthValue() - 1, base.getDayOfMonth()).show();
        });
        form.addView(e);
        addSpaceIn(form, 8);
        return e;
    }

    private void confirm(String title, String msg, Runnable yes) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg)
                .setPositiveButton("Yes, delete", (d, w) -> yes.run())
                .setNegativeButton("Cancel", null).show();
    }

    private static String num(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
