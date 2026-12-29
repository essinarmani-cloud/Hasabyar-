package ir.hesabyar;
import java.time.*;
import java.util.*;

/** جمع تراکنش‌ها به تاریخ شمسی: روز، ماه و سال. */
public class Report {
    public static class Total {
        public long in, out, fee;   // کارمزد جزو برداشت هم هست
        public long net() { return in - out; }
    }
    public enum Period { DAY, MONTH, YEAR }

    private final Map<String, Total> days = new TreeMap<>();

    /** time: زمان رسیدن پیامک به میلی‌ثانیه */
    public void add(SmsParser.Tx tx, long time) {
        LocalDate d = Instant.ofEpochMilli(time).atZone(ZoneId.of("Asia/Tehran")).toLocalDate();
        String key = jalali(d);
        if (!days.containsKey(key)) days.put(key, new Total());
        Total t = days.get(key);
        if (tx.deposit) t.in += tx.amount; else t.out += tx.amount;
        if (tx.type.equals("کارمزد")) t.fee += tx.amount;
    }

    public Map<String, Total> by(Period p) {
        int len = p == Period.DAY ? 10 : p == Period.MONTH ? 7 : 4;
        Map<String, Total> result = new TreeMap<>();
        for (Map.Entry<String, Total> e : days.entrySet()) {
            String key = e.getKey().substring(0, len);
            Total t = e.getValue();
            if (!result.containsKey(key)) result.put(key, new Total());
            Total sum = result.get(key);
            sum.in += t.in; sum.out += t.out; sum.fee += t.fee;
        }
        return result;
    }

    /** تبدیل میلادی به شمسی، مثل 1405/10/08 */
    static String jalali(LocalDate date) {
        int gy = date.getYear(), gm = date.getMonthValue(), gd = date.getDayOfMonth();
        int[] before = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};
        int gy2 = gm > 2 ? gy + 1 : gy;
        int days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + before[gm - 1];
        int jy = -1595 + 33 * (days / 12053);
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;
        if (days > 365) { jy += (days - 1) / 365; days = (days - 1) % 365; }
        int jm = days < 186 ? 1 + days / 31 : 7 + (days - 186) / 30;
        int jd = 1 + (days < 186 ? days % 31 : (days - 186) % 30);
        return String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd);
    }
}
