package ir.hesabyar;

import android.content.*;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            save(context, intent);
        } catch (Throwable e) {
            context.getSharedPreferences("error", Context.MODE_PRIVATE).edit()
                    .putString("last", android.util.Log.getStackTraceString(e)).apply();
        }
    }

    private void save(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        StringBuilder body = new StringBuilder();
        String sender = "";
        for (SmsMessage m : Telephony.Sms.Intents.getMessagesFromIntent(intent)) {
            body.append(m.getMessageBody());
            sender = String.valueOf(m.getOriginatingAddress()).replace(";", "");
        }
        // پیامک از شماره موبایل شخصی، پیامک بانک نیست (جلوگیری از تراکنش جعلی)
        if (sender.matches("(\\+98|0098|0)?9[0-9]{9}")) return;
        SmsParser.Tx tx = SmsParser.parse(body.toString());
        // بدون مانده، پیامک بانکی حساب نمی‌شود
        if (tx == null || tx.balance == null) return;
        SharedPreferences p = context.getSharedPreferences("tx", Context.MODE_PRIVATE);
        String line = System.currentTimeMillis() + ";" + tx.deposit + ";" + tx.amount + ";" + tx.balance + ";" + tx.type + ";" + Banks.detect(body.toString(), sender) + "\n";
        p.edit().putString("all", p.getString("all", "") + line).apply();
        announce(context, tx, Banks.detect(body.toString(), sender));
    }

    /** اعلان صدادار برای هر واریز و برداشت */
    private void announce(Context context, SmsParser.Tx tx, String bank) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("tx", "واریز و برداشت",
                NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        String title = (tx.deposit ? "واریز " : "برداشت ")
                + String.format(java.util.Locale.US, "%,d", tx.amount) + " ریال";
        String text = bank + (tx.deposit ? "" : " | بزنید و دلیل خرج را ثبت کنید");
        manager.notify((int) (System.currentTimeMillis() % 1000000) + 10,
                new Notification.Builder(context, "tx")
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(title)
                        .setContentText(text)
                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                        .setContentIntent(open)
                        .setAutoCancel(true)
                        .build());
    }
}
