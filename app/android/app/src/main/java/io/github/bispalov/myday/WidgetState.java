package io.github.bispalov.myday;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Що показати на віджеті зараз. Лише обчислення, без Android — перевіряється тестом WidgetTest.
 * Правила ті самі, що й у st() та msDue() в index.html: у свій час — «пора», далі без відмітки — «перевірте таблетницю», а не «випийте».
 */
final class WidgetState {
    static final long MEASURE = 120 * Plan.MIN;   // як msWin в index.html

    static final class Row {
        String kind, date, id, icon, title, sub;
        boolean ask;
    }

    final List<Row> rows = new ArrayList<>();
    String next = "";
    /** Коли вигляд зміниться сам: почався або минув час, настала нова доба. */
    long change = Long.MAX_VALUE;

    private static Calendar day(long now, int d) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.add(Calendar.DAY_OF_MONTH, d);
        return c;
    }

    private static boolean on(JSONObject o, Calendar day) {
        JSONArray a = o.optJSONArray("days");
        return a != null && a.optInt(day.get(Calendar.DAY_OF_WEEK) - 1) != 0;
    }

    private static Set<String> set(JSONArray a) {
        Set<String> r = new HashSet<>();
        for (int i = 0; a != null && i < a.length(); i++) r.add(a.optString(i));
        return r;
    }

    static String hm(String tm) { return tm.startsWith("0") ? tm.substring(1) : tm; }

    private void at(long t, long now) { if (t > now && t < change) change = t; }

    private static Row row(String kind, String date, String id, String icon, String title, String sub, boolean ask) {
        Row r = new Row();
        r.kind = kind; r.date = date; r.id = id; r.icon = icon; r.title = title; r.sub = sub; r.ask = ask;
        return r;
    }

    static WidgetState of(JSONObject plan, JSONArray done, JSONObject snooze, long now) {
        WidgetState v = new WidgetState();
        JSONObject w = plan.optJSONObject("w");
        if (w == null) return v;
        Set<String> marked = set(done), open = set(w.optJSONArray("left"));
        JSONArray slots = plan.optJSONArray("slots"), evs = plan.optJSONArray("evs");
        JSONObject once = plan.optJSONObject("once");
        long askTo = w.optLong("askTo", 0), nextAt = Long.MAX_VALUE;
        List<Row> ms = new ArrayList<>();
        for (int d = -1; d <= 7; d++) {
            Calendar day = day(now, d);
            String date = Plan.key(day), when = d == 1 ? w.optString("tom") + ", " : d > 1 ? day(w, day) + ", " : "";
            for (int i = 0; slots != null && i < slots.length(); i++) {
                JSONObject s = slots.optJSONObject(i);
                if (s == null || !on(s, day)) continue;
                String id = s.optString("id"), k = date + "|" + id, tm = s.optString("tm", "08:00"), t = hm(tm) + " " + w.optString("pill");
                long a = Plan.time(day, tm).getTimeInMillis();
                if (a < s.optLong("s0", 0)) continue;
                long z = snooze.optLong(k, 0), end = Plan.end(plan, a, z);
                v.at(a, now); v.at(z, now); v.at(end, now);
                if (open.contains(k)) { if (d == 0) v.rows.add(row("slot", date, id, "💊", t, w.optString("open"), true)); continue; }
                if (marked.contains(k)) continue;
                if (a > now) { if (d >= 0 && a < nextAt) { nextAt = a; v.next = when + t; } }
                else if (now < end && a > askTo) v.rows.add(row("slot", date, id, "💊", t, z > now ? until(w, "post", z) : w.optString("due"), false));
                else if (d == 0) v.rows.add(row("slot", date, id, "💊", t, w.optString("ask"), true));
            }
            for (int i = 0; evs != null && i < evs.length(); i++) {
                JSONObject e = evs.optJSONObject(i);
                if (e == null || e.optString("ic").isEmpty() || !on(e, day)) continue;   // ic є лише у вимірювань
                String id = e.optString("id"), tm = e.optString("tm", "08:00"), t = hm(tm) + " " + e.optString("n");
                long a = Plan.time(day, tm).getTimeInMillis();
                if (a < e.optLong("s0", 0)) continue;
                long z = snooze.optLong(date + "|" + id, 0), end = Math.max(a + MEASURE, z > 0 ? z + 30 * Plan.MIN : 0);   // як msEnd в index.html
                JSONObject o = once == null ? null : once.optJSONObject(date + "|" + id);   // почате: відпочинок, далі чекає запису
                long rest = o == null ? 0 : o.optLong("r");
                if (o != null) end = Math.max(end, o.optLong("e"));
                v.at(rest, now);
                v.at(a, now); v.at(z, now); v.at(end, now);
                if (marked.contains(date + "|" + id)) continue;
                if (a > now) { if (d >= 0 && a < nextAt) { nextAt = a; v.next = when + t; } }
                else if (now < end) ms.add(row("ev", date, id, e.optString("ic"), t, z > now ? until(w, "post", z) : rest > now ? until(w, "rs", rest) : w.optString(o != null ? "wr" : "ms"), false));
            }
            if (d == 1) { Calendar m = (Calendar) day.clone(); m.set(Calendar.HOUR_OF_DAY, 0); m.set(Calendar.MINUTE, 0); m.set(Calendar.SECOND, 0); m.set(Calendar.MILLISECOND, 0); v.at(m.getTimeInMillis(), now); }
        }
        java.util.Comparator<Row> c = (x, y) -> (x.date + time(x.title)).compareTo(y.date + time(y.title));
        v.rows.sort(c);
        ms.sort(c);
        v.rows.addAll(ms);   // таблетки завжди перші
        return v;
    }

    private static String until(JSONObject w, String k, long z) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(z);
        return w.optString(k) + " " + String.format(java.util.Locale.ROOT, "%d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static String time(String title) { return title.charAt(1) == ':' ? "0" + title : title; }

    static String day(JSONObject w, Calendar c) {
        JSONArray a = w.optJSONArray("wd");
        return a == null ? "" : a.optString(c.get(Calendar.DAY_OF_WEEK) - 1);
    }
}
