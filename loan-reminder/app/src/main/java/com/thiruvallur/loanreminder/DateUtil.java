package com.thiruvallur.loanreminder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Pure date math for EMI due dates. No Android dependencies (unit-testable). */
public final class DateUtil {
    private DateUtil() {}

    public static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    public static final DateTimeFormatter PRETTY = DateTimeFormatter.ofPattern("d MMM yyyy");

    /** Due date in a given month, clamping the day to the month's length (31 -> 28/30). */
    public static LocalDate dueInMonth(int dueDay, int year, int month) {
        int day = Math.max(1, Math.min(dueDay, LocalDate.of(year, month, 1).lengthOfMonth()));
        return LocalDate.of(year, month, day);
    }

    /** Next due date on or after {@code today}. */
    public static LocalDate nextDue(int dueDay, LocalDate today) {
        LocalDate thisMonth = dueInMonth(dueDay, today.getYear(), today.getMonthValue());
        if (!thisMonth.isBefore(today)) return thisMonth;
        LocalDate nm = today.plusMonths(1);
        return dueInMonth(dueDay, nm.getYear(), nm.getMonthValue());
    }

    /** Most recent due date on or before {@code today} (for overdue checks). */
    public static LocalDate lastDue(int dueDay, LocalDate today) {
        LocalDate thisMonth = dueInMonth(dueDay, today.getYear(), today.getMonthValue());
        if (!thisMonth.isAfter(today)) return thisMonth;
        LocalDate pm = today.minusMonths(1);
        return dueInMonth(dueDay, pm.getYear(), pm.getMonthValue());
    }

    public static long daysBetween(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }

    /** Period key "yyyy-MM" for a date. */
    public static String periodOf(LocalDate d) {
        return String.format("%04d-%02d", d.getYear(), d.getMonthValue());
    }

    public static String periodOfToday() {
        return periodOf(LocalDate.now());
    }

    /**
     * Closing (last EMI) date: starting from the next due date, there are
     * {@code remainingMonths} payments left including that next one.
     * Returns null when nothing remains or total is unknown (<=0).
     */
    public static LocalDate closingDate(int dueDay, int remainingMonths, LocalDate today) {
        if (remainingMonths <= 0) return null;
        LocalDate next = nextDue(dueDay, today);
        LocalDate last = next.plusMonths(remainingMonths - 1L);
        return dueInMonth(dueDay, last.getYear(), last.getMonthValue());
    }

    public static LocalDate parse(String s) {
        if (s == null) return null;
        try {
            return LocalDate.parse(s.trim(), ISO);
        } catch (Exception e) {
            return null;
        }
    }

    public static String pretty(LocalDate d) {
        return d == null ? "-" : d.format(PRETTY);
    }

    public static String prettyIso(String iso) {
        LocalDate d = parse(iso);
        return d == null ? (iso == null ? "-" : iso) : pretty(d);
    }

    /** "Today", "Tomorrow", "in 5 days", "3 days overdue". */
    public static String daysLabel(long days) {
        if (days == 0) return "Today";
        if (days == 1) return "Tomorrow";
        if (days > 1) return "in " + days + " days";
        if (days == -1) return "1 day overdue";
        return (-days) + " days overdue";
    }
}
