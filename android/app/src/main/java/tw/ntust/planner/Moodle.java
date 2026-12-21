package tw.ntust.planner;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 讀 Moodle「匯出行事曆」的 iCal 網址，整理成作業清單。
 * 網址只存在手機裡；只讀行事曆，不登入、不改任何東西。
 */
final class Moodle {
    private final SharedPreferences p;

    Moodle(Context c) {
        p = c.getApplicationContext().getSharedPreferences("moodle", Context.MODE_PRIVATE);
    }

    String url() { return p.getString("url", ""); }

    void setUrl(String u) {
        p.edit().putString("url", u == null ? "" : u.trim()).remove("items").remove("at").remove("err").apply();
    }

    /** [{uid,title,course,due}] */
    String itemsJson() { return p.getString("items", "[]"); }

    String statusJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("url", url());
            o.put("at", p.getLong("at", 0));
            o.put("n", new JSONArray(itemsJson()).length());
            String err = p.getString("err", null);
            if (err != null) o.put("err", err);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 讀取並存起來。會阻塞，不能在主執行緒呼叫。 */
    void sync() {
        String u = url();
        if (u.isEmpty()) return;
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(u).openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setInstanceFollowRedirects(true);
            int code = con.getResponseCode();
            if (code != 200) { p.edit().putString("err", "讀取失敗（" + code + "），網址可能過期了，請重新取得").apply(); return; }
            BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            r.close();
            String text = sb.toString();
            if (!text.contains("BEGIN:VCALENDAR")) { p.edit().putString("err", "這個網址不是行事曆，請確認是「匯出行事曆」的網址").apply(); return; }
            JSONArray out = new JSONArray();
            long now = System.currentTimeMillis();
            for (JSONObject ev : parse(text)) {
                if (ev.optLong("due") < now - 7L * 86400000L) continue; // 一週前就過期的不要
                out.put(ev);
            }
            p.edit().putString("items", out.toString()).putLong("at", now).remove("err").apply();
        } catch (Exception e) {
            p.edit().putString("err", "讀取失敗，請確認網路").apply();
        } finally {
            if (con != null) con.disconnect();
        }
    }

    static List<JSONObject> parse(String ics) {
        // 展開折行（下一行以空白或 tab 開頭代表接續）
        String[] raw = ics.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        List<String> lines = new ArrayList<>();
        for (String l : raw) {
            if ((l.startsWith(" ") || l.startsWith("\t")) && !lines.isEmpty()) {
                lines.set(lines.size() - 1, lines.get(lines.size() - 1) + l.substring(1));
            } else lines.add(l);
        }
        List<JSONObject> out = new ArrayList<>();
        String uid = null, sum = null, cat = null, start = null;
        boolean in = false;
        for (String l : lines) {
            if (l.equals("BEGIN:VEVENT")) { in = true; uid = sum = cat = start = null; continue; }
            if (l.equals("END:VEVENT")) {
                in = false;
                long due = time(start);
                if (sum != null && due > 0) {
                    try {
                        JSONObject o = new JSONObject();
                        o.put("uid", uid != null ? uid : sum + due);
                        o.put("title", cleanTitle(unesc(sum)));
                        o.put("course", cat == null ? "" : unesc(cat));
                        o.put("due", due);
                        out.add(o);
                    } catch (Exception ignored) { }
                }
                continue;
            }
            if (!in) continue;
            int c = l.indexOf(':');
            if (c < 0) continue;
            String key = l.substring(0, c), val = l.substring(c + 1);
            String name = key.split(";")[0].toUpperCase(Locale.ROOT);
            switch (name) {
                case "UID": uid = val; break;
                case "SUMMARY": sum = val; break;
                case "CATEGORIES": cat = val; break;
                case "DTSTART": start = key.contains("VALUE=DATE") && !val.contains("T") ? val + "T235900" : val; break;
                default: break;
            }
        }
        return out;
    }

    private static String cleanTitle(String t) {
        return t.replaceAll("\\s+is due$", "").replaceAll("\\s*(已到期|到期|截止)$", "").trim();
    }

    private static String unesc(String s) {
        return s.replace("\\n", " ").replace("\\N", " ").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\").trim();
    }

    private static long time(String v) {
        if (v == null) return 0;
        try {
            boolean utc = v.endsWith("Z");
            SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.ROOT);
            if (utc) f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(utc ? v.substring(0, v.length() - 1) : v).getTime();
        } catch (Exception e) {
            return 0;
        }
    }
}
