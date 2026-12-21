package tw.ntust.planner;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** 存暱稱和最後一次讀到的課表，並負責向網站讀取。 */
final class Store {
    static final String SITE = "https://ntust-planner.pages.dev";

    private final SharedPreferences p;

    Store(Context c) {
        p = c.getApplicationContext().getSharedPreferences("store", Context.MODE_PRIVATE);
    }

    String name() { return p.getString("name", ""); }

    void setName(String n) {
        p.edit().putString("name", n.trim()).remove("json").remove("error").apply();
    }

    /** 最後一次成功讀到的課表（網站回傳的 JSON），沒有就是 null。 */
    JSONObject cached() {
        String s = p.getString("json", null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }

    long fetchedAt() { return p.getLong("at", 0); }

    String error() { return p.getString("error", null); }

    /** 向網站讀取課表。成功回傳 null，失敗回傳給使用者看的錯誤訊息。會阻塞，不能在主執行緒呼叫。 */
    String fetch() {
        String name = name();
        if (name.isEmpty()) return "還沒設定暱稱";
        HttpURLConnection con = null;
        try {
            URL u = new URL(SITE + "/api/widget?name=" + URLEncoder.encode(name, "UTF-8"));
            con = (HttpURLConnection) u.openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            int code = con.getResponseCode();
            InputStream in = code < 400 ? con.getInputStream() : con.getErrorStream();
            String body = in == null ? "" : read(in);
            JSONObject o = body.isEmpty() ? new JSONObject() : new JSONObject(body);
            if (code != 200) {
                String msg = o.optString("error", "讀取失敗（" + code + "）");
                if (code == 403) msg = "未開放讀取：到網站登入後，勾選「開放手機桌面小工具讀取課表」";
                if (code == 404) msg = "找不到暱稱「" + name + "」";
                p.edit().putString("error", msg).apply();
                return msg;
            }
            p.edit().putString("json", o.toString()).putLong("at", System.currentTimeMillis())
                    .remove("error").apply();
            return null;
        } catch (Exception e) {
            String msg = "讀取失敗，請確認網路";
            p.edit().putString("error", msg).apply();
            return msg;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString(StandardCharsets.UTF_8.name());
    }
}
