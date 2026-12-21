package tw.ntust.planner;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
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
    private Store store;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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
        setContentView(web);
        if (b != null) web.restoreState(b);
        else web.loadUrl(Store.SITE + "/");
    }

    private final class Bridge {
        @JavascriptInterface
        public void save(String json) {
            if (store.saveLocal(json)) runOnUiThread(() -> TimetableWidget.renderAll(MainActivity.this));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        TimetableWidget.renderAll(this);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "重新整理");
        m.add(0, 2, 0, "桌面小工具設定");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) { web.reload(); return true; }
        if (item.getItemId() == 2) { startActivity(new Intent(this, SettingsActivity.class)); return true; }
        return super.onOptionsItemSelected(item);
    }
}
