package id.cahayaislami.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Dipanggil sistem saat waktu sholat tiba, walau aplikasi tertutup. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        Notif.ensureChannels(ctx);
        String mode = intent.getStringExtra("mode");
        if ("adzan".equals(mode)) {
            Intent svc = new Intent(ctx, AdzanService.class).putExtras(intent);
            try {
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc);
                else ctx.startService(svc);
                return;
            } catch (Exception e) {
                // Jika layanan tidak boleh dimulai, tetap tampilkan notifikasi biasa.
            }
        }
        String title = intent.getStringExtra("title");
        String text = intent.getStringExtra("text");
        String tag = intent.getStringExtra("tag");
        String route = intent.getStringExtra("route");
        NotificationManager nm0 = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if ("ongoing".equals(mode)) {
            Notification.Builder o = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, Notif.CH_ONGOING)
                    : new Notification.Builder(ctx).setPriority(Notification.PRIORITY_LOW);
            o.setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(title == null ? "" : title)
                    .setContentText(text == null ? "" : text)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(Notif.openApp(ctx, route));
            if (nm0 != null) nm0.notify(Notif.ONGOING_ID, o.build());
            return;
        }
        boolean daily = "harian".equals(intent.getStringExtra("ch"));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, daily ? Notif.CH_DAILY : Notif.CH_REMIND)
                : new Notification.Builder(ctx).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        b.setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title == null ? "Waktu sholat" : title)
                .setContentText(text == null ? "" : text)
                .setStyle(new Notification.BigTextStyle().bigText(text == null ? "" : text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(Notif.openApp(ctx, route))
                .setAutoCancel(true);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(("r" + tag).hashCode(), b.build());
    }
}
