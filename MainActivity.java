package ir.hesabyar;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.view.WindowManager;
import android.view.Gravity;
import android.app.AlertDialog;
import org.json.JSONObject;
import java.util.LinkedHashSet;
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
    private static final String[] REASONS = {"نامشخص", "خرید کالا", "فروش و درآمد", "حمل و نقل",
            "حقوق و دستمزد", "سوخت و خودرو", "هزینه شرکت", "مواد اولیه", "مالیات", "کارمزد بانکی",
            "شخصی", "انتقال داخلی", "خوراک", "خرید خانه", "قبض و شارژ", "درمان", "قسط و بدهی", "سایر"};
    private static final String UNKNOWN = "نامشخص";
    private LinearLayout list;
    private Uri saved;
    private String password;
    private LinearLayout bottom;
    private int page = 0, period = 0, filter = 0;
    private boolean unlocked, asking;
    private long leftAt;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        final SharedPreferences errors = getSharedPreferences("error", MODE_PRIVATE);
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            errors.edit().putString("last", android.util.Log.getStackTraceString(e)).commit();
            if (old != null) old.uncaughtException(thread, e);
        });
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        bottom = new LinearLayout(this);
        bottom.setPadding(24, 16, 24, 16);
        bottom.setBackgroundColor(0xFFFFFFFF);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(0xFFF1F5F4);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bottom);
        setContentView(root);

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
    protected void onStart() {
        super.onStart();
        if (System.currentTimeMillis() - leftAt > 60000) unlocked = false;
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (unlocked) leftAt = System.currentTimeMillis();
    }

    @Override
    protected void onResume() {
        super.onResume();
        KeyguardManager lock = getSystemService(KeyguardManager.class);
        if (!unlocked && lock.isDeviceSecure()) {
            list.removeAllViews();
            bottom.removeAllViews();
            if (!asking) {
                asking = true;
                startActivityForResult(lock.createConfirmDeviceCredentialIntent("حساب‌یار", "قفل گوشی را باز کنید"), 3);
            }
            return;
        }
        unlocked = true;
        safeShow();
        report();
    }

    @Override
    public void onBackPressed() {
        if (page == 0) super.onBackPressed();
        else open(0);
    }

    private void open(int next) {
        page = next;
        safeShow();
    }

    private void safeShow() {
        try {
            show();
        } catch (Throwable e) {
            getSharedPreferences("error", MODE_PRIVATE).edit()
                    .putString("last", android.util.Log.getStackTraceString(e)).commit();
            report();
        }
    }

    /** آخرین خطا را نشان می‌دهد تا بشود آن را فرستاد */
    private void report() {
        SharedPreferences errors = getSharedPreferences("error", MODE_PRIVATE);
        String last = errors.getString("last", null);
        if (last == null) return;
        String text = last.substring(0, Math.min(1500, last.length()));
        new AlertDialog.Builder(this).setTitle("متن خطا").setMessage(text)
                .setPositiveButton("کپی", (d, w) -> {
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("error", text));
                    errors.edit().clear().apply();
                })
                .setNegativeButton("بستن", null).show();
    }

    private List<String[]> rows() {
        List<String[]> rows = new ArrayList<>();
        for (String line : getSharedPreferences("tx", MODE_PRIVATE).getString("all", "").split("\n")) {
            String[] f = line.trim().split(";");  // اندروید گاهی ابتدای خط فاصله می‌گذارد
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

    private void key(String text, int color, final int target) {
        TextView v = card(text, color, 0xFFFFFFFF);
        v.setTextSize(21);
        v.setGravity(Gravity.CENTER);
        v.setPadding(36, 64, 36, 64);
        v.setOnClickListener(x -> open(target));
    }

    private Button button(LinearLayout row, String text, boolean active, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(active ? 0xFFFFFFFF : 0xFF0D6B66);
        b.setBackgroundColor(active ? 0xFF0D6B66 : 0xFFDDEBE9);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(6, 0, 6, 0);
        row.addView(b, p);
        return b;
    }

    private LinearLayout tabs(String[] names, int selected, java.util.function.IntConsumer choose) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            button(row, names[i], i == selected, x -> { choose.accept(index); safeShow(); });
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = 24;
        list.addView(row, p);
        return row;
    }

    private Report totals() {
        Report report = new Report();
        for (String[] f : rows())
            report.add(new SmsParser.Tx(Boolean.parseBoolean(f[1]), Long.parseLong(f[2]),
                    Long.parseLong(f[3]), f[4]), Long.parseLong(f[0]));
        return report;
    }

    private void show() {
        list.removeAllViews();
        bottom.removeAllViews();
        bottom.setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        // جلوگیری از عکس گرفتن در صفحه کارت‌ها و تراکنش‌ها
        if (page == 2 || page == 3) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (page == 0) {
            title("حساب‌یار");
            key("📊  گزارش‌ها", 0xFF0D6B66, 1);
            key("💬  واریز و برداشت", 0xFF1D3557, 2);
            key("💳  کارت‌های من", 0xFF4A3B78, 3);
            key("🧾  خرج‌ها به تفکیک بانک", 0xFF8A4B12, 4);
            card("🔐  پشتیبان‌گیری و بازیابی", 0xFFFFFFFF, 0xFF0D6B66).setOnClickListener(v ->
                    new AlertDialog.Builder(this).setItems(new String[]{"ساخت فایل پشتیبان", "بازیابی از فایل"},
                            (d, which) -> askPassword(which == 0)).show());
            button(bottom, "ذخیره PDF", true, v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")
                    .putExtra(Intent.EXTRA_TITLE, "hesabyar.pdf"), 2));
            button(bottom, "ارسال PDF", false, v -> send());
            return;
        }
        button(new_row(), "بازگشت به صفحه اول", false, v -> open(0));
        if (page == 1) showReports();
        else if (page == 2) showTransactions();
        else if (page == 3) showCards();
        else showSpending();
    }

    private LinearLayout new_row() {
        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = 24;
        list.addView(row, p);
        return row;
    }

    private void showReports() {
        tabs(new String[]{"روزانه", "ماهانه", "سالانه"}, period, i -> period = i);
        Map<String, Report.Total> totals = totals().by(Report.Period.values()[period]);
        List<String> dates = new ArrayList<>(totals.keySet());
        Collections.reverse(dates);
        if (dates.isEmpty()) card("هنوز تراکنشی ثبت نشده", 0xFFFFFFFF, 0xFF132A2C);
        for (String date : dates) {
            Report.Total t = totals.get(date);
            card(date + "\n\nواریز: " + money(t.in) + "\nبرداشت: " + money(t.out)
                    + "\nخالص: " + money(t.net()) + "\nکارمزد: " + money(t.fee), 0xFFFFFFFF, 0xFF132A2C);
        }
    }

    private void showTransactions() {
        tabs(new String[]{"همه", "واریز", "برداشت"}, filter, i -> filter = i);
        List<String[]> rows = rows();
        for (int i = rows.size() - 1; i >= 0; i--) {
            String[] f = rows.get(i);
            boolean deposit = Boolean.parseBoolean(f[1]);
            if (filter == 1 && !deposit || filter == 2 && deposit) continue;
            String text = (deposit ? "▲ واریز  " : "▼ برداشت  ") + money(Long.parseLong(f[2])) + " ریال\n"
                    + f[5] + "  |  " + when(f[0]) + "\nمانده: " + money(Long.parseLong(f[3]))
                    + (deposit ? "\nبابت: " : "\nبرای: ") + reason(f[0]);
            TextView v = card(text, deposit ? 0xFFE3F4E8 : 0xFFFBE9E7, deposit ? 0xFF1B5E30 : 0xFF8E2A2A);
            v.setOnClickListener(x -> new AlertDialog.Builder(this)
                    .setTitle(deposit ? "این پول بابت چیست؟" : "برای چه خرج شد؟")
                    .setSingleChoiceItems(REASONS, Math.max(0, Arrays.asList(REASONS).indexOf(reason(f[0]))), (dialog, which) -> {
                        dialog.dismiss();
                        getSharedPreferences("why", MODE_PRIVATE).edit().putString(f[0], REASONS[which]).apply();
                        safeShow();
                    }).show());
        }
    }

    private void showSpending() {
        title("خرج‌ها");
        spending().forEach((bank, reasons) -> {
            StringBuilder b = new StringBuilder(bank);
            reasons.forEach((why, sum) -> b.append('\n').append(why).append(": ").append(money(sum)));
            card(b.toString(), 0xFFFFFFFF, 0xFF132A2C);
        });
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
        safeShow();
    }

    private void showCards() {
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

    private void askPassword(boolean making) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 16, 48, 0);
        EditText first = new EditText(this), again = new EditText(this);
        int hidden = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        first.setInputType(hidden);
        again.setInputType(hidden);
        first.setHint("رمز فایل (حداقل ۶ حرف یا رقم)");
        again.setHint("تکرار رمز");
        form.addView(first);
        if (making) form.addView(again);
        new AlertDialog.Builder(this).setTitle(making ? "رمز پشتیبان (فراموشش نکنید)" : "رمز فایل پشتیبان")
                .setView(form).setNegativeButton("انصراف", null)
                .setPositiveButton("ادامه", (d, w) -> {
                    password = first.getText().toString();
                    if (making && (password.length() < 6 || !password.equals(again.getText().toString()))) {
                        Toast.makeText(this, "رمز کوتاه است یا تکرارش یکی نیست", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Intent i = new Intent(making ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(making ? "application/octet-stream" : "*/*");
                    if (making) i.putExtra(Intent.EXTRA_TITLE, "hesabyar-backup.hsb");
                    startActivityForResult(i, making ? 4 : 5);
                }).show();
    }

    private javax.crypto.Cipher cipher(int mode, byte[] salt, byte[] iv) throws Exception {
        byte[] key = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, 120000, 256))
                .getEncoded();
        javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, iv));
        return c;
    }

    private void backupFile(boolean making, Uri uri) {
        if (password == null) {
            Toast.makeText(this, "دوباره تلاش کنید", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            if (making) {
                JSONObject all = new JSONObject();
                all.put("tx", getSharedPreferences("tx", MODE_PRIVATE).getString("all", ""));
                all.put("cards", getSharedPreferences("cards", MODE_PRIVATE).getString("all", ""));
                all.put("why", new JSONObject(getSharedPreferences("why", MODE_PRIVATE).getAll()));
                byte[] salt = new byte[16], iv = new byte[12];
                java.security.SecureRandom random = new java.security.SecureRandom();
                random.nextBytes(salt);
                random.nextBytes(iv);
                byte[] secret = cipher(javax.crypto.Cipher.ENCRYPT_MODE, salt, iv)
                        .doFinal(all.toString().getBytes("UTF-8"));
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    out.write(salt);
                    out.write(iv);
                    out.write(secret);
                }
                Toast.makeText(this, "پشتیبان ساخته شد", Toast.LENGTH_LONG).show();
            } else {
                java.io.ByteArrayOutputStream file = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0; ) {
                        file.write(part, 0, n);
                        if (file.size() > 20_000_000) throw new IllegalStateException("too big");
                    }
                }
                byte[] b = file.toByteArray();
                byte[] plain = cipher(javax.crypto.Cipher.DECRYPT_MODE,
                        Arrays.copyOfRange(b, 0, 16), Arrays.copyOfRange(b, 16, 28))
                        .doFinal(Arrays.copyOfRange(b, 28, b.length));
                JSONObject all = new JSONObject(new String(plain, "UTF-8"));
                // ادغام: چیزی که الان روی گوشی است پاک نمی‌شود
                merge("tx", all.getString("tx"));
                merge("cards", all.getString("cards"));
                JSONObject why = all.getJSONObject("why");
                SharedPreferences.Editor edit = getSharedPreferences("why", MODE_PRIVATE).edit();
                for (java.util.Iterator<String> k = why.keys(); k.hasNext(); ) {
                    String id = k.next();
                    edit.putString(id, why.getString(id));
                }
                edit.apply();
                Toast.makeText(this, "اطلاعات بازیابی شد", Toast.LENGTH_LONG).show();
                safeShow();
            }
        } catch (Exception e) {
            Toast.makeText(this, making ? "ساخت پشتیبان ناموفق بود" : "رمز اشتباه است یا فایل خراب است",
                    Toast.LENGTH_LONG).show();
        } finally {
            password = null;
        }
    }

    private void merge(String name, String old) {
        SharedPreferences p = getSharedPreferences(name, MODE_PRIVATE);
        LinkedHashSet<String> lines = new LinkedHashSet<>();
        for (String line : (old + "\n" + p.getString("all", "")).split("\n"))
            if (!line.trim().isEmpty()) lines.add(line.trim());
        List<String> sorted = new ArrayList<>(lines);
        if (name.equals("tx")) Collections.sort(sorted);
        String joined = String.join("\n", sorted);
        // هر تراکنش باید با خط جدید تمام شود تا بعدی به آن نچسبد
        if (name.equals("tx") && !joined.isEmpty()) joined += "\n";
        p.edit().putString("all", joined).apply();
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
                    + money(Long.parseLong(f[2])) + "  " + reason(f[0]) + "\n");
        }
        return out.toString();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 3) {
            asking = false;
            unlocked = result == RESULT_OK;
            if (!unlocked) finish();
            return;
        }
        if (request == 4 || request == 5) {
            if (result == RESULT_OK && data != null) backupFile(request == 4, data.getData());
            return;
        }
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
