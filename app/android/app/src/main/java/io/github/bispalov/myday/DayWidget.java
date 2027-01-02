package io.github.bispalov.myday;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Віджет головного екрана: день, година, невідмічені таблетки й вимірювання. Дотик до години відкриває «Годинник» телефона, до дати — «Календар» (set.wtp),
 * деінде — застосунок; відмітити звідси не можна (випадковий дотик).
 * Малюється з того самого плану, що й нагадування; оновлюється після кожної відмітки (Reminders.schedule) і в мить, коли вигляд має змінитися.
 */
public class DayWidget extends AppWidgetProvider {
    private static final String TICK = "io.github.bispalov.myday.WIDGET";

    @Override public void onReceive(Context c, Intent i) { if (TICK.equals(i.getAction())) update(c); else super.onReceive(c, i); }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { update(c); }
    @Override public void onDisabled(Context c) { update(c); }

    static int[] ids(Context c) {
        try { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, DayWidget.class)); } catch (Exception e) { return new int[0]; }
    }

    static void update(Context c) {
        try {
            int[] ids = ids(c);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 30, new Intent(c, DayWidget.class).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (ids.length == 0) { am.cancel(pi); return; }
            long now = System.currentTimeMillis();
            JSONObject plan = Reminders.plan(c);
            WidgetState v = WidgetState.of(plan, new JSONArray(Reminders.prefs(c).getString("done", "[]")), new JSONObject(Reminders.prefs(c).getString("snooze", "{}")), now);
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            JSONObject w = plan.optJSONObject("w");
            boolean sys = w != null && w.optInt("tp", 0) == 1;
            PendingIntent[] tap = { system(c, 40, sys ? new Intent(AlarmClock.ACTION_SHOW_ALARMS) : null),
                system(c, 41, sys ? new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR) : null) };
            for (int id : ids) m.updateAppWidget(id, view(c, w, v, now, m.getAppWidgetOptions(id), tap));
            if (v.change == Long.MAX_VALUE) { am.cancel(pi); return; }
            // без пробудження телефона: на погаслому екрані віджета не видно
            try { if (Reminders.exact(c)) { am.setExact(AlarmManager.RTC, v.change + 500, pi); return; } } catch (SecurityException ignored) { }
            am.set(AlarmManager.RTC, v.change + 500, pi);
        } catch (Exception e) {
            android.util.Log.w("DayWidget", e);   // віджет не має заважати нагадуванням
        }
    }

    private static PendingIntent open(Context c, int rc, WidgetState.Row r) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (r != null) i.putExtra("md_open", true).putExtra("kind", r.kind).putExtra("date", r.date).putExtra("id", r.id);
        return PendingIntent.getActivity(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Застосунок телефона, що вміє what: відкриваємо його як із значка. Є кілька — системний; немає жодного — «Мій день». */
    private static PendingIntent system(Context c, int rc, Intent what) {
        Intent go = null;
        boolean sys = false;
        if (what != null) for (ResolveInfo r : c.getPackageManager().queryIntentActivities(what, 0)) {
            boolean own = (r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (go != null && (sys || !own)) continue;
            Intent i = c.getPackageManager().getLaunchIntentForPackage(r.activityInfo.packageName);
            if (i != null) { go = i; sys = own; }
        }
        if (go == null) return open(c, 31, null);
        return PendingIntent.getActivity(c, rc, go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static float rows(WidgetState st, int n, float z) {
        float s = 0;
        for (int i = 0; i < n; i++) s += (st.rows.get(i).ask ? 64 : 45) * z;
        return s;
    }

    private static void text(RemoteViews v, int id, CharSequence s, float dp, int color) {
        v.setTextViewText(id, s);
        look(v, id, dp, color);
    }

    private static void look(RemoteViews v, int id, float dp, int color) {
        v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp);
        v.setTextColor(id, color);
        v.setViewVisibility(id, View.VISIBLE);
    }

    /** Рядок цифр без порожнього місця зверху й знизу: інакше велика година з’їдає рядок віджета. */
    private static void clock(Context c, RemoteViews v, int id, float dp, int color) {
        look(v, id, dp, color);
        float px = dp * c.getResources().getDisplayMetrics().density, cut = (WidgetState.LINE - WidgetState.TRIM) / 2;
        v.setViewPadding(id, 0, -Math.round(px * cut), 0, -Math.round(px * cut));
    }

    private static void day(RemoteViews v, boolean own, int id, int clock, String s, float dp, int color) {
        if (own) text(v, id, s, dp, color); else look(v, clock, dp, color);
    }

    private static void date(RemoteViews v, boolean own, boolean en, int id, int clock, String s, float dp, int color) {
        if (own) { text(v, id, s, dp, color); return; }
        String fm = en ? "MMMM d" : "d MMMM";
        v.setCharSequence(clock, "setFormat12Hour", fm);
        v.setCharSequence(clock, "setFormat24Hour", fm);
        look(v, clock, dp, color);
    }

    private static final int[] HEIGHTS = { 60, 92, 124, 138, 160, 182, 205, 228, 250, 275, 300, 340, 385, 430 };

    private static RemoteViews view(Context c, JSONObject w, WidgetState st, long now, Bundle o, PendingIntent[] tap) {
        boolean side = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int wid = o == null ? 0 : o.getInt(side ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        if (wid <= 0) wid = 250;
        if (Build.VERSION.SDK_INT >= 31) {   // готуємо вигляд для різних висот, головний екран сам бере той, що вміщується
            Map<SizeF, RemoteViews> all = new HashMap<>();
            for (int x : HEIGHTS) all.put(new SizeF(100, x), draw(c, w, st, now, x, wid, tap));
            return new RemoteViews(all);
        }
        String land = side ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT;
        int hgt = o == null ? 0 : o.getInt(land, 0);
        return draw(c, w, st, now, hgt > 0 ? hgt : 130, wid, tap);
    }

    private static RemoteViews draw(Context c, JSONObject w, WidgetState st, long now, int hgt, int wid, PendingIntent[] tap) {
        Configuration cf = c.getResources().getConfiguration();
        String th = w == null ? "dark" : w.optString("th", "dark");
        boolean light = "light".equals(th) || "auto".equals(th) && (cf.uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        // Прозорість, %. Від 60 — завжди світлі літери з темною тінню, як підписи значків: їх видно на будь-яких шпалерах
        int bg = w == null ? 0 : Math.max(0, Math.min(100, w.optInt("bg", 0)));
        boolean clear = bg >= 60;
        light = light && !clear;
        int ink = light ? 0xFF0B0F13 : 0xFFEEF2F5, mute = light ? 0xFF2E3439 : 0xFFA8B3BF, hi = light ? 0xFF4A3000 : 0xFFFFE27A, ok = light ? 0xFF06401F : 0xFF9BE7BC;
        if (bg > 0) { mute = light ? 0xFF232B32 : 0xFFDCE3E9; if (light) { hi = 0xFF432B00; ok = 0xFF053A1C; } }   // крізь тло видно шпалери: текст контрастніший
        int row = clear ? R.layout.widget_row_clear : R.layout.widget_row;
        RemoteViews v = new RemoteViews(c.getPackageName(), clear ? R.layout.widget_clear : R.layout.widget);
        v.setImageViewResource(R.id.w_bg, light ? R.drawable.widget_light : R.drawable.widget_dark);
        v.setInt(R.id.w_bg, "setImageAlpha", 255 * (100 - bg) / 100);
        v.setOnClickPendingIntent(R.id.w_root, open(c, 31, null));
        // завжди задаємо явно: головний екран перевикористовує старий вигляд разом із його дотиками
        v.setOnClickPendingIntent(R.id.w_time, tap[0]);
        v.setOnClickPendingIntent(R.id.b_time, tap[0]);
        v.setOnClickPendingIntent(R.id.w_dbox, tap[1]);
        v.setOnClickPendingIntent(R.id.b_dbox, tap[1]);
        v.removeAllViews(R.id.w_list);
        // Розміри в dp, помножені на шрифт телефона (не більше 1,3): так відомо, скільки рядків уміститься
        float z = Math.max(1f, Math.min(1.3f, cf.fontScale));
        boolean tall = hgt >= 124 * z;

        // День тижня й дату веде сам Android (TextClock), якщо мова збігається: вони правильні, навіть коли застосунок зупинено
        boolean own = w != null && !Locale.getDefault().getLanguage().equals(w.optString("lang"));
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(now);
        JSONArray mo = w == null ? null : w.optJSONArray("mo");
        String mon = mo == null ? "" : mo.optString(t.get(Calendar.MONTH));
        int d = t.get(Calendar.DAY_OF_MONTH);
        boolean en = w != null && "en".equals(w.optString("lang"));
        int[] hide = { R.id.w_day, R.id.w_dayc, R.id.w_date, R.id.w_datec, R.id.b_day, R.id.b_dayc, R.id.b_date, R.id.b_datec };
        for (int x : hide) v.setViewVisibility(x, View.GONE);
        int all1 = st.rows.size(), n = Math.min(all1, 6), len = WidgetState.longest(w);
        float foot = 22 * z, left, most = 0;
        String wd = w == null ? "" : WidgetState.day(w, t), dt = en ? mon + " " + d : d + " " + mon;
        // Вигляд вибирають у застосунку (set.wv). Розміри — WidgetState.side і big
        float[] b = null;
        // Час трохи (до п’ятої частини) поступається місцем, якщо так уміститься ще один рядок; перший рядок — завжди
        for (int k = 1; w != null && "big".equals(w.optString("v")) && k <= Math.max(1, n); k++) {
            float[] q = WidgetState.big(wid, hgt, len, Math.max(8, dt.length()), z, n == 0 ? 28 * z : rows(st, k, z) + (k < all1 ? foot : 0));
            if (k == 1) { b = q; most = q == null ? 0 : q[1]; } else if (q != null && q[1] >= most * 0.8f) b = q;
        }
        v.setViewVisibility(R.id.w_big, b != null ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.w_head, b != null ? View.GONE : View.VISIBLE);
        if (b != null) {
            clock(c, v, R.id.b_time, b[1], ink);
            day(v, own, R.id.b_day, R.id.b_dayc, wd, b[0], ink);
            date(v, own, en, R.id.b_date, R.id.b_datec, dt, b[0], mute);
            left = hgt - 22 - b[2];
        } else if (tall) {
            // є зайва висота, а всі рядки вже вміщуються — заголовок росте разом із шириною
            float more = (hgt - 22 - 48 * z - (n > 0 ? rows(st, n, z) : 28 * z) - foot) / 2.05f;
            float[] a = WidgetState.side(wid, len, z, 22 * z + Math.max(0, Math.min(10 * z, more)));
            day(v, own, R.id.w_day, R.id.w_dayc, wd, a[0], ink);
            date(v, own, en, R.id.w_date, R.id.w_datec, dt, a[1], mute);
            clock(c, v, R.id.w_time, a[2], ink);
            left = hgt - 22 - a[3];
        } else {   // низький віджет: лише день тижня й година в один рядок
            float time = 26 * z;
            day(v, own, R.id.w_day, R.id.w_dayc, wd, Math.max(14, Math.min(22 * z, (wid - 36 - time * WidgetState.CLOCK) / (len * WidgetState.UP))), ink);
            look(v, R.id.w_time, time, ink);
            v.setViewPadding(R.id.w_time, 0, 0, 0, 0);
            left = hgt - 22 - 29 * z;
        }

        while (n > 1 && rows(st, n, z) + (n < all1 ? foot : 0) > left) n--;
        // «Немає відмітки. Перевірте таблетницю» — два рядки; зовсім немає місця — лише друге, важливіше речення
        boolean full = rows(st, n, z) <= left;
        for (int i = 0; i < n; i++) {
            WidgetState.Row r = st.rows.get(i);
            RemoteViews x = new RemoteViews(c.getPackageName(), row);
            text(x, R.id.w_icon, Build.VERSION.SDK_INT < 29 && "🩸".equals(r.icon) ? "💧" : r.icon, 20 * z, ink);
            text(x, R.id.w_title, r.title, 17 * z, ink);
            text(x, R.id.w_sub, full || !r.ask ? r.sub : r.sub.substring(r.sub.indexOf(". ") < 0 ? 0 : r.sub.indexOf(". ") + 2), 15 * z, hi);
            x.setOnClickPendingIntent(R.id.w_row, open(c, 32 + i, r));
            v.addView(R.id.w_list, x);
        }
        if (n > 0) left -= rows(st, n, z);
        else {
            RemoteViews x = new RemoteViews(c.getPackageName(), row);
            x.setViewVisibility(R.id.w_icon, View.GONE);
            x.setViewVisibility(R.id.w_sub, View.GONE);
            text(x, R.id.w_title, w == null ? c.getString(R.string.w_open) : w.optString("none"), 17 * z, w == null ? hi : ok);
            v.addView(R.id.w_list, x);
            left -= 28 * z;
        }
        String f = n < all1 ? w.optString("more") + " " + (all1 - n) : st.next.isEmpty() ? "" : w.optString("next") + " " + st.next;
        if (f.isEmpty() || n == all1 && n > 0 && left < foot) v.setViewVisibility(R.id.w_next, View.GONE); else text(v, R.id.w_next, f, 15 * z, mute);
        return v;
    }
}
