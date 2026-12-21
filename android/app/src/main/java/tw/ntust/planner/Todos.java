package tw.ntust.planner;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 合併手動新增的待辦（App 網頁交來的）和 Moodle 抓到的作業，給小工具和通知用。 */
final class Todos {
    static final class Item {
        final String key, title, course, kind;
        final long due;

        Item(String key, String title, String course, String kind, long due) {
            this.key = key; this.title = title; this.course = course; this.kind = kind; this.due = due;
        }
    }

    /** 還沒做、還沒到期的項目，依截止時間排序。 */
    static List<Item> upcoming(Context ctx) {
        List<Item> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        JSONObject data = new Store(ctx).cached();
        Set<String> doneM = new HashSet<>();
        if (data != null) {
            JSONArray dm = data.optJSONArray("doneM");
            if (dm != null) for (int i = 0; i < dm.length(); i++) doneM.add(dm.optString(i));
            JSONArray ts = data.optJSONArray("todos");
            if (ts != null) for (int i = 0; i < ts.length(); i++) {
                JSONObject t = ts.optJSONObject(i);
                if (t == null) continue;
                long d = t.optLong("d");
                if (d > now) out.add(new Item("t" + t.optString("t") + d, t.optString("t"), t.optString("c"), t.optString("k", "hw"), d));
            }
        }
        try {
            JSONArray ms = new JSONArray(new Moodle(ctx).itemsJson());
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m == null || doneM.contains(m.optString("uid"))) continue;
                long d = m.optLong("due");
                if (d > now) out.add(new Item("m" + m.optString("uid"), m.optString("title"), m.optString("course"), "hw", d));
            }
        } catch (Exception ignored) { }
        out.sort((a, b) -> Long.compare(a.due, b.due));
        return out;
    }

    /** 小貓咪心情：0 飽、1 有點餓（3 天內）、2 好餓（1 天內）、3 餓扁（有過期）、4 剛吃魚乾、5 剛吃罐頭 */
    static int catMood(Context ctx) {
        long now = System.currentTimeMillis();
        JSONObject data = new Store(ctx).cached();
        if (data != null) {
            long at = data.optLong("catAt");
            if (data.optInt("catCan") == 1 && now - at < 3 * 3600000L) return 5;
            if (now - at < 3600000L) return 4;
        }
        long min = Long.MAX_VALUE;
        Set<String> doneM = new HashSet<>();
        if (data != null) {
            JSONArray dm = data.optJSONArray("doneM");
            if (dm != null) for (int i = 0; i < dm.length(); i++) doneM.add(dm.optString(i));
            JSONArray ts = data.optJSONArray("todos");
            if (ts != null) for (int i = 0; i < ts.length(); i++) {
                JSONObject t = ts.optJSONObject(i);
                if (t != null) min = Math.min(min, t.optLong("d", Long.MAX_VALUE));
            }
        }
        try {
            JSONArray ms = new JSONArray(new Moodle(ctx).itemsJson());
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m != null && !doneM.contains(m.optString("uid"))) min = Math.min(min, m.optLong("due", Long.MAX_VALUE));
            }
        } catch (Exception ignored) { }
        if (min == Long.MAX_VALUE) return 0;
        long left = min - now;
        return left < 0 ? 3 : left < 86400000L ? 2 : left < 3 * 86400000L ? 1 : 0;
    }

    /** 例如「3天」「5小時」「20分」 */
    static String left(long ms) {
        long m = Math.max(0, ms / 60000);
        if (m >= 1440) return (m / 1440) + "天" + ((m % 1440) / 60 > 0 && m < 1440 * 3 ? ((m % 1440) / 60) + "時" : "");
        if (m >= 60) return (m / 60) + "小時";
        return m + "分";
    }
}
