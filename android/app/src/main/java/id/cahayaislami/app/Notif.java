package id.cahayaislami.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

/** Saluran notifikasi dan helper kecil. */
final class Notif {
    static final String CH_ADZAN = "adzan";
    static final String CH_REMIND = "pengingat";
    static final String CH_DAILY = "harian";
    static final String CH_ONGOING = "berikutnya";
    static final int ONGOING_ID = 7001;

    private Notif() {}

    static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;

        // Suara adzan diputar oleh AdzanService, jadi saluran ini tanpa suara bawaan.
        NotificationChannel adzan = new NotificationChannel(CH_ADZAN, "Adzan waktu sholat", NotificationManager.IMPORTANCE_HIGH);
        adzan.setDescription("Adzan saat waktu sholat tiba");
        adzan.setSound(null, null);
        adzan.enableVibration(true);
        adzan.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(adzan);

        NotificationChannel rem = new NotificationChannel(CH_REMIND, "Pengingat sholat", NotificationManager.IMPORTANCE_HIGH);
        rem.setDescription("Pengingat sebelum dan saat waktu sholat");
        rem.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        rem.enableVibration(true);
        rem.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(rem);

        NotificationChannel daily = new NotificationChannel(CH_DAILY, "Pengingat harian", NotificationManager.IMPORTANCE_DEFAULT);
        daily.setDescription("Ayat & hadis harian, dzikir pagi-petang, puasa sunnah, Jumat, tahajud");
        nm.createNotificationChannel(daily);

        NotificationChannel next = new NotificationChannel(CH_ONGOING, "Waktu sholat berikutnya", NotificationManager.IMPORTANCE_LOW);
        next.setDescription("Notifikasi tetap berisi waktu sholat berikutnya");
        next.setSound(null, null);
        next.enableVibration(false);
        next.setShowBadge(false);
        nm.createNotificationChannel(next);
    }

    static PendingIntent openApp(Context ctx) {
        return openApp(ctx, null);
    }

    /** Membuka aplikasi; route (mis. "surah:18:1") diteruskan ke halaman web. */
    static PendingIntent openApp(Context ctx, String route) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int code = 1;
        if (route != null && !route.isEmpty()) {
            i.putExtra("route", route);
            code = 100 + (route.hashCode() & 0xffff);
        }
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
