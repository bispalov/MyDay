package io.github.bispalov.myday;

import android.Manifest;
import android.app.NotificationManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.SpeechRecognizer;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * «Мій день» — те, чого не вміє сайт:
 *  sync {plan, done, snooze} — розклад і відмітки для нагадувань (рядки JSON); test {sec} — пробний сигнал; stopAlert — тиша;
 *  pending і подія "alarm" — яке нагадування відкрило застосунок {kind, date, id};
 *  checks / fix {what} — дозволи, від яких залежать нагадування, і системні вікна, де їх вмикають;
 *  widget {add} — чи є віджет на екрані {n} і чи вміє телефон додати його кнопкою {can}; add — попросити додати;
 *  saveVoice {data} — запис голосу близького; dial {phone}; share {text, data, mime, name}; saveFile {name, data, mime} — у «Завантаження»;
 *  stt {pcm, lang} — слова з готового запису (16 кГц, 16 біт, моно, base64) → {text}; лише Android 13+;
 *  print {name} — друк сторінки або PDF; getInfo, downloadApk, canInstall, openInstallSettings, install — оновлення.
 */
@CapacitorPlugin(name = "MyDayNative", permissions = { @Permission(alias = "notif", strings = { Manifest.permission.POST_NOTIFICATIONS }) })
public class MyDayNativePlugin extends Plugin {
    private static JSObject waiting;
    private static MyDayNativePlugin live;

    static void arrived(Intent i) {
        JSObject o = new JSObject();
        o.put("kind", i.getStringExtra("kind"));
        o.put("date", i.getStringExtra("date"));
        o.put("id", i.getStringExtra("id"));
        waiting = o;
        if (live != null) live.notifyListeners("alarm", new JSObject());
    }

    private void font() {
        WebView w = getBridge().getWebView();
        w.getSettings().setTextZoom(100);
        w.addJavascriptInterface(new Sys(getActivity().getResources().getConfiguration().fontScale), "MyDaySys");
    }

    /** Розмір шрифту телефона для native.js. */
    public static class Sys {
        private final float scale;
        Sys(float s) { scale = s; }
        @JavascriptInterface public float fontScale() { return scale; }
    }

    // load() викликається до завантаження сторінки, тож MyDaySys доступний їй одразу
    @Override public void load() { live = this; font(); AlertService.channels(getContext()); Reminders.schedule(getContext()); }

    @Override protected void handleOnDestroy() { if (live == this) live = null; if (words != null) words.stop(); }

    private Words words;

    @PluginMethod
    public void stt(PluginCall call) {
        if (Build.VERSION.SDK_INT < 33) { call.reject("android 13 needed"); return; }
        final byte[] pcm;
        try { pcm = Base64.decode(call.getString("pcm", ""), Base64.DEFAULT); } catch (Exception e) { call.reject("bad sound"); return; }
        getActivity().runOnUiThread(() -> {
            if (words != null) words.stop();
            words = new Words(getContext(), pcm, call.getString("lang", "uk-UA"), text -> {
                if (text.isEmpty()) { call.reject("no words"); return; }
                JSObject r = new JSObject(); r.put("text", text); call.resolve(r);
            });
        });
    }

    @PluginMethod
    public void pending(PluginCall call) {
        JSObject o = waiting == null ? new JSObject() : waiting;
        waiting = null;
        call.resolve(o);
    }

    @PluginMethod
    public void sync(PluginCall call) {
        Reminders.prefs(getContext()).edit().putString("plan", call.getString("plan", "{}")).putString("done", call.getString("done", "[]"))
            .putString("snooze", call.getString("snooze", "{}")).commit();
        AlertService.channels(getContext());
        Reminders.schedule(getContext());
        call.resolve();
    }

    @PluginMethod
    public void test(PluginCall call) {
        int sec = call.getInt("sec", 0);
        if (sec > 0) Reminders.test(getContext(), System.currentTimeMillis() + sec * 1000L);
        else AlertService.start(getContext(), Reminders.fill(new Intent(), Reminders.testHit(getContext())));
        call.resolve();
    }

    /** Екран не гасне ще ms мілісекунд; 0 — як вирішить телефон. */
    @PluginMethod
    public void awake(PluginCall call) {
        final long ms = call.getInt("ms", 0);
        getActivity().runOnUiThread(() -> { ((MainActivity) getActivity()).hold(ms); call.resolve(); });
    }

    @PluginMethod
    public void stopAlert(PluginCall call) { AlertService.stop(getContext()); call.resolve(); }

