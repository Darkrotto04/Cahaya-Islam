package id.cahayaislami.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.SystemClock;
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
    private MediaSession session;
    private BroadcastReceiver screenRx;
    private long startedAt = 0;
    static volatile boolean playing = false;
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
        if (player != null) armStopControls();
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
                .setContentIntent(playing ? openAndStop() : Notif.openApp(this))
                .setDeleteIntent(playing ? stopPi : null)
                .setOngoing(playing)
                .setAutoCancel(!playing);
        if (playing) b.addAction(new Notification.Action.Builder(null, "Hentikan adzan", stopPi).build());
        return b.build();
    }

    /** Ketuk notifikasi = hentikan adzan lalu buka aplikasi. */
    private PendingIntent openAndStop() {
        Intent i = new Intent(this, MainActivity.class).putExtra("stopAdzan", true);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Tombol volume (naik/turun) dan tombol power menghentikan adzan,
     * sehingga tidak bergantung pada tampilan notifikasi tiap merek HP.
     */
    private void armStopControls() {
        startedAt = SystemClock.elapsedRealtime();
        try {
            session = new MediaSession(this, "CahayaAdzan");
            session.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE, 10, 5) {
                @Override public void onAdjustVolume(int direction) { stopByUser(); }
            });
            session.setCallback(new MediaSession.Callback() {
                @Override public void onStop() { stopByUser(); }
                @Override public void onPause() { stopByUser(); }
                @Override public boolean onMediaButtonEvent(Intent i) { stopByUser(); return true; }
            });
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_STOP | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                    .build());
            session.setActive(true);
        } catch (Exception ignored) {}
        screenRx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(a)) stopByUser();
                // layar dinyalakan dengan tombol power (abaikan 3 detik pertama: layar bisa menyala karena notifikasi)
                else if (Intent.ACTION_SCREEN_ON.equals(a) && SystemClock.elapsedRealtime() - startedAt > 3000) stopByUser();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenRx, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screenRx, f);
        } catch (Exception ignored) {}
    }

    private void releaseStopControls() {
        if (session != null) {
            try { session.setActive(false); session.release(); } catch (Exception ignored) {}
            session = null;
        }
        if (screenRx != null) {
            try { unregisterReceiver(screenRx); } catch (Exception ignored) {}
            screenRx = null;
        }
    }

    private void stopByUser() {
        if (player == null) return;
        finish(true);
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
            playing = true;
        } catch (Exception e) {
            finish(false);
        }
    }

    private void stopPlayer() {
        playing = false;
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
    }

    /** Hentikan suara; notifikasi tetap tersisa (kecuali dihentikan pengguna). */
    private void finish(boolean byUser) {
        stopPlayer();
        releaseStopControls();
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
        releaseStopControls();
        super.onDestroy();
    }
}
