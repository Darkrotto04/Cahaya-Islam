package id.cahayaislami.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.File;

/** Memutar suara adzan sebagai layanan latar depan, dengan tombol Hentikan di notifikasi. */
public class AdzanService extends Service {
    static final String ACTION_STOP = "id.cahayaislami.app.STOP_ADZAN";
    private static final int NID = 4242;
    private MediaPlayer player;
    private String title = "Waktu sholat";
    private String text = "";

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            finish(true);
            return START_NOT_STICKY;
        }
        Notif.ensureChannels(this);
        if (intent != null) {
            if (intent.getStringExtra("title") != null) title = intent.getStringExtra("title");
            if (intent.getStringExtra("text") != null) text = intent.getStringExtra("text");
        }
        Notification n = build(true);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NID, n);
        play(intent == null ? "makkah" : intent.getStringExtra("sound"));
        return START_NOT_STICKY;
    }

    private Notification build(boolean playing) {
        Intent stop = new Intent(this, AdzanService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, Notif.CH_ADZAN)
                : new Notification.Builder(this).setPriority(Notification.PRIORITY_MAX);
        b.setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(Notif.openApp(this))
                .setOngoing(playing)
                .setAutoCancel(!playing);
        if (playing) b.addAction(new Notification.Action.Builder(null, "Hentikan adzan", stopPi).build());
        return b.build();
    }

    private void play(String sound) {
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            File f = new File(getFilesDir(), "adzan_" + (sound == null ? "makkah" : sound) + ".mp3");
            if (f.exists() && f.length() > 10000) {
                player.setDataSource(f.getAbsolutePath());
            } else {
                boolean fajr = sound != null && sound.startsWith("fajr");
                Uri u = Uri.parse("android.resource://" + getPackageName() + "/" + (fajr ? R.raw.adzan_fajr : R.raw.adzan_makkah));
                player.setDataSource(this, u);
            }
            player.setOnCompletionListener(mp -> finish(false));
            player.setOnErrorListener((mp, w, e) -> { finish(false); return true; });
            player.prepare();
            player.start();
        } catch (Exception e) {
            finish(false);
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
    }

    /** Hentikan suara; notifikasi tetap tersisa (kecuali dihentikan pengguna). */
    private void finish(boolean byUser) {
        stopPlayer();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(byUser ? STOP_FOREGROUND_REMOVE : STOP_FOREGROUND_DETACH);
        else stopForeground(byUser);
        if (!byUser) {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NID, build(false));
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopPlayer();
        super.onDestroy();
    }
}
