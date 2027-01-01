package io.github.bispalov.myday;

import static org.junit.Assert.*;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

public class WidgetTest {
    @Before public void tz() { snooze = new JSONObject(); TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv")); }

    private static long at(int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(m == 1 ? 2027 : 2026, m - 1, d, h, min, 0); return c.getTimeInMillis();
    }
    private static JSONObject plan(String more) throws Exception {
        return new JSONObject("{ask:30,w:{pill:'P',tom:'tom',due:'DUE',ask:'ASK',ms:'MS',post:'TILL',open:'OPEN',wd:['Su','Mo','Tu','We','Th','Fr','Sa']" + more + "},slots:["
            + "{id:'e',tm:'20:00',days:[1,1,1,1,1,1,1],n:'Eve'},{id:'m',tm:'08:00',days:[1,1,1,1,1,1,1],n:'Morn'}],"
            + "evs:[{id:'msbp0730',tm:'07:30',al:0,days:[1,1,1,1,1,1,1],n:'BP',ic:'x'},{id:'doc',tm:'07:40',al:15,days:[1,1,1,1,1,1,1],t:'Doc'}]}");
    }
    private static JSONObject snooze = new JSONObject();
    private static String show(JSONObject p, String done, long now) throws Exception {
        StringBuilder b = new StringBuilder();
        WidgetState v = WidgetState.of(p, new JSONArray(done), snooze, now);
        for (WidgetState.Row r : v.rows) b.append(r.kind).append(' ').append(r.title).append(' ').append(r.sub).append("; ");
        return b + "> " + v.next;
    }
    private static long change(JSONObject p, String done, long now) throws Exception { return WidgetState.of(p, new JSONArray(done), snooze, now).change; }

    @Test public void dayFlow() throws Exception {
        JSONObject p = plan("");   // 31.12.2026 — четвер
        assertEquals("> 7:30 BP", show(p, "[]", at(12, 31, 7, 0)));
        assertEquals("ev 7:30 BP MS; > 8:00 P", show(p, "[]", at(12, 31, 7, 35)));
        assertEquals("slot 8:00 P DUE; ev 7:30 BP MS; > 20:00 P", show(p, "[]", at(12, 31, 8, 0)));   // таблетки перші
        assertEquals("slot 8:00 P ASK; > 20:00 P", show(p, "[]", at(12, 31, 9, 30)));   // минуло пів години: не «пора», а «подивіться»
        assertEquals("slot 8:00 P ASK; slot 20:00 P DUE; > tom, 7:30 BP", show(p, "[]", at(12, 31, 20, 5)));
        assertEquals("> 20:00 P", show(p, "['2026-12-31|m','2026-12-31|msbp0730']", at(12, 31, 8, 5)));
        assertEquals("> tom, 7:30 BP", show(p, "['2026-12-31|m','2026-12-31|e']", at(12, 31, 21, 0)));
    }
    @Test public void postponed() throws Exception {
        JSONObject p = plan("");
        snooze.put("2026-12-31|m", at(12, 31, 9, 0)).put("2026-12-31|msbp0730", at(12, 31, 9, 30));
        assertEquals("slot 8:00 P TILL 9:00; ev 7:30 BP TILL 9:30; > 20:00 P", show(p, "[]", at(12, 31, 8, 45)));
        assertEquals(at(12, 31, 9, 0), change(p, "[]", at(12, 31, 8, 45)));
        assertEquals("slot 8:00 P DUE; ev 7:30 BP TILL 9:30; > 20:00 P", show(p, "[]", at(12, 31, 9, 1)));
        assertEquals("slot 8:00 P ASK; ev 7:30 BP MS; > 20:00 P", show(p, "[]", at(12, 31, 9, 40)));
    }
    @Test public void changes() throws Exception {
        JSONObject p = plan("");
        assertEquals(at(12, 31, 7, 30), change(p, "[]", at(12, 31, 7, 0)));
        assertEquals(at(12, 31, 8, 30), change(p, "[]", at(12, 31, 8, 0)));
        assertEquals(at(12, 31, 9, 30), change(p, "[]", at(12, 31, 8, 30)));
        assertEquals(at(1, 1, 0, 0), change(p, "[]", at(12, 31, 21, 0)));
    }
    @Test public void leftAndRestored() throws Exception {
        assertEquals("slot 8:00 P OPEN; > 20:00 P", show(plan(",left:['2026-12-31|m']"), "['2026-12-31|m']", at(12, 31, 12, 0)));
        // копія даних: про прийом до askTo — лише «подивіться»
        assertEquals("slot 8:00 P ASK; ev 7:30 BP MS; > 20:00 P", show(plan(",askTo:" + at(12, 31, 8, 5)), "[]", at(12, 31, 8, 10)));
    }
    @Test public void midnightAndLater() throws Exception {
        JSONObject p = plan("");
        p.getJSONArray("slots").getJSONObject(0).put("tm", "23:50");
        assertEquals("slot 23:50 P DUE; > 7:30 BP", show(p, "[]", at(1, 1, 0, 10)));
        assertEquals("> 7:30 BP", show(p, "[]", at(1, 1, 0, 25)));
        p = new JSONObject("{w:{pill:'P',wd:['Su','Mo','Tu','We','Th','Fr','Sa']},slots:[{id:'a',tm:'09:00',days:[1,0,0,0,0,0,0],n:'A'},{id:'b',tm:'10:00',days:[0,0,0,0,1,0,0],n:'B',s0:" + at(12, 31, 12, 0) + "}]}");
        assertEquals("> Su, 9:00 P", show(p, "[]", at(12, 31, 13, 0)));   // прийом b додано пізніше — сьогодні його не питають
        assertEquals("> ", show(new JSONObject("{slots:[]}"), "[]", at(12, 31, 13, 0)));
    }
    @Test public void measureStarted() throws Exception {
        long r = at(12, 31, 7, 40), e = at(12, 31, 19, 0);
        JSONObject p = plan(",wr:'WAIT',rs:'REST'").put("once", new JSONObject().put("2026-12-31|msbp0730", new JSONObject().put("r", r).put("e", e)));
        assertEquals("ev 7:30 BP REST 7:40; > 8:00 P", show(p, "[]", at(12, 31, 7, 35)));
        assertEquals(r, change(p, "[]", at(12, 31, 7, 35)));
        assertEquals("ev 7:30 BP WAIT; > 8:00 P", show(p, "[]", at(12, 31, 7, 45)));
        assertEquals("slot 8:00 P ASK; ev 7:30 BP WAIT; > 20:00 P", show(p, "[]", at(12, 31, 12, 0)));   // чекає, доки не запишуть
        assertEquals("slot 8:00 P ASK; > 20:00 P", show(p, "['2026-12-31|msbp0730']", at(12, 31, 12, 0)));
    }
    @Test public void sizesSide() {
        // цифри заввишки як день тижня й дата разом, і все вміщується в ширину
        for (int wid = 250; wid <= 600; wid += 10) for (int len : new int[] { 9, 11 }) for (float z : new float[] { 1, 1.3f }) {
            float[] a = WidgetState.side(wid, len, z, 22 * z);
            assertEquals(0.955f * a[0] + 2 + 0.927f * a[1], a[2] * 0.711f, 0.1);
            if (a[0] > 13) assertTrue(wid + "", len * WidgetState.UP * a[0] + 8 + WidgetState.CLOCK * a[2] <= wid - 28);
        }
        assertEquals(22, WidgetState.side(360, 9, 1, 22)[0], 0);
        assertTrue(WidgetState.side(360, 9, 1, 22)[2] > 50);   // було 34
    }
    @Test public void sizesBig() {
        float[] a = WidgetState.big(300, 250, 11, 11, 1, 45), b = WidgetState.big(360, 250, 11, 11, 1, 45), c = WidgetState.big(500, 430, 11, 11, 1, 45);
        assertEquals(68, a[1], 0.01);   // удвічі більша за колишню
        assertTrue(a[1] < b[1] && b[1] < c[1]);   // ширше — більша година
        for (int h = 60; h <= 430; h += 5) { float[] x = WidgetState.big(330, h, 11, 11, 1, 64); if (x != null) assertTrue(h + "", h - 22 - x[2] >= 63.9f); }   // перший рядок вміщується завжди
        assertNull(WidgetState.big(330, 110, 11, 11, 1, 45));
        assertTrue(WidgetState.big(250, 400, 11, 11, 1.3f, 45)[1] * WidgetState.CLOCK <= 222.1f);
    }
}
