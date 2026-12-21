package tw.ntust.planner;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.util.TypedValue;
import android.graphics.Color;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import android.graphics.Insets;
import android.os.Build;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** App 主畫面：直接在 App 裡使用排課助手，不用另外開瀏覽器。 */
public class MainActivity extends Activity {
    private static final String HOST = Uri.parse(Store.SITE).getHost();

    // 每 2 秒看一次課表有沒有變，有變就交給 App 存起來給桌面小工具用
    private static final String HOOK =
            "(function(){if(window.__ttHook)return;window.__ttHook=1;" +
            "var st=document.createElement('style');st.textContent='#btnApk{display:none!important}';document.head.appendChild(st);" +
            "setInterval(function(){try{if(typeof ttOf!=='function'||typeof DATA==='undefined'||!DATA)return;" +
            "var o={name:(typeof ACC!=='undefined'&&ACC&&ACC.name)||'',sem:DATA.sem||'',source:'app'," +
            "items:ttOf().map(function(x){return{n:x[0],r:x[1],k:x[2],c:x[3]}})};" +
            "var s=JSON.stringify(o);if(s!==window.__ttLast){window.__ttLast=s;NtustApp.save(s)}}catch(e){}},2000)})();";

    private WebView web;
    private TextView updateBar;
    private Store store;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE); // 導覽列改在畫面最下面，上面不用標題列
        store = new Store(this);
        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setSupportMultipleWindows(false);
        web.addJavascriptInterface(new Bridge(), "NtustApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                // 外部連結（課程查詢系統、Google、myNTUST……）用手機的瀏覽器開
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap fav) {
                setTitle(R.string.app_name);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(HOOK, null);
            }
        });
        // Android 15 起畫面會延伸到狀態列和手勢列底下，留出空間，避免底部導覽列被擋到
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(updateBar = makeUpdateBar(), new LinearLayout.LayoutParams(-1, -2));
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, in) -> {
                Insets bars = in.getInsets(WindowInsets.Type.systemBars());
                Insets ime = in.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        checkUpdate();
        if (b != null) web.restoreState(b);
        else web.loadUrl(Store.SITE + "/");
    }

    private final class Bridge {
        @JavascriptInterface
        public void save(String json) {
            if (store.saveLocal(json)) runOnUiThread(() -> TimetableWidget.renderAll(MainActivity.this));
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        // 先關掉網頁裡開著的畫面（紀錄、群組、帳號、設定、課程詳情），都沒開才離開
        web.evaluateJavascript("(function(){var o=['#gv','#hv','#av','#setSheet','#modal']"
                + ".map(function(q){return document.querySelector(q)}).filter(function(e){return e&&!e.hidden});"
                + "o.forEach(function(e){e.hidden=true});return o.length>0})()", r -> {
            if ("true".equals(r)) return;
            if (web.canGoBack()) web.goBack();
            else finish();
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        TimetableWidget.renderAll(this);
    }

    /** 有新版 App 時，畫面最上面出現一條提示，點了下載新版。 */
    private TextView makeUpdateBar() {
        TextView t = new TextView(this);
        int p = Math.round(12 * getResources().getDisplayMetrics().density);
        t.setPadding(p, p, p, p);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(0xFF0B5D63);
        t.setVisibility(View.GONE);
        t.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://github.com/lily09511/ntust-planner/releases/download/" + BuildConfig.RELEASE_TAG + "/ntust-timetable.apk")));
            } catch (ActivityNotFoundException ignored) { }
            t.setVisibility(View.GONE);
        });
        return t;
    }

    private void checkUpdate() {
        new Thread(() -> {
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL("https://github.com/lily09511/ntust-planner/releases/download/"
                        + BuildConfig.RELEASE_TAG + "/version.txt").openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                con.setInstanceFollowRedirects(true);
                if (con.getResponseCode() != 200) return;
                BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream()));
                int latest = Integer.parseInt(r.readLine().trim());
                r.close();
                if (latest > BuildConfig.VERSION_CODE) {
                    runOnUiThread(() -> {
                        updateBar.setText("有新版本的 App（1." + latest + "），點這裡下載安裝");
                        updateBar.setVisibility(View.VISIBLE);
                    });
                }
            } catch (Exception ignored) {
                // 沒網路或還沒有版本資訊就不提示
            } finally {
                if (con != null) con.disconnect();
            }
        }).start();
    }
}
