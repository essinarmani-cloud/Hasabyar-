package ir.hesabyar;

import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;

public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        StringBuilder body = new StringBuilder();
        String sender = "";
        for (SmsMessage m : Telephony.Sms.Intents.getMessagesFromIntent(intent)) {
            body.append(m.getMessageBody());
            sender = String.valueOf(m.getOriginatingAddress()).replace(";", "");
        }
        SmsParser.Tx tx = SmsParser.parse(body.toString());
        // بدون مانده، پیامک بانکی حساب نمی‌شود
        if (tx == null || tx.balance == null) return;
        SharedPreferences p = context.getSharedPreferences("tx", Context.MODE_PRIVATE);
        String line = System.currentTimeMillis() + ";" + tx.deposit + ";" + tx.amount + ";" + tx.balance + ";" + tx.type + ";" + Banks.detect(body.toString(), sender) + "\n";
        p.edit().putString("all", p.getString("all", "") + line).apply();
    }
}
