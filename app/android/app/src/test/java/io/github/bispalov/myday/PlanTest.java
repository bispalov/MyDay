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
}
