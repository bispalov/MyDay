package io.github.bispalov.myday;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Коли сигналити наступного разу. Лише обчислення, без Android — перевіряється тестом PlanTest.
 * План (розклад, повтори, тексти) і відмітки надсилає застосунок (nativePlan і sync в index.html).
 * kind: slot — час прийняти; ask — після останнього повтору відмітки немає; fill — наповнити таблетницю; test — проба.
 */
final class Plan {
    static final long MIN = 60000L;

    static final class Hit {
        long at;
        String kind, date = "", id = "", title = "", body = "";
    }

    static String key(Calendar c) {
        return String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private static Calendar time(Calendar day, String tm) {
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
        int rep = Math.max(1, plan.optInt("rep", 3)), gap = Math.max(1, plan.optInt("gap", 10)), ask = plan.optInt("ask", 30);
        JSONArray slots = plan.optJSONArray("slots");
        JSONObject fill = plan.optJSONObject("fill");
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
                long z = snooze.optLong(k, 0);
                if (z > after) best = min(best, hit(z, "slot", date, id, title, text));
                for (int r = 0; r < rep; r++) {
                    long at = t + r * gap * MIN + (r > 0 ? (i + 1) * 3000L : 0);   // зсув: сигнали різних прийомів не збігаються й не губляться
                    if (at > after && at >= z) { best = min(best, hit(at, "slot", date, id, title, text)); break; }
                }
                long a = Math.max(t + ask * MIN, z > 0 ? z + gap * MIN : 0) + 30000L + i * 3000L;
                if (a > after) best = min(best, hit(a, "ask", date, id, s.optString("at"), s.optString("ab")));
            }
            if (fill != null && fill.optInt("day", -1) == dow) {
                long t = time(day, fill.optString("tm", "18:00")).getTimeInMillis() + MIN - 5000L;
                if (t > after) best = min(best, hit(t, "fill", date, "", fill.optString("t"), fill.optString("b")));
            }
            if (best != null && d >= 1) break;   // далі — лише пізніші дні
        }
        return best;
    }

    private static Hit min(Hit a, Hit b) { return a == null || b.at < a.at ? b : a; }

    private Plan() {}
}
