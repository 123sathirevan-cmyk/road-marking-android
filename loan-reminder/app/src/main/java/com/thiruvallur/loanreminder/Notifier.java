package com.thiruvallur.loanreminder;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Daily reminder check: EMI due today/within 2 days unpaid, money return due/overdue. */
public final class Notifier {
    private Notifier() {}

    public static final String CHANNEL = "loan_reminders";
    private static final int ALARM_REQ = 1001;

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL, "Loan reminders", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("EMI due and money return reminders");
                nm.createNotificationChannel(ch);
            }
        }
    }

    /** Schedule a daily check at about 8:30 AM. Inexact: no exact-alarm permission needed. */
    public static void scheduleDaily(Context ctx) {
        ensureChannel(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(ctx, ReminderReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, ALARM_REQ, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 8);
        cal.set(Calendar.MINUTE, 30);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        try {
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(),
                    AlarmManager.INTERVAL_DAY, pi);
        } catch (Exception ignored) {
            // Never crash the app over scheduling; next app open reschedules.
        }
    }

    public static String money(double v) {
        java.text.NumberFormat nf = java.text.NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        nf.setMaximumFractionDigits(v == Math.floor(v) ? 0 : 2);
        return nf.format(v);
    }

    /** Lines that need attention today. Empty list = stay quiet. */
    public static List<String> dueLines(Context ctx) {
        List<String> lines = new ArrayList<>();
        LocalDate today = LocalDate.now();
        Db db = Db.get(ctx);
        for (Db.Loan l : db.loans()) {
            if (l.totalMonths > 0 && l.remainingMonths() == 0) continue; // finished
            LocalDate next = DateUtil.nextDue(l.dueDay, today);
            long days = DateUtil.daysBetween(today, next);
            boolean paid = db.isPaidForPeriod(l.id, DateUtil.periodOf(next));
            // Also flag last due date if it passed unpaid within this cycle view:
            LocalDate last = DateUtil.lastDue(l.dueDay, today);
            boolean lastPaid = db.isPaidForPeriod(l.id, DateUtil.periodOf(last));
            // Overdue only when we have evidence this cycle was tracked in the app:
            // last due fell in the current month, or earlier payments were marked here.
            // (A loan added mid-way has alreadyPaid months but no payment rows for
            // past cycles, so past cycles must not false-alarm.)
            if (!lastPaid && last.isBefore(today) && DateUtil.daysBetween(last, today) <= 31
                    && (last.getMonthValue() == today.getMonthValue() || l.paymentsCount > 0)) {
                lines.add("EMI overdue: " + l.name + " " + money(l.amount)
                        + " was due " + DateUtil.pretty(last));
                continue;
            }
            if (days <= 2 && !paid) {
                lines.add("EMI " + DateUtil.daysLabel(days).toLowerCase(Locale.ENGLISH)
                        + ": " + l.name + " " + money(l.amount) + " on " + DateUtil.pretty(next));
            }
        }
        for (Db.Money m : db.money()) {
            if (m.settled()) continue;
            LocalDate rd = DateUtil.parse(m.returnDate);
            if (rd == null) continue;
            long days = DateUtil.daysBetween(today, rd);
            if (days <= 2) {
                if (m.isGiven()) {
                    lines.add((days < 0 ? "Money return overdue: " : "Money return " + DateUtil.daysLabel(days).toLowerCase(Locale.ENGLISH) + ": ")
                            + m.person + " should return " + money(m.balance()) + " (" + DateUtil.pretty(rd) + ")");
                } else {
                    lines.add((days < 0 ? "Repay overdue: " : "Repay " + DateUtil.daysLabel(days).toLowerCase(Locale.ENGLISH) + ": ")
                            + "give " + money(m.balance()) + " to " + m.person + " (" + DateUtil.pretty(rd) + ")");
                }
            }
        }
        return lines;
    }

    public static void checkAndNotify(Context ctx) {
        ensureChannel(ctx);
        List<String> lines = dueLines(ctx);
        if (lines.isEmpty()) return;
        StringBuilder body = new StringBuilder();
        for (String s : lines) {
            if (body.length() > 0) body.append("\n");
            body.append("• ").append(s);
        }
        show(ctx, "Loan Reminder", lines.size() == 1 ? lines.get(0)
                : lines.size() + " things need attention", body.toString());
    }

    public static void show(Context ctx, String title, String text, String bigText) {
        ensureChannel(ctx);
        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 2002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CHANNEL)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.drawable.ic_stat_bell)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(bigText))
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(3003, b.build());
            } catch (SecurityException ignored) {
                // Notification permission not granted yet.
            }
        }
    }
}
