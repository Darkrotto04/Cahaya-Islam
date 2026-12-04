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
    }

    static PendingIntent openApp(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
