package io.github.bispalov.myday;

import static org.junit.Assert.*;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

public class PlanTest {
    @Before public void tz() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv")); }

    private static long at(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(y, m - 1, d, h, min, 0); return c.getTimeInMillis();
    }
    // ранок щодня о 8:00, день о 14:00 — лише вт, чт, сб
    private static JSONObject plan(int rep) throws Exception {
        return new JSONObject("{rep:" + rep + ",gap:10,ask:30,slots:["
            + "{id:'m',tm:'08:00',days:[1,1,1,1,1,1,1],t:'M',b:['a','b','c','d','e','f','g'],at:'AM'},"
            + "{id:'d',tm:'14:00',days:[0,0,1,0,1,0,1],t:'D',b:['a','b','c','d','e','f','g'],at:'AD'}]}");
    }
    private static void eq(Plan.Hit h, long at, String kind, String id) {
        assertNotNull(h); assertEquals(new java.util.Date(at), new java.util.Date(h.at / 60000 * 60000)); assertEquals(kind, h.kind); assertEquals(id, h.id);
    }
    private static final JSONArray NO = new JSONArray();
    private static final JSONObject NZ = new JSONObject();

    @Test public void repeatsThenAsks() throws Exception {
        long t = at(2026, 12, 31, 7, 0);   // четвер
        Plan.Hit h = Plan.next(plan(3), NO, NZ, t); eq(h, at(2026, 12, 31, 8, 0), "slot", "m"); assertEquals("e", h.body); assertEquals("2026-12-31", h.date);
        h = Plan.next(plan(3), NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 10), "slot", "m");
        h = Plan.next(plan(3), NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 20), "slot", "m");
        h = Plan.next(plan(3), NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 30), "ask", "m");
        h = Plan.next(plan(3), NO, NZ, h.at); eq(h, at(2026, 12, 31, 14, 0), "slot", "d");
    }
    @Test public void markedIsSilent() throws Exception {
        JSONArray done = new JSONArray("['2026-12-31|m','2026-12-31|d']");
        eq(Plan.next(plan(3), done, NZ, at(2026, 12, 31, 8, 5)), at(2027, 1, 1, 8, 0), "slot", "m");
        // п'ятниця: денного прийому немає
        eq(Plan.next(plan(1), new JSONArray("['2027-01-01|m']"), NZ, at(2027, 1, 1, 9, 0)), at(2027, 1, 2, 8, 0), "slot", "m");
    }
    @Test public void snoozeReplacesRepeats() throws Exception {
        JSONObject z = new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 8, 14));
        Plan.Hit h = Plan.next(plan(3), NO, z, at(2026, 12, 31, 8, 4)); eq(h, at(2026, 12, 31, 8, 14), "slot", "m");
        h = Plan.next(plan(1), NO, new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 8, 35)), at(2026, 12, 31, 8, 25)); eq(h, at(2026, 12, 31, 8, 35), "slot", "m");
        h = Plan.next(plan(1), NO, new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 8, 35)), h.at); eq(h, at(2026, 12, 31, 8, 45), "ask", "m");
    }
    @Test public void midnightAndSince() throws Exception {
        JSONObject p = new JSONObject("{rep:3,gap:10,ask:30,slots:[{id:'n',tm:'23:50',days:[0,0,0,0,1,0,0],b:[]}]}");
        Plan.Hit h = Plan.next(p, NO, NZ, at(2026, 12, 31, 23, 55)); eq(h, at(2027, 1, 1, 0, 0), "slot", "n"); assertEquals("2026-12-31", h.date);
        JSONObject q = plan(3); q.getJSONArray("slots").getJSONObject(0).put("since", at(2026, 12, 31, 8, 5));
        eq(Plan.next(q, NO, NZ, at(2026, 12, 31, 8, 5)), at(2026, 12, 31, 14, 0), "slot", "d");
    }
    @Test public void fillAndEmpty() throws Exception {
        JSONObject p = new JSONObject("{slots:[],fill:{day:0,tm:'18:00',t:'F',b:''}}");
        eq(Plan.next(p, NO, NZ, at(2026, 12, 31, 8, 0)), at(2027, 1, 3, 18, 0), "fill", "");
        assertNull(Plan.next(new JSONObject("{slots:[]}"), NO, NZ, at(2026, 12, 31, 8, 0)));
    }
    @Test public void daylightSaving() throws Exception {
        JSONArray done = new JSONArray("['2027-03-27|m','2027-03-27|d']");
        eq(Plan.next(plan(3), done, NZ, at(2027, 3, 27, 21, 0)), at(2027, 3, 28, 8, 0), "slot", "m");
    }
    @Test public void eventsAhead() throws Exception {
        JSONObject p = plan(3).put("evs", new JSONArray("[{id:'e1',tm:'12:00',al:60,date:'2026-12-31',days:[0,0,0,0,0,0,0],t:'V',b:'B'},{id:'e2',tm:'00:30',al:60,date:'',days:[0,0,0,0,0,1,0],t:'N',b:''},{id:'e3',tm:'09:00',al:60,date:'',days:[1,1,1,1,1,1,1]}]"));
        JSONArray m = new JSONArray("['2026-12-31|m','2026-12-31|d','2027-01-01|m']");
        Plan.Hit h = Plan.next(p, m, NZ, at(2026, 12, 31, 9, 0)); eq(h, at(2026, 12, 31, 11, 0), "ev", "e1"); assertEquals("B", h.body);
        h = Plan.next(p, m, NZ, h.at); eq(h, at(2026, 12, 31, 23, 30), "ev", "e2"); assertEquals("2027-01-01", h.date);
        eq(Plan.next(p, new JSONArray("['2026-12-31|m','2026-12-31|d','2026-12-31|e1']"), NZ, at(2026, 12, 31, 9, 0)), at(2026, 12, 31, 23, 30), "ev", "e2");
        eq(Plan.next(p, m, new JSONObject().put("2026-12-31|e1", at(2026, 12, 31, 11, 12)), at(2026, 12, 31, 11, 2)), at(2026, 12, 31, 11, 12), "ev", "e1");
        // справа о 8:00 разом із таблетками: спершу таблетки, справа не губиться
        h = Plan.next(p, NO, NZ, at(2026, 12, 31, 7, 0)); eq(h, at(2026, 12, 31, 8, 0), "slot", "m"); eq(Plan.next(p, NO, NZ, h.at), at(2026, 12, 31, 8, 0), "ev", "e3");
    }
    @Test public void measureOnTime() throws Exception {
        JSONObject p = plan(3).put("evs", new JSONArray("[{id:'msbp0800',tm:'08:00',al:0,date:'',days:[1,1,1,1,1,1,1],t:'P',b:'R'},{id:'msbp1930',tm:'19:30',al:0,date:'',days:[1,1,1,1,1,1,1],t:'P',b:'R'}]"));
        Plan.Hit h = Plan.next(p, NO, NZ, at(2026, 12, 31, 7, 0)); eq(h, at(2026, 12, 31, 8, 0), "slot", "m");
        h = Plan.next(p, NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 0), "ev", "msbp0800"); assertEquals("P", h.title);
        eq(Plan.next(p, new JSONArray("['2026-12-31|d','2026-12-31|m']"), NZ, h.at), at(2026, 12, 31, 19, 30), "ev", "msbp1930");
    }
    @Test public void noteOnce() throws Exception {
        JSONObject p = plan(3).put("evs", new JSONArray("[{id:'ntabc',tm:'18:00',al:0,date:'2026-12-31',days:[0,0,0,0,0,0,0],t:'N',b:'L'}]"));
        JSONArray m = new JSONArray("['2026-12-31|m','2026-12-31|d']");
        Plan.Hit h = Plan.next(p, m, NZ, at(2026, 12, 31, 15, 0)); eq(h, at(2026, 12, 31, 18, 0), "ev", "ntabc"); assertEquals("N", h.title);
        eq(Plan.next(p, m, NZ, h.at), at(2027, 1, 1, 8, 0), "slot", "m");   // «Не забути» сигналить один раз
    }
    @Test public void postponed() throws Exception {
        JSONObject z = new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 9, 0));   // з 8:00 на 9:00
        Plan.Hit h = Plan.next(plan(3), NO, z, at(2026, 12, 31, 8, 1)); eq(h, at(2026, 12, 31, 9, 0), "slot", "m");   // до 9:00 тиша
        h = Plan.next(plan(3), NO, z, h.at); eq(h, at(2026, 12, 31, 9, 10), "slot", "m");
        h = Plan.next(plan(3), NO, z, h.at); eq(h, at(2026, 12, 31, 9, 20), "ask", "m");
        h = Plan.next(plan(3), NO, z, h.at); eq(h, at(2026, 12, 31, 14, 0), "slot", "d");
        assertFalse(Plan.pillDue(plan(3), NO, z, at(2026, 12, 31, 8, 30)));   // вимірювання не чекає на відкладені таблетки
        assertTrue(Plan.pillDue(plan(3), NO, z, at(2026, 12, 31, 9, 5))); assertFalse(Plan.pillDue(plan(3), NO, z, at(2026, 12, 31, 9, 30)));
    }
    @Test public void pillDue() throws Exception {
        assertTrue(Plan.pillDue(plan(3), NO, NZ, at(2026, 12, 31, 8, 0))); assertTrue(Plan.pillDue(plan(3), NO, NZ, at(2026, 12, 31, 8, 29)));
        assertFalse(Plan.pillDue(plan(3), new JSONArray("['2026-12-31|m']"), NZ, at(2026, 12, 31, 8, 5))); assertFalse(Plan.pillDue(plan(3), NO, NZ, at(2026, 12, 31, 9, 0))); assertFalse(Plan.pillDue(plan(3), NO, NZ, at(2026, 12, 31, 7, 59)));
    }
    @Test public void goingForPills() throws Exception {
        // 8:07 «Іду по таблетки» до 8:12: повтор о 8:10 замінено, 8:20 лишається, перевірка — у свій час
        JSONObject p = plan(3).put("quiet", new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 8, 12)));
        Plan.Hit h = Plan.next(p, NO, NZ, at(2026, 12, 31, 8, 7)); eq(h, at(2026, 12, 31, 8, 12), "slot", "m"); assertFalse(h.soft); assertEquals("M", h.title);
        h = Plan.next(p, NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 20), "slot", "m");
        h = Plan.next(p, NO, NZ, h.at); eq(h, at(2026, 12, 31, 8, 30), "ask", "m");
        // повтор о 8:20 надто близько до 8:18: його немає
        p.put("quiet", new JSONObject().put("2026-12-31|m", at(2026, 12, 31, 8, 18)));
        eq(Plan.next(p, NO, NZ, at(2026, 12, 31, 8, 18)), at(2026, 12, 31, 8, 30), "ask", "m");
        assertTrue(Plan.pillDue(p, NO, NZ, at(2026, 12, 31, 8, 15)));
        eq(Plan.next(p, new JSONArray("['2026-12-31|m']"), NZ, at(2026, 12, 31, 8, 7)), at(2026, 12, 31, 14, 0), "slot", "d");
    }
    @Test public void measureStarted() throws Exception {
        long r = at(2026, 12, 31, 11, 7), e = at(2026, 12, 31, 20, 0);
        JSONObject p = new JSONObject("{evs:[{id:'msbp1100',tm:'11:00',al:0,days:[1,1,1,1,1,1,1],t:'P',b:'B'}]}");
        p.put("once", new JSONObject().put("2026-12-31|msbp1100", new JSONObject("{r:" + r + ",e:" + e + ",h:[{at:" + r + ",t:'N',b:''},{at:" + (r + 600000) + ",t:'W',b:''},{at:" + (r + 1200000) + ",t:'W',b:''}]}")));
        Plan.Hit h = Plan.next(p, NO, NZ, at(2026, 12, 31, 11, 2)); eq(h, r, "ev", "msbp1100"); assertTrue(h.soft); assertEquals("N", h.title);
        h = Plan.next(p, NO, NZ, h.at); eq(h, r + 600000, "ev", "msbp1100"); assertEquals("W", h.title);
        h = Plan.next(p, NO, NZ, h.at); eq(h, r + 1200000, "ev", "msbp1100");
        h = Plan.next(p, NO, NZ, h.at); eq(h, at(2027, 1, 1, 11, 0), "ev", "msbp1100"); assertFalse(h.soft);
        eq(Plan.next(p, new JSONArray("['2026-12-31|msbp1100']"), NZ, at(2026, 12, 31, 11, 2)), at(2027, 1, 1, 11, 0), "ev", "msbp1100");
    }
}
