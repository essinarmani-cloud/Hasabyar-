package ir.hesabyar;

import android.app.*;
import android.app.job.*;
import android.content.Intent;

/** هر روز یک اعلان برای دیدن گزارش. */
public class DailyJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("report", "گزارش", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        manager.notify(1, new Notification.Builder(this, "report")
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle("گزارش حساب‌یار آماده است")
                .setContentIntent(open).setAutoCancel(true).build());
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return false; }
}
