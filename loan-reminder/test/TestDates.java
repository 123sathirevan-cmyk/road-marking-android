import com.thiruvallur.loanreminder.DateUtil;
import java.time.LocalDate;

public class TestDates {
    static int passed = 0, failed = 0;
    static void eq(Object got, Object want, String name) {
        if (String.valueOf(got).equals(String.valueOf(want))) { passed++; }
        else { failed++; System.out.println("FAIL " + name + ": got=" + got + " want=" + want); }
    }
    public static void main(String[] a) {
        // due day clamping
        eq(DateUtil.dueInMonth(31, 2027, 2), LocalDate.of(2027, 2, 28), "feb clamp");
        eq(DateUtil.dueInMonth(31, 2028, 2), LocalDate.of(2028, 2, 29), "leap feb clamp");
        eq(DateUtil.dueInMonth(31, 2027, 4), LocalDate.of(2027, 4, 30), "apr clamp");
        eq(DateUtil.dueInMonth(5, 2027, 1), LocalDate.of(2027, 1, 5), "normal due");
        // next due
        eq(DateUtil.nextDue(5, LocalDate.of(2027, 1, 1)), LocalDate.of(2027, 1, 5), "next same month");
        eq(DateUtil.nextDue(5, LocalDate.of(2027, 1, 5)), LocalDate.of(2027, 1, 5), "next today");
        eq(DateUtil.nextDue(5, LocalDate.of(2027, 1, 6)), LocalDate.of(2027, 2, 5), "next next month");
        eq(DateUtil.nextDue(31, LocalDate.of(2027, 1, 31)), LocalDate.of(2027, 1, 31), "next 31 today");
        eq(DateUtil.nextDue(31, LocalDate.of(2027, 2, 1)), LocalDate.of(2027, 2, 28), "next feb clamp");
        eq(DateUtil.nextDue(3, LocalDate.of(2027, 12, 30)), LocalDate.of(2028, 1, 3), "next year rollover");
        // last due
        eq(DateUtil.lastDue(5, LocalDate.of(2027, 1, 6)), LocalDate.of(2027, 1, 5), "last same month");
        eq(DateUtil.lastDue(5, LocalDate.of(2027, 1, 3)), LocalDate.of(2026, 12, 5), "last prev month");
        // closing date: loan added mid-way, 10 remaining, next due Jan 5 -> last Oct 5
        eq(DateUtil.closingDate(5, 10, LocalDate.of(2027, 1, 1)), LocalDate.of(2027, 10, 5), "closing 10");
        eq(DateUtil.closingDate(5, 1, LocalDate.of(2027, 1, 1)), LocalDate.of(2027, 1, 5), "closing 1");
        eq(DateUtil.closingDate(5, 0, LocalDate.of(2027, 1, 1)), null, "closing 0");
        eq(DateUtil.closingDate(31, 3, LocalDate.of(2027, 1, 15)), LocalDate.of(2027, 3, 31), "closing clamp path");
        // period + labels
        eq(DateUtil.periodOf(LocalDate.of(2027, 1, 5)), "2027-01", "period");
        eq(DateUtil.daysLabel(0), "Today", "label today");
        eq(DateUtil.daysLabel(1), "Tomorrow", "label tomorrow");
        eq(DateUtil.daysLabel(-3), "3 days overdue", "label overdue");
        eq(DateUtil.daysBetween(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)), 30L, "days between");
        eq(DateUtil.parse("2027-02-30"), null, "parse invalid");
        eq(DateUtil.parse("2027-01-05"), LocalDate.of(2027, 1, 5), "parse ok");
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }
}
