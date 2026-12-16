package id.cahayaislami.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Pembungkus WebView untuk Cahaya Islami + jembatan alarm adzan native. */
public class MainActivity extends Activity {
    static final String HOME = "https://darkrotto04.github.io/Cahaya-Islam/";
    static final String HOST = "darkrotto04.github.io";
    private static final int REQ_FILE = 11, REQ_LOC = 12, REQ_NOTIF = 13;

    private WebView web;
    private ValueCallback<Uri[]> fileCb;
    private GeolocationPermissions.Callback geoCb;
    private String geoOrigin;
    private TextToSpeech tts;
    private boolean ttsReady;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#0E1430"));
        getWindow().setNavigationBarColor(Color.parseColor("#0E1430"));
        Notif.ensureChannels(this);

        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " CahayaNative/1");
        web.addJavascriptInterface(new Bridge(), "CahayaNative");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                // iframe (mis. Firebase Auth) tetap dimuat di dalam WebView, jangan dibuka di browser
                if (!r.isForMainFrame()) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    cb.invoke(origin, true, false);
                } else {
                    geoCb = cb;
                    geoOrigin = origin;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });

        if (saved != null) web.restoreState(saved);
        else web.loadUrl(HOME);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        AlarmScheduler.scheduleAll(this);
        takeRouteFrom(getIntent());
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        if (req == REQ_LOC && geoCb != null) {
            geoCb.invoke(geoOrigin, ok, false);
            geoCb = null;
        }
        js("window.__nativePerm&&window.__nativePerm()");
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        int k = e.getKeyCode();
        if (AdzanService.playing && (k == android.view.KeyEvent.KEYCODE_VOLUME_UP || k == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getAction() == android.view.KeyEvent.ACTION_DOWN)
                startService(new Intent(this, AdzanService.class).setAction(AdzanService.ACTION_STOP));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        takeRouteFrom(intent);
    }

    private volatile String pendingRoute = null;

    private void takeRouteFrom(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra("stopAdzan", false)) {
            intent.removeExtra("stopAdzan");
            startService(new Intent(this, AdzanService.class).setAction(AdzanService.ACTION_STOP));
        }
        String r = intent.getStringExtra("route");
        if (r != null && !r.isEmpty()) {
            pendingRoute = r;
            intent.removeExtra("route");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) js("window.__nativeResume&&window.__nativeResume()");
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("(window.__nativeBack?window.__nativeBack():'exit')", v -> {
            if (v == null || v.contains("exit")) {
                if (web.canGoBack()) web.goBack();
                else finish();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private void js(String code) {
        runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    private void toast(String m) {
        runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_SHORT).show());
    }

    /** Fungsi yang bisa dipanggil dari JavaScript: window.CahayaNative.xxx() */
    class Bridge {
        @JavascriptInterface public int version() { return 3; }

        @JavascriptInterface public void googleSignIn(String webClientId) {
            runOnUiThread(() -> GoogleAuth.signIn(MainActivity.this, webClientId, (tok, err) ->
                    js("window.__nativeGoogle&&window.__nativeGoogle(" + org.json.JSONObject.quote(tok == null ? "" : tok)
                            + "," + org.json.JSONObject.quote(err == null ? "" : err) + ")")));
        }

        @JavascriptInterface public String takeRoute() {
            String r = pendingRoute;
            pendingRoute = null;
            return r == null ? "" : r;
        }

        @JavascriptInterface public int schedule(String json) {
            AlarmScheduler.save(MainActivity.this, json);
            return AlarmScheduler.scheduleAll(MainActivity.this);
        }

        @JavascriptInterface public void testAdzan(String sound, int seconds) {
            AlarmScheduler.test(MainActivity.this, sound, seconds);
        }

        @JavascriptInterface public void stopAdzan() {
            startService(new Intent(MainActivity.this, AdzanService.class).setAction(AdzanService.ACTION_STOP));
        }

        @JavascriptInterface public String notifState() {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.areNotificationsEnabled()) return "granted";
            if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) return "default";
            return "denied";
        }

        @JavascriptInterface public void requestNotif() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                } else openNotifSettings();
            });
        }

        @JavascriptInterface public void openNotifSettings() {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            try { startActivity(i); } catch (Exception e) { openAppSettings(); }
        }

        @JavascriptInterface public void openAppSettings() {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) {}
        }

        @JavascriptInterface public boolean batteryFree() {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
        }

        @JavascriptInterface public void requestBattery() {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception ignored) {}
            }
        }

        @JavascriptInterface public boolean canExact() { return AlarmScheduler.canExact(MainActivity.this); }

        @JavascriptInterface public void openExactSettings() {
            if (Build.VERSION.SDK_INT >= 31) {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) {}
            }
        }

        @JavascriptInterface public void downloadSound(String id, String url) {
            new Thread(() -> {
                File f = new File(getFilesDir(), "adzan_" + id + ".mp3");
                if (f.exists() && f.length() > 10000) return;
                File tmp = new File(getFilesDir(), "adzan_" + id + ".tmp");
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[16384];
                        int r;
                        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    }
                    if (tmp.length() > 10000) tmp.renameTo(f);
                } catch (Exception e) {
                    tmp.delete();
                }
            }).start();
        }

        @JavascriptInterface public boolean soundReady(String id) {
            File f = new File(getFilesDir(), "adzan_" + id + ".mp3");
            return f.exists() && f.length() > 10000;
        }

        @JavascriptInterface public void speak(String text, String lang) {
            runOnUiThread(() -> {
                if (tts == null) {
                    tts = new TextToSpeech(MainActivity.this, st -> {
                        ttsReady = st == TextToSpeech.SUCCESS;
                        if (ttsReady) say(text, lang);
                    });
                } else if (ttsReady) say(text, lang);
            });
        }

        private void say(String text, String lang) {
            Locale loc = Locale.forLanguageTag(lang == null || lang.isEmpty() ? "id-ID" : lang);
            int r = tts.setLanguage(loc);
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                toast("Suara bahasa ini belum terpasang di HP (Pengaturan → Text-to-speech)");
                return;
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cahaya");
        }

        @JavascriptInterface public void stopSpeak() {
            if (tts != null) tts.stop();
        }

        @JavascriptInterface public void saveText(String name, String content) {
            try {
                byte[] data = content.getBytes(StandardCharsets.UTF_8);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    try (OutputStream out = getContentResolver().openOutputStream(u)) { out.write(data); }
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    try (OutputStream out = new FileOutputStream(new File(dir, name))) { out.write(data); }
                }
                toast("Tersimpan di folder Download: " + name);
            } catch (Exception e) {
                toast("Gagal menyimpan file");
            }
        }

        @JavascriptInterface public void exit() {
            runOnUiThread(MainActivity.this::finishAndRemoveTask);
        }
    }
}
