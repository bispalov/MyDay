package io.github.bispalov.myday;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Коли сигналити наступного разу. Лише обчислення, без Android — перевіряється тестом PlanTest.
 * План (розклад, повтори, тексти) і відмітки надсилає застосунок (nativePlan і sync в index.html).
 * quiet — пішли по таблетки: до цієї миті тихо, потім звичайне нагадування. once — почате вимірювання: замість звичайного сигналу лише ці, тихі.
 * kind: slot — час прийняти; ev — скоро справа (evs: al — за скільки хвилин); ask — після останнього повтору відмітки немає; fill — наповнити таблетницю; test — проба.
 */
final class Plan {
    static final long MIN = 60000L;

    static final class Hit {
        long at;
        String kind, date = "", id = "", title = "", body = "";
        /** Один тихий сигнал замість шести кіл. */
        boolean soft;
    }

    static String key(Calendar c) {
        return String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static Calendar time(Calendar day, String tm) {
        Calendar c = (Calendar) day.clone();
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(tm.substring(0, 2)));
        c.set(Calendar.MINUTE, Integer.parseInt(tm.substring(3, 5)));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static Hit hit(long at, String kind, String date, String id, String title, String body) {
        Hit h = new Hit();
        h.at = at; h.kind = kind; h.date = date; h.id = id; h.title = title; h.body = body;
        return h;
    }

    /** Найближчий сигнал пізніше за after; null — нічого не заплановано. */
    static Hit next(JSONObject plan, JSONArray done, JSONObject snooze, long after) {
        Hit best = null;
        Set<String> marked = new HashSet<>();
        for (int i = 0; i < done.length(); i++) marked.add(done.optString(i));
        int rep = Math.max(1, plan.optInt("rep", 3)), gap = Math.max(1, plan.optInt("gap", 10));
        JSONArray slots = plan.optJSONArray("slots");
        JSONObject fill = plan.optJSONObject("fill"), quiet = plan.optJSONObject("quiet"), once = plan.optJSONObject("once");
        for (int d = -1; d <= 8; d++) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(after);
            day.set(Calendar.HOUR_OF_DAY, 12);
            day.add(Calendar.DAY_OF_MONTH, d);
            String date = key(day);
            int dow = day.get(Calendar.DAY_OF_WEEK) - 1;   // 0 — неділя, як у JavaScript
            for (int i = 0; slots != null && i < slots.length(); i++) {
                JSONObject s = slots.optJSONObject(i);
                if (s == null) continue;
                JSONArray days = s.optJSONArray("days"), body = s.optJSONArray("b");
                String id = s.optString("id"), k = date + "|" + id;
                if (days == null || days.optInt(dow) == 0 || marked.contains(k)) continue;
                long t = time(day, s.optString("tm", "08:00")).getTimeInMillis();
                if (t < s.optLong("since", 0)) continue;
                String title = s.optString("t"), text = body == null ? "" : body.optString(dow);
                long z = snooze.optLong(k, 0), g = quiet == null ? 0 : quiet.optLong(k, 0);
                if (g > after) best = min(best, hit(g, "slot", date, id, title, text));
                // відкладено: свої сигнали в новий час — z і ще один через gap; звичайних повторів уже немає
                for (int r = 0; r < (z > 0 ? Math.min(rep, 2) : rep); r++) {
                    long at = (z > 0 ? z : t) + r * gap * MIN + (r > 0 ? (i + 1) * 3000L : 0);   // зсув: сигнали різних прийомів не збігаються й не губляться
                    if (g > 0 && at < g + 5 * MIN) continue;   // ці повтори замінив один сигнал у g
                    if (at > after) { best = min(best, hit(at, "slot", date, id, title, text)); break; }
                }
                long a = end(plan, t, z) + 30000L + i * 3000L;
                if (a > after) best = min(best, hit(a, "ask", date, id, s.optString("at"), s.optString("ab")));
            }
            JSONArray evs = plan.optJSONArray("evs");
            for (int i = 0; evs != null && i < evs.length(); i++) {
                JSONObject e = evs.optJSONObject(i);
                if (e == null) continue;
                String id = e.optString("id"), k = date + "|" + id, only = e.optString("date");
                JSONArray days = e.optJSONArray("days");
                if (marked.contains(k) || (only.isEmpty() ? days == null || days.optInt(dow) == 0 : !only.equals(date))) continue;
                JSONObject o = once == null ? null : once.optJSONObject(k);
                if (o != null) {
                    JSONArray hs = o.optJSONArray("h");
                    for (int j = 0; hs != null && j < hs.length(); j++) {
                        JSONObject x = hs.optJSONObject(j);
                        if (x == null || x.optLong("at") <= after || x.optLong("at") >= o.optLong("e")) continue;
                        Hit y = hit(x.optLong("at"), "ev", date, id, x.optString("t"), x.optString("b"));
                        y.soft = true;
                        best = min(best, y);
                    }
                    continue;
                }
                long z = snooze.optLong(k, 0);
                // зсув не кратний зсувам прийомів: сигнали не збігаються
                long at = z > 0 ? z : time(day, e.optString("tm", "12:00")).getTimeInMillis() - e.optInt("al") * MIN + 10050L + i % 100 * 100L;
                if (at > after) best = min(best, hit(at, "ev", date, id, e.optString("t"), e.optString("b")));
            }
            if (fill != null && fill.optInt("day", -1) == dow) {
                long t = time(day, fill.optString("tm", "18:00")).getTimeInMillis() + MIN - 5000L;
                if (t > after) best = min(best, hit(t, "fill", date, "", fill.optString("t"), fill.optString("b")));
            }
            if (best != null && d >= 1) break;   // далі — лише пізніші дні
        }
        return best;
    }

    /** До якої миті ще «пора», а не «немає відмітки»: як dueEnd() в index.html. z — до якого часу відкладено (0 — ні). */
    static long end(JSONObject plan, long t, long z) {
        int rep = Math.max(1, plan.optInt("rep", 3)), gap = Math.max(1, plan.optInt("gap", 10));
        return Math.max(t + plan.optInt("ask", 30) * MIN, z > 0 ? z + Math.min(rep, 2) * gap * MIN : 0);
    }

    /** Відкладений прийом до свого нового часу іншим сигналам не заважає. Чи триває зараз час невідміченого прийому: тоді сигнал справи не має перекривати нагадування про таблетки. */
    static boolean pillDue(JSONObject plan, JSONArray done, JSONObject snooze, long now) {
        Set<String> marked = new HashSet<>();
        for (int i = 0; i < done.length(); i++) marked.add(done.optString(i));
        JSONArray slots = plan.optJSONArray("slots");
        for (int d = -1; d <= 0; d++) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(now);
            day.set(Calendar.HOUR_OF_DAY, 12);
            day.add(Calendar.DAY_OF_MONTH, d);
            for (int i = 0; slots != null && i < slots.length(); i++) {
                JSONObject s = slots.optJSONObject(i);
                JSONArray days = s == null ? null : s.optJSONArray("days");
                if (days == null || days.optInt(day.get(Calendar.DAY_OF_WEEK) - 1) == 0 || marked.contains(key(day) + "|" + s.optString("id"))) continue;
                long t = time(day, s.optString("tm", "08:00")).getTimeInMillis();
                long z = snooze.optLong(key(day) + "|" + s.optString("id"), 0);
                if (t >= s.optLong("since", 0) && now >= t && now >= z && now < end(plan, t, z) + MIN) return true;
            }
        }
        return false;
    }

    private static Hit min(Hit a, Hit b) { return a == null || b.at < a.at ? b : a; }

    private Plan() {}
}
