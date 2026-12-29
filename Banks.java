package ir.hesabyar;

public class Banks {
    static final String[] NAMES = {"ملی", "ملت", "صادرات", "تجارت", "سپه", "کشاورزی", "مسکن",
            "رفاه", "پاسارگاد", "پارسیان", "سامان", "اقتصاد نوین", "شهر"};

    /** نام بانک از متن پیامک؛ اگر پیدا نشد همان فرستنده. */
    static String detect(String sms, String sender) {
        if (sender.toLowerCase(java.util.Locale.ROOT).contains("mellat")) return "بانک ملت";
        String s = SmsParser.clean(sms);
        for (String name : NAMES) {
            if (s.contains("بانک " + name)) return "بانک " + name;
            for (String line : s.split("\n"))
                if (line.trim().equals(name)) return "بانک " + name;
        }
        return sender;
    }
}
