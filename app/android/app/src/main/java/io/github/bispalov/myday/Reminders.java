package io.github.bispalov.myday;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Зберігає план і ставить у системний будильник рівно один — найближчий — сигнал. Після нього ставиться наступний. */
final class Reminders {
    private static final int RC_NEXT = 1, RC_EXTRA = 2;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("md_native", Context.MODE_PRIVATE); }

    static JSONObject plan(Context c) {
        try { return new JSONObject(prefs(c).getString("plan", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    private static Plan.Hit next(Context c, long after) {
        try {
            SharedPreferences p = prefs(c);
            return Plan.next(plan(c), new JSONArray(p.getString("done", "[]")), new JSONObject(p.getString("snooze", "{}")), after);
        } catch (Exception e) { return null; }
    }

    static boolean pillDue(Context c) {
        try { return Plan.pillDue(plan(c), new JSONArray(prefs(c).getString("done", "[]")), new JSONObject(prefs(c).getString("snooze", "{}")), System.currentTimeMillis()); } catch (Exception e) { return false; }
    }

    static void schedule(Context c) {
        Plan.Hit h = next(c, System.currentTimeMillis());
        if (h == null) manager(c).cancel(pending(c, RC_NEXT, new Plan.Hit())); else set(c, RC_NEXT, h);
        DayWidget.update(c);
    }

    /** Після ввімкнення телефона: якщо він був вимкнений у час прийому, за хвилину нагадати про останнє пропущене. */
    static void missed(Context c) {
        long now = System.currentTimeMillis();
        Plan.Hit last = null, h = next(c, now - 3 * 3600000L);
        for (int i = 0; i < 40 && h != null && h.at < now; i++) { last = h; h = next(c, h.at); }
        if (last != null) { last.at = now + 60000L; set(c, RC_EXTRA, last); }
    }

    static void test(Context c, long at) {
        Plan.Hit h = testHit(c);
        h.at = at;
        set(c, RC_EXTRA, h);
    }

    static Plan.Hit testHit(Context c) {
        Plan.Hit h = new Plan.Hit();
        JSONObject t = plan(c).optJSONObject("test");
        h.kind = "test";
        h.title = t == null ? "" : t.optString("t");
        h.body = t == null ? "" : t.optString("b");
        return h;
    }

    private static AlarmManager manager(Context c) { return (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); }

    static boolean exact(Context c) { return Build.VERSION.SDK_INT < 31 || manager(c).canScheduleExactAlarms(); }

    static Intent fill(Intent i, Plan.Hit h) {
        return i.putExtra("kind", h.kind).putExtra("date", h.date).putExtra("id", h.id).putExtra("title", h.title).putExtra("body", h.body).putExtra("soft", h.soft);
    }

    private static PendingIntent pending(Context c, int rc, Plan.Hit h) {
        return PendingIntent.getBroadcast(c, rc, fill(new Intent(c, AlarmReceiver.class).setAction("io.github.bispalov.myday.ALARM"), h),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void set(Context c, int rc, Plan.Hit h) {
        PendingIntent pi = pending(c, rc, h);
        AlarmManager am = manager(c);
        try {
            if (exact(c)) {
                // «Будильник»: найнадійніший вид — спрацьовує і в режимі сну телефона
                PendingIntent show = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(h.at, show), pi);
                return;
            }
        } catch (SecurityException ignored) { }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, h.at, pi);
    }

    private Reminders() {}
}
