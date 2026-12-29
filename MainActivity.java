package ir.hesabyar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.content.ClipboardManager;
import android.graphics.drawable.GradientDrawable;
import java.text.SimpleDateFormat;
import android.app.job.*;
import android.content.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.View;
import android.widget.*;
import java.io.OutputStream;
import java.util.*;

public class MainActivity extends Activity {
    private static final String[] REASONS = {"خوراک", "خرید خانه", "حمل‌ونقل", "قبض و شارژ",
            "درمان", "قسط و بدهی", "خودرو", "کار و کسب", "انتقال به خودم", "سایر"};
    private static final String UNKNOWN = "ثبت نشده";
    private LinearLayout list;
    private Uri saved;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        list.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(0xFFF1F5F4);
        scroll.addView(list);
        setContentView(scroll);

        List<String> permissions = new ArrayList<>();
        permissions.add(Manifest.permission.RECEIVE_SMS);
        if (Build.VERSION.SDK_INT >= 33) permissions.add("android.permission.POST_NOTIFICATIONS");
        requestPermissions(permissions.toArray(new String[0]), 1);

        JobScheduler jobs = getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(1) == null)
            jobs.schedule(new JobInfo.Builder(1, new ComponentName(this, DailyJob.class))
                    .setPeriodic(24 * 60 * 60 * 1000L).setPersisted(true).build());
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private List<String[]> rows() {
        List<String[]> rows = new ArrayList<>();
        for (String line : getSharedPreferences("tx", MODE_PRIVATE).getString("all", "").split("\n")) {
            String[] f = line.split(";");
            if (f.length >= 6) rows.add(f);
        }
        return rows;
    }

    private String reason(String id) {
        return getSharedPreferences("why", MODE_PRIVATE).getString(id, UNKNOWN);
    }

    private static String money(long n) { return String.format(Locale.US, "%,d", n); }

    private static String when(String time) {
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.US);
        clock.setTimeZone(TimeZone.getTimeZone("Asia/Tehran"));
        Date d = new Date(Long.parseLong(time));
        return Report.jalali(d.toInstant().atZone(java.time.ZoneId.of("Asia/Tehran")).toLocalDate())
                + "  " + clock.format(d);
    }

    /** خرج‌ها به تفکیک بانک و دلیل */
    private Map<String, Map<String, Long>> spending() {
        Map<String, Map<String, Long>> banks = new TreeMap<>();
        for (String[] f : rows()) {
            if (Boolean.parseBoolean(f[1])) continue;
            if (!banks.containsKey(f[5])) banks.put(f[5], new TreeMap<>());
            banks.get(f[5]).merge(reason(f[0]), Long.parseLong(f[2]), Long::sum);
        }
        return banks;
    }

    private TextView card(String content, int background, int color) {
        TextView v = new TextView(this);
        v.setText(content);
        v.setTextSize(16);
        v.setTextColor(color);
        v.setPadding(36, 28, 36, 28);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(28);
        v.setBackground(shape);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = 20;
        list.addView(v, p);
        return v;
    }

    private void title(String content) {
        card(content, 0x00000000, 0xFF0D6B66).setTextSize(19);
    }

    private void show() {
        list.removeAllViews();
        List<String[]> rows = rows();
        Report report = new Report();
        for (String[] f : rows)
            report.add(new SmsParser.Tx(Boolean.parseBoolean(f[1]), Long.parseLong(f[2]),
                    Long.parseLong(f[3]), f[4]), Long.parseLong(f[0]));
        showCards();
        String[] titles = {"امروز و روزهای قبل", "ماهانه", "سالانه"};
        for (Report.Period period : Report.Period.values()) {
            title(titles[period.ordinal()]);
            List<String> dates = new ArrayList<>(report.by(period).keySet());
            Collections.reverse(dates);
            for (String date : dates.subList(0, Math.min(3, dates.size()))) {
                Report.Total t = report.by(period).get(date);
                card(date + "\nواریز: " + money(t.in) + "\nبرداشت: " + money(t.out)
                        + "\nخالص: " + money(t.net()) + "\nکارمزد: " + money(t.fee), 0xFF0D6B66, 0xFFFFFFFF);
            }
        }
        title("هر حساب برای چه خرج شده");
        spending().forEach((bank, reasons) -> {
            StringBuilder b = new StringBuilder(bank);
            reasons.forEach((why, sum) -> b.append('\n').append(why).append(": ").append(money(sum)));
            card(b.toString(), 0xFFFFFFFF, 0xFF132A2C);
        });
        title("تراکنش‌ها (برای ثبت دلیل، روی برداشت بزنید)");
        for (int i = rows.size() - 1; i >= 0; i--) {
            String[] f = rows.get(i);
            boolean deposit = Boolean.parseBoolean(f[1]);
            String text = f[5] + "  |  " + when(f[0]) + "\n" + (deposit ? "واریز: " : "برداشت: ")
                    + money(Long.parseLong(f[2])) + " ریال" + (deposit ? "" : "\nبرای: " + reason(f[0]));
            TextView v = card(text, 0xFFFFFFFF, deposit ? 0xFF1B7F3B : 0xFFA83232);
            if (!deposit) v.setOnClickListener(x -> new AlertDialog.Builder(this)
                    .setTitle("برای چه خرج شد؟")
                    .setItems(REASONS, (dialog, which) -> {
                        getSharedPreferences("why", MODE_PRIVATE).edit().putString(f[0], REASONS[which]).apply();
                        show();
                    }).show());
        }
        Button save = new Button(this), send = new Button(this);
        save.setText("ذخیره PDF");
        send.setText("ارسال PDF");
        save.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, "hesabyar.pdf"), 2));
        send.setOnClickListener(v -> send());
        list.addView(save, 0);
        list.addView(send, 1);
    }

    private static final String[][] BINS = {
            {"ملی", "603799"}, {"ملت", "610433", "991975"}, {"صادرات", "603769"},
            {"تجارت", "627353", "585983"}, {"سپه", "589210"}, {"کشاورزی", "603770", "639217"},
            {"مسکن", "628023"}, {"رفاه", "589463"}, {"پاسارگاد", "502229", "639347"},
            {"پارسیان", "622106", "639194", "627884"}, {"سامان", "621986"},
            {"اقتصاد نوین", "627412"}, {"شهر", "502806", "504706"}};

    private static String bankOf(String number) {
        for (String[] bank : BINS)
            for (int i = 1; i < bank.length; i++)
                if (number.startsWith(bank[i])) return "بانک " + bank[0];
        return "بانک دیگر";
    }

    /** بررسی درستی رقم‌های کارت */
    private static boolean valid(String number) {
        if (!number.matches("[0-9]{16}")) return false;
        int sum = 0;
        for (int i = 0; i < 16; i++) {
            int d = (number.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1);
            sum += d > 9 ? d - 9 : d;
        }
        return sum % 10 == 0;
    }

    private List<String> cards() {
        List<String> cards = new ArrayList<>();
        for (String line : getSharedPreferences("cards", MODE_PRIVATE).getString("all", "").split("\n"))
            if (line.contains(";")) cards.add(line);
        return cards;
    }

    private void saveCards(List<String> cards) {
        getSharedPreferences("cards", MODE_PRIVATE).edit().putString("all", String.join("\n", cards)).apply();
        show();
    }

    private void showCards() {
        title("کارت‌های من");
        int[] colors = {0xFF1D3557, 0xFF7B2D43, 0xFF1F5F4A, 0xFF4A3B78, 0xFF8A4B12};
        List<String> cards = cards();
        for (int i = 0; i < cards.size(); i++) {
            String[] f = cards.get(i).split(";", 2);
            String number = f[0], owner = f[1], bank = bankOf(number);
            String grouped = number.replaceAll("(.{4})(?!$)", "$1  ");
            int index = i;
            TextView v = card(bank + "\n\n\u2066" + grouped + "\u2069\n\n" + owner, colors[i % colors.length], 0xFFFFFFFF);
            v.setTextSize(19);
            v.setOnClickListener(x -> new AlertDialog.Builder(this).setTitle(bank)
                    .setItems(new String[]{"کپی شماره کارت", "حذف کارت"}, (dialog, which) -> {
                        if (which == 0) {
                            getSystemService(ClipboardManager.class)
                                    .setPrimaryClip(ClipData.newPlainText("card", number));
                            Toast.makeText(this, "کپی شد", Toast.LENGTH_SHORT).show();
                        } else {
                            List<String> all = cards();
                            all.remove(index);
                            saveCards(all);
                        }
                    }).show());
        }
        card("+  افزودن کارت", 0xFFFFFFFF, 0xFF0D6B66).setOnClickListener(x -> addCard());
    }

    private void addCard() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 16, 48, 0);
        EditText number = new EditText(this), name = new EditText(this);
        number.setHint("شماره ۱۶ رقمی کارت");
        number.setInputType(InputType.TYPE_CLASS_PHONE);
        name.setHint("نام دارنده یا عنوان کارت");
        form.addView(number);
        form.addView(name);
        new AlertDialog.Builder(this).setTitle("کارت جدید").setView(form)
                .setNegativeButton("انصراف", null)
                .setPositiveButton("ذخیره", (dialog, which) -> {
                    String n = SmsParser.clean(number.getText().toString()).replaceAll("[^0-9]", "");
                    if (!valid(n)) {
                        Toast.makeText(this, "شماره کارت درست نیست", Toast.LENGTH_LONG).show();
                        return;
                    }
                    List<String> all = cards();
                    all.add(n + ";" + name.getText().toString().replace(";", "").replace("\n", " "));
                    saveCards(all);
                }).show();
    }

    private String build() {
        Report all = new Report();
        for (String[] f : rows())
            all.add(new SmsParser.Tx(Boolean.parseBoolean(f[1]), Long.parseLong(f[2]),
                    Long.parseLong(f[3]), f[4]), Long.parseLong(f[0]));
        StringBuilder out = new StringBuilder("حساب‌یار (مبلغ‌ها به ریال)\n");
        String[] titles = {"روزانه", "ماهانه", "سالانه"};
        for (Report.Period p : Report.Period.values()) {
            out.append("\n■ گزارش ").append(titles[p.ordinal()]).append('\n');
            all.by(p).forEach((date, t) -> out.append(date + "\nواریز: " + money(t.in) + "\nبرداشت: "
                    + money(t.out) + "\nخالص: " + money(t.net()) + "\n"));
        }
        out.append("\n■ خرج‌ها\n");
        spending().forEach((bank, reasons) -> {
            out.append(bank).append('\n');
            reasons.forEach((why, sum) -> out.append(why + ": " + money(sum) + "\n"));
        });
        out.append("\n■ تراکنش‌ها\n");
        for (String[] f : rows()) {
            boolean deposit = Boolean.parseBoolean(f[1]);
            out.append(when(f[0]) + "  " + f[5] + "\n" + (deposit ? "واریز " : "برداشت ")
                    + money(Long.parseLong(f[2])) + (deposit ? "" : "  " + reason(f[0])) + "\n");
        }
        return out.toString();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 2 || result != RESULT_OK || data == null) return;
        PdfDocument pdf = new PdfDocument();
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            TextPaint paint = new TextPaint();
            paint.setTextSize(12);
            String[] lines = build().split("\n", -1);
            int perPage = 40;
            for (int start = 0, n = 1; start < lines.length; start += perPage, n++) {
                PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, n).create());
                String part = String.join("\n", Arrays.copyOfRange(lines, start, Math.min(start + perPage, lines.length)));
                page.getCanvas().translate(40, 40);
                StaticLayout.Builder.obtain(part, 0, part.length(), paint, 515)
                        .setTextDirection(TextDirectionHeuristics.RTL).build().draw(page.getCanvas());
                pdf.finishPage(page);
            }
            pdf.writeTo(out);
            saved = data.getData();
            Toast.makeText(this, "PDF ذخیره شد", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "ذخیره PDF ناموفق بود", Toast.LENGTH_LONG).show();
        } finally {
            pdf.close();
        }
    }

    private void send() {
        if (saved == null) {
            Toast.makeText(this, "اول PDF را ذخیره کنید", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND).setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, saved).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("pdf", saved));
        startActivity(Intent.createChooser(i, "ارسال گزارش"));
    }
}
