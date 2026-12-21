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

    /** 例如「3天」「5小時」「20分」 */
    static String left(long ms) {
        long m = Math.max(0, ms / 60000);
        if (m >= 1440) return (m / 1440) + "天" + ((m % 1440) / 60 > 0 && m < 1440 * 3 ? ((m % 1440) / 60) + "時" : "");
        if (m >= 60) return (m / 60) + "小時";
        return m + "分";
    }
}