    @PluginMethod
    public void checks(PluginCall call) {
        Context c = getContext();
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        JSObject r = new JSObject();
        r.put("notif", NotificationManagerCompat.from(c).areNotificationsEnabled() && AlertService.channelOn(c));
        r.put("exact", Reminders.exact(c));
        r.put("fsi", Build.VERSION.SDK_INT < 34 || ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).canUseFullScreenIntent());
        r.put("bat", ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName()));
        r.put("vol", (double) am.getStreamVolume(AudioManager.STREAM_ALARM) / Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_ALARM)));
        r.put("stt", Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isRecognitionAvailable(c));
        call.resolve(r);
    }

    private void open(String action, boolean pkg) {
        try {
            Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (pkg) i.setData(Uri.parse("package:" + getContext().getPackageName()));
            getContext().startActivity(i);
        } catch (Exception e) {
            getContext().startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getContext().getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    private void openNotif() {
        getContext().startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getContext().getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @PluginMethod
    public void fix(PluginCall call) {
        switch (call.getString("what", "")) {
            case "notif":
                if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED) { requestPermissionForAlias("notif", call, "notifDone"); return; }
                if (!NotificationManagerCompat.from(getContext()).areNotificationsEnabled() || !AlertService.channelOn(getContext())) openNotif();
                break;
            case "exact": if (Build.VERSION.SDK_INT >= 31) open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true); break;
            case "fsi": if (Build.VERSION.SDK_INT >= 34) open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, true); break;
            case "bat": open(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, true); break;
            case "vol": open(Settings.ACTION_SOUND_SETTINGS, false); break;
            default: open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true);
        }
        call.resolve();
    }

    @PermissionCallback
    private void notifDone(PluginCall call) {
        // Відмовили двічі — Android більше не питає, лишаються налаштування
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED
            && !ActivityCompat.shouldShowRequestPermissionRationale(getActivity(), Manifest.permission.POST_NOTIFICATIONS)) openNotif();
        call.resolve();
    }

    @PluginMethod
    public void widget(PluginCall call) {
        JSObject r = new JSObject();
        boolean can = false;
        try { can = AppWidgetManager.getInstance(getContext()).isRequestPinAppWidgetSupported(); } catch (Exception ignored) { }
        if (can && call.getBoolean("add", false)) can = AppWidgetManager.getInstance(getContext()).requestPinAppWidget(new ComponentName(getContext(), DayWidget.class), null, null);
        r.put("n", DayWidget.ids(getContext()).length);
        r.put("can", can);
        call.resolve(r);
    }

    @PluginMethod
    public void saveVoice(PluginCall call) {
        try (FileOutputStream os = new FileOutputStream(new File(getContext().getFilesDir(), "voice.webm"))) {
            os.write(Base64.decode(call.getString("data", ""), Base64.DEFAULT));
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    /** Копія даних → «Завантаження». Android 8–9 вимагає для цього зайвого дозволу: там сторінка пропонує «Надіслати». */
    @PluginMethod
    public void saveFile(PluginCall call) {
        if (Build.VERSION.SDK_INT < 29) { call.reject("no downloads"); return; }
        ContentResolver cr = getContext().getContentResolver();
        Uri uri = null;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, call.getString("name", "myday-backup.json"));
            v.put(MediaStore.MediaColumns.MIME_TYPE, call.getString("mime", "application/json"));
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            uri = cr.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
            if (uri == null) throw new Exception("insert failed");
            try (OutputStream os = cr.openOutputStream(uri)) { os.write(Base64.decode(call.getString("data", ""), Base64.DEFAULT)); }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, v, null, null);
            call.resolve();
        } catch (Exception e) {
            if (uri != null) cr.delete(uri, null, null);
            call.reject("save failed: " + e.getMessage());
        }
    }

    @PluginMethod
    public void dial(PluginCall call) {
        try {
            getContext().startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", call.getString("phone", ""), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void share(PluginCall call) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, call.getString("text", "")).setType("text/plain");
            String data = call.getString("data", "");
            if (!data.isEmpty()) {
                File dir = new File(getContext().getCacheDir(), "share");
                dir.mkdirs();
                File f = new File(dir, new File(call.getString("name", "photo.jpg")).getName());
                try (FileOutputStream os = new FileOutputStream(f)) { os.write(Base64.decode(data, Base64.DEFAULT)); }
                Uri u = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
                i.setType(call.getString("mime", "image/jpeg")).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri("", u));
            }
            getActivity().startActivity(Intent.createChooser(i, null));
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void print(PluginCall call) {
        String name = call.getString("name", "MyDay");
        getActivity().runOnUiThread(() -> {
            try {
                PrintManager pm = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
                pm.print(name, getBridge().getWebView().createPrintDocumentAdapter(name), new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
                call.resolve();
            } catch (Exception e) { call.reject(e.getMessage()); }
        });
    }

    @PluginMethod
    public void getInfo(PluginCall call) {
        try {
            PackageInfo pi = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            JSObject r = new JSObject();
            r.put("versionCode", code);
            r.put("versionName", pi.versionName);
            r.put("sdk", Build.VERSION.SDK_INT);
            call.resolve(r);
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void downloadApk(final PluginCall call) {
        final String url = call.getString("url");
        if (url == null) { call.reject("no url"); return; }
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                File dir = new File(getContext().getCacheDir(), "updates");
                dir.mkdirs();
                for (File old : dir.listFiles()) old.delete();
                File out = new File(dir, "MyDay-update.apk");
                // GitHub віддає файл через перенаправлення на інший сервер — ідемо за ним вручну
                String u = url;
                for (int i = 0; i < 6; i++) {
                    c = (HttpURLConnection) new URL(u).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(30000);
                    int code = c.getResponseCode();
                    if (code >= 300 && code < 400) { u = c.getHeaderField("Location"); c.disconnect(); c = null; continue; }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                if (c == null) throw new Exception("too many redirects");
                long total = c.getContentLengthLong(), done = 0, last = 0;
                try (InputStream is = c.getInputStream(); FileOutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (total > 0 && now - last > 250) {
                            last = now;
                            JSObject p = new JSObject();
                            p.put("p", (double) done / total);
                            notifyListeners("progress", p);
                        }
                    }
                }
                JSObject r = new JSObject();
                r.put("path", out.getAbsolutePath());
                r.put("size", done);
                call.resolve(r);
            } catch (Exception e) {
                call.reject("download failed: " + e.getMessage());
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    @PluginMethod
    public void canInstall(PluginCall call) {
        JSObject r = new JSObject();
        r.put("allowed", getContext().getPackageManager().canRequestPackageInstalls());
        call.resolve(r);
    }

    @PluginMethod
    public void openInstallSettings(PluginCall call) {
        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getContext().getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }

    @PluginMethod
    public void install(PluginCall call) {
        String path = call.getString("path");
        if (path == null) { call.reject("no path"); return; }
        File f = new File(path);
        if (!f.exists()) { call.reject("file missing"); return; }
        Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }
}
