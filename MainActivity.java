package ir.hesabyar;

import android.Manifest;
import android.app.Activity;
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
    private TextView text;
    private Uri saved;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(40, 40, 40, 40);
        Button save = new Button(this), send = new Button(this);
        save.setText("ذخیره PDF");
        send.setText("ارسال PDF");
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, "hesabyar.pdf"), 2); } });
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { send(); } });
        text = new TextView(this);
        text.setTextSize(16);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        page.addView(save);
        page.addView(send);
        page.addView(scroll);
        setContentView(page);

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
        text.setText(build());
    }

    private String build() {
        Report all = new Report();
        Map<String, Report> senders = new TreeMap<>();
        for (String line : getSharedPreferences("tx", MODE_PRIVATE).getString("all", "").split("\n")) {
            String[] f = line.split(";");
            if (f.length < 6) continue;
            SmsParser.Tx tx = new SmsParser.Tx(Boolean.parseBoolean(f[1]), Long.parseLong(f[2]),
                    Long.parseLong(f[3]), f[4]);
            long time = Long.parseLong(f[0]);
            all.add(tx, time);
            if (!senders.containsKey(f[5])) senders.put(f[5], new Report());
            senders.get(f[5]).add(tx, time);
        }
        StringBuilder out = new StringBuilder("حساب‌یار (مبلغ‌ها به ریال)\n");
        String[] titles = {"روزانه", "ماهانه", "سالانه"};
        for (Report.Period p : Report.Period.values()) {
            out.append("\n■ گزارش ").append(titles[p.ordinal()]).append('\n');
            append(out, all.by(p));
        }
        for (Map.Entry<String, Report> e : senders.entrySet()) {
            String name = e.getKey();
            Report report = e.getValue();
            out.append("\n■ سالانه، ").append(name).append('\n');
            append(out, report.by(Report.Period.YEAR));
        }
        return out.toString();
    }

    private void append(StringBuilder out, Map<String, Report.Total> totals) {
        for (Map.Entry<String, Report.Total> e : totals.entrySet()) {
            String date = e.getKey();
            Report.Total t = e.getValue();
            out.append(String.format(Locale.US,
                "%s\nواریز: %,d\nبرداشت: %,d\nخالص: %,d\nکارمزد: %,d\n", date, t.in, t.out, t.net(), t.fee));
        }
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
