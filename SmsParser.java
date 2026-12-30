package ir.hesabyar;
import java.util.regex.*;

/** متن پیامک بانک را به تراکنش تبدیل می‌کند. مبلغ‌ها به ریال. */
public class SmsParser {
    public static class Tx {
        public final boolean deposit;
        public final long amount;
        public final Long balance;   // اگر در پیامک نباشد null
        public final String type;
        Tx(boolean d, long a, Long b, String t) { deposit = d; amount = a; balance = b; type = t; }
        public String toString() { return (deposit ? "واریز " : "برداشت ") + amount + " | مانده " + balance + " | " + type; }
    }

    static final String NUM = "([0-9][0-9,]*)";
    static final Pattern AMOUNT = Pattern.compile("(واریز|برداشت|خرید|انتقال|کارمزد)[^0-9+\\-]{0,20}([+\\-]?)\\s*" + NUM + "([+\\-]?)");
    // خطی که فقط مبلغ علامت‌دار دارد، مثل «کارت1,000,000+»
    static final Pattern SIGNED = Pattern.compile("(?m)^[^0-9\\n+\\-]{0,20}([+\\-]?)" + NUM + "([+\\-]?)[ \\t\\r]*(?:ریال)?[ \\t\\r]*$");
    static final Pattern BALANCE = Pattern.compile("(?:مانده|موجودی)[^0-9\n]*" + NUM);

    static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '۰' && c <= '۹') c = (char) ('0' + c - '۰');
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + c - '٠');
            else if (c == 'ي') c = 'ی';
            else if (c == 'ك') c = 'ک';
            else if (c == '٬' || c == '،') c = ',';
            b.append(c);
        }
        return b.toString();
    }

    static long num(String s) { return Long.parseLong(s.replace(",", "")); }

    private static Tx signed(String s) {
        Matcher bal = BALANCE.matcher(s);
        if (!bal.find()) return null;
        Matcher m = SIGNED.matcher(s);
        while (m.find()) {
            String sign = m.group(1) + m.group(3);
            if (sign.isEmpty()) continue;
            boolean deposit = sign.contains("+");
            return new Tx(deposit, num(m.group(2)), num(bal.group(1)), deposit ? "واریز" : "برداشت");
        }
        return null;
    }

    /** برای پیامک غیرتراکنشی یا ناشناخته null برمی‌گرداند. */
    public static Tx parse(String sms) {
        String s = clean(sms);
        if (s.contains("رمز") || s.contains("ناموفق")) return null;
        Matcher m = AMOUNT.matcher(s);
        if (!m.find()) return signed(s);
        String word = m.group(1), sign = m.group(2) + m.group(4);
        boolean deposit = sign.contains("+") || (!sign.contains("-") && word.equals("واریز"));
        // انتقال بدون علامت، جهتش معلوم نیست
        if (word.equals("انتقال") && sign.isEmpty()) return null;
        Matcher bal = BALANCE.matcher(s);
        String type = s.contains("کارمزد") ? "کارمزد"
            : s.contains("خرید") || s.contains("پوز") ? "خرید با کارت"
            : s.contains("انتقال") ? "انتقال" : word;
        return new Tx(deposit, num(m.group(3)), bal.find() ? num(bal.group(1)) : null, type);
    }
}
