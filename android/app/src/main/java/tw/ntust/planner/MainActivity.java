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
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import android.graphics.Insets;
import android.os.Build;
import android.content.pm.PackageManager;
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
    private volatile int latest = 0;
    private String pendingTab;   // 0 = 還沒檢查到；-1 = 檢查失敗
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
                if (pendingTab != null) {
                    // 從通知點進來：打開待辦頁（等網頁載好資料）
                    v.postDelayed(() -> v.evaluateJavascript("window.ntustNav&&ntustNav('" + pendingTab + "')", null), 1500);
                    pendingTab = null;
                }
            }
        });
        // Android 15 起畫面會延伸到狀態列和手勢列底下，留出空間，避免底部導覽列被擋到
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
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
        // 作業提醒：通知權限、每小時背景同步 Moodle
        Notifier.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        SyncJob.schedule(this);
        new Thread(() -> {
            new Moodle(this).sync();
            runOnUiThread(() -> {
                web.evaluateJavascript("window.ntustMoodleUpdated&&ntustMoodleUpdated()", null);
                TimetableWidget.renderAll(this);
            });
            Notifier.reschedule(this);
        }).start();
        pendingTab = getIntent().getStringExtra("tab");
        if (b != null) web.restoreState(b);
        else web.loadUrl(Store.SITE + "/");
    }

    private final class Bridge {
        @JavascriptInterface
        public void save(String json) {
            if (store.saveLocal(json)) {
                runOnUiThread(() -> TimetableWidget.renderAll(MainActivity.this));
                new Thread(() -> Notifier.reschedule(MainActivity.this)).start();
            }
        }

        @JavascriptInterface
        public String moodleItems() { return new Moodle(MainActivity.this).itemsJson(); }

        @JavascriptInterface
        public String moodleStatus() { return new Moodle(MainActivity.this).statusJson(); }

        @JavascriptInterface
        public void setMoodleUrl(String u) {
            new Moodle(MainActivity.this).setUrl(u);
            refreshMoodle();
        }

        @JavascriptInterface
        public void refreshMoodle() {
            new Thread(() -> {
                new Moodle(MainActivity.this).sync();
                Notifier.reschedule(MainActivity.this);
                runOnUiThread(() -> {
                    web.evaluateJavascript("window.ntustMoodleUpdated&&ntustMoodleUpdated()", null);
                    TimetableWidget.renderAll(MainActivity.this);
                });
            }).start();
        }

        /** 這支 App 的版本號 */
        @JavascriptInterface
        public int appVersion() { return BuildConfig.VERSION_CODE; }

        /** 網路上最新的版本號；0 = 還在檢查，-1 = 檢查失敗 */
        @JavascriptInterface
        public int latestVersion() { return latest; }

        /** 下載新版 */
        @JavascriptInterface
        public void openUpdate() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://github.com/lily09511/ntust-planner/releases/download/" + BuildConfig.RELEASE_TAG + "/ntust-timetable.apk")));
                } catch (ActivityNotFoundException ignored) { }
            });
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
        web.evaluateJavascript("(function(){var o=['#gv','#hv','#av','#tv','#setSheet','#modal']"
                + ".map(function(q){return document.querySelector(q)}).filter(function(e){return e&&!e.hidden});"
                + "o.forEach(function(e){e.hidden=true});return o.length>0})()", r -> {
            if ("true".equals(r)) return;
            if (web.canGoBack()) web.goBack();
            else finish();
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String tab = intent.getStringExtra("tab");
        if (tab != null) web.evaluateJavascript("window.ntustNav&&ntustNav('" + tab + "')", null);
    }

    @Override
    protected void onPause() {
        super.onPause();
        TimetableWidget.renderAll(this);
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
                latest = Integer.parseInt(r.readLine().trim());
                r.close();
            } catch (Exception ignored) {
                latest = -1; // 沒網路或還沒有版本資訊
            } finally {
                runOnUiThread(() -> web.evaluateJavascript("window.ntustUpdate&&ntustUpdate()", null));
                if (con != null) con.disconnect();
            }
        }).start();
    }
}
