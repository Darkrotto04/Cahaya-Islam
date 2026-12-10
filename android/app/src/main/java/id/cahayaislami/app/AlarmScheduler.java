package id.cahayaislami.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** Menyimpan jadwal dari aplikasi web dan memasangnya sebagai alarm sistem. */
final class AlarmScheduler {
    private static final String PREF = "cahaya";
    private static final String KEY_SCHED = "sched";
    private static final String KEY_COUNT = "count";
    private static final int BASE = 1000;
    private static final int MAX = 220;

    private AlarmScheduler() {}

    static void save(Context ctx, String json) {
        prefs(ctx).edit().putString(KEY_SCHED, json == null ? "[]" : json).apply();
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static boolean canExact(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        return am != null && am.canScheduleExactAlarms();
    }

    /** Batalkan alarm lama, lalu pasang semua jadwal yang masih di masa depan. */
    static int scheduleAll(Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am == null) return 0;
        SharedPreferences p = prefs(ctx);
        int old = p.getInt(KEY_COUNT, 0);
        for (int i = 0; i < Math.max(old, MAX); i++) {
            PendingIntent pi = PendingIntent.getBroadcast(ctx, BASE + i, new Intent(ctx, AlarmReceiver.class),
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) { am.cancel(pi); pi.cancel(); }
        }
        int n = 0;
        boolean hasOngoing = false;
        try {
            JSONArray arr = new JSONArray(p.getString(KEY_SCHED, "[]"));
            long now = System.currentTimeMillis();
            boolean exact = canExact(ctx);
            for (int i = 0; i < arr.length(); i++) if ("ongoing".equals(arr.getJSONObject(i).optString("mode"))) hasOngoing = true;
            for (int i = 0; i < arr.length() && n < MAX; i++) {
                JSONObject o = arr.getJSONObject(i);
                long t = o.optLong("t", 0);
                if (t <= now) continue;
                Intent it = new Intent(ctx, AlarmReceiver.class)
                        .putExtra("title", o.optString("title", "Waktu sholat"))
                        .putExtra("text", o.optString("text", ""))
                        .putExtra("mode", o.optString("mode", "notif"))
                        .putExtra("sound", o.optString("sound", "makkah"))
                        .putExtra("tag", o.optString("p", "sholat"))
                        .putExtra("ch", o.optString("ch", ""))
                        .putExtra("route", o.optString("route", ""));
                if ("ongoing".equals(o.optString("mode"))) hasOngoing = true;
                PendingIntent pi = PendingIntent.getBroadcast(ctx, BASE + n, it,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
                n++;
            }
        } catch (Exception ignored) {
        }
        if (!hasOngoing) {
            android.app.NotificationManager nm = ctx.getSystemService(android.app.NotificationManager.class);
            if (nm != null) nm.cancel(Notif.ONGOING_ID);
        }
        p.edit().putInt(KEY_COUNT, n).apply();
        return n;
    }

    /** Alarm uji: berbunyi beberapa detik lagi, tidak mengganggu jadwal. */
    static void test(Context ctx, String sound, int seconds) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent it = new Intent(ctx, AlarmReceiver.class)
                .putExtra("title", "Uji adzan Cahaya")
                .putExtra("text", "Pengingat berjalan walau aplikasi ditutup.")
                .putExtra("mode", "adzan")
                .putExtra("sound", sound)
                .putExtra("tag", "test");
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 999, it,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long t = System.currentTimeMillis() + Math.max(3, seconds) * 1000L;
        if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
    }
}
