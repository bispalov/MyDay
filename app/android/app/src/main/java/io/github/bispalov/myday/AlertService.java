package io.github.bispalov.myday;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import java.io.File;
import java.util.Locale;
import org.json.JSONObject;

/**
 * Сигнал нагадування: сповіщення, що відкриває екран, і до шести кіл «мелодія → голос», щоразу гучніше; вібрація і спалах — за вибором.
 * Зупиняється дотиком до екрана застосунку або кнопкою в сповіщенні. Саме сповіщення лишається, доки не зроблено відмітку.
 */
public class AlertService extends Service {
    static final int ID = 7, ID_EV = 8;
    private static final String CH = "md_remind", CH_LOUD = "md_remind_sound", STOP = "stop";
    private static final int ROUNDS = 6;
    private static final AudioAttributes ALARM = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private TextToSpeech tts;
    private boolean ttsOk, torch, pill, soft;
    private String torchId, say = "";
    private JSONObject al = new JSONObject();
    private PowerManager.WakeLock wl;
    private int run;

    static void start(Context c, Intent from) {
        if ("ev".equals(from.getStringExtra("kind")) && Reminders.pillDue(c)) {
            // Таблетки важливіші: справа — окремим сповіщенням, екран і сигнал таблеток лишаються
            manager(c).notify(ID_EV, build(c, from.getExtras(), CH_LOUD));
            return;
        }
        Intent s = new Intent(c, AlertService.class).putExtras(from);
        try {
            c.startForegroundService(s);
        } catch (Exception e) {
            // Систему не вмовили запустити службу — хоча б звичайне сповіщення зі звуком
            manager(c).notify(ID, build(c, from.getExtras(), CH_LOUD));
        }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, AlertService.class));
        manager(c).cancel(ID);
        manager(c).cancel(ID_EV);
    }

    private static NotificationManager manager(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    static void channels(Context c) {
        String name = Reminders.plan(c).optString("ch", c.getString(R.string.app_name));
        NotificationChannel q = new NotificationChannel(CH, name, NotificationManager.IMPORTANCE_HIGH);
        q.setSound(null, null);          // звук і вібрацію веде служба
        q.enableVibration(false);
        q.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        NotificationChannel s = new NotificationChannel(CH_LOUD, name + " 2", NotificationManager.IMPORTANCE_HIGH);
        s.setSound(chime(c), ALARM);
        s.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager(c).createNotificationChannel(q);
        manager(c).createNotificationChannel(s);
    }

    static boolean channelOn(Context c) {
        NotificationChannel q = manager(c).getNotificationChannel(CH);
        return q == null || q.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private static Uri chime(Context c) { return Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + c.getPackageName() + "/" + R.raw.chime); }

    private static Notification build(Context c, Bundle b, String ch) {
        channels(c);
        boolean ev = "ev".equals(b.getString("kind")), second = ev && CH_LOUD.equals(ch) && Reminders.pillDue(c);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtras(b).putExtra("md_alarm", true);
        PendingIntent pi = PendingIntent.getActivity(c, ev ? 6 : 4, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent mute = PendingIntent.getService(c, 5, new Intent(c, AlertService.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String body = b.getString("body", "");
        NotificationCompat.Builder n = new NotificationCompat.Builder(c, ch).setSmallIcon(R.drawable.ic_stat).setColor(0xFFF2B705)
            .setContentTitle(b.getString("title", "")).setContentText(body).setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi).setAutoCancel(true)
            .addAction(0, "🔕 " + Reminders.plan(c).optString("mute", "OK"), mute)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE);
        if (!second) n.setFullScreenIntent(pi, true);
        return n.build();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (i == null || STOP.equals(i.getAction()) || i.getExtras() == null) { finish(); return START_NOT_STICKY; }
        silence();
        Notification n = build(this, i.getExtras(), CH);
        try {
            ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } catch (Exception e) {
            manager(this).notify(ID, build(this, i.getExtras(), CH_LOUD));
            stopSelf();
            return START_NOT_STICKY;
        }
        if (wl == null) {
            wl = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "myday:alert");
            wl.setReferenceCounted(false);
        }
        wl.acquire(3 * 60000L);
        JSONObject plan = Reminders.plan(this), a = plan.optJSONObject("al");
        al = a == null ? new JSONObject() : a;
        say = i.getStringExtra("title") + ". " + i.getStringExtra("body");
        // голос близького записано про таблетки: для справ, вимірювань і «Не забути» — голос телефона
        pill = !"ev".equals(i.getStringExtra("kind"));
        soft = i.getBooleanExtra("soft", false);   // людина вже почала вимірювання: один м’який сигнал без спалаху
        final int r = ++run;
        if (spoken() && tts == null) {
            tts = new TextToSpeech(this, s -> {
                if (s != TextToSpeech.SUCCESS || tts == null) return;
                tts.setAudioAttributes(ALARM);
                tts.setSpeechRate(0.9f);
                ttsOk = tts.setLanguage(Locale.forLanguageTag(plan.optString("lang", "uk-UA"))) >= TextToSpeech.LANG_AVAILABLE;
            });
        }
        // служба вже на передньому плані — невелика пауза, щоб екран і голос устигли прокинутися
        h.postDelayed(() -> round(r, 0), 700);
        return START_NOT_STICKY;
    }

    private boolean on(String k) { return al.optInt(k) == 1; }

    private boolean spoken() { return on("voice") || on("own") && !pill; }

    private void round(final int r, final int n) {
        if (r != run) return;
        if (n >= (soft ? 1 : ROUNDS)) { finish(); return; }
        if (on("vib")) {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(new long[] { 0, 600, 400, 600, 400, 600 }, -1), ALARM);
        }
        if (on("light") && !soft) for (int k = 0; k < 6; k++) { final boolean lit = k % 2 == 0; h.postDelayed(() -> { if (r == run) torch(lit); }, k * 700L); }
        final Runnable next = () -> h.postDelayed(() -> round(r, n + 1), 2500);
        final float vol = soft ? 0.4f : Math.min(1f, 0.25f + n * 0.2f);
        final Runnable voice = () -> {
            if (r != run) return;
            File own = new File(getFilesDir(), "voice.webm");
            if (on("own") && pill && own.exists()) play(r, Uri.fromFile(own), 1f, next);
            else if (spoken() && ttsOk) speak(r, next);
            else next.run();
        };
        if (on("mel")) play(r, chime(this), vol, voice);
        else h.postDelayed(voice, on("voice") || on("own") ? 0 : 4500);
    }

    private void play(final int r, Uri u, float vol, final Runnable then) {
        try {
            if (mp != null) mp.release();
            mp = new MediaPlayer();
            mp.setAudioAttributes(ALARM);
            mp.setDataSource(this, u);
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(x -> { if (r == run) then.run(); });
            mp.setOnErrorListener((x, a, b) -> { if (r == run) then.run(); return true; });
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            h.postDelayed(then, 1500);
        }
    }

    private void speak(final int r, final Runnable then) {
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String s) {}
            @Override public void onDone(String s) { h.post(() -> { if (r == run) then.run(); }); }
            @Override public void onError(String s) { onDone(s); }
        });
        if (tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "md" + r) != TextToSpeech.SUCCESS) then.run();
    }

    private void torch(boolean lit) {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (torchId == null) for (String id : cm.getCameraIdList())
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { torchId = id; break; }
            if (torchId != null) { cm.setTorchMode(torchId, lit); torch = lit; }
        } catch (Exception ignored) { }
    }

    private void silence() {
        run++;
        h.removeCallbacksAndMessages(null);
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        if (tts != null) tts.stop();
        if (torch) torch(false);
        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (v != null) v.cancel();
    }

    /** Звук скінчився; сповіщення лишається на екрані. */
    private void finish() {
        silence();
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        silence();
        if (tts != null) { tts.shutdown(); tts = null; }
        if (wl != null && wl.isHeld()) wl.release();
        super.onDestroy();
    }
}
