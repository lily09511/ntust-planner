package tw.ntust.planner;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/** 設定暱稱、手動更新、把小工具加到桌面。 */
public class SettingsActivity extends Activity {
    private Store store;
    private EditText name;
    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);

        int pad = dp(20);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad + dp(24), pad, pad);

        TextView title = text("台科課表", 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);
        col.addView(text("把你在排課助手排好的整週課表放到手機桌面。", 15));

        col.addView(gap());
        col.addView(text("在 App 裡排好的課表會自動顯示在桌面小工具，不用另外設定。", 14));
        col.addView(text("如果也會在電腦上改課表：在 App 裡登入同一個暱稱，並勾選「開放手機桌面小工具讀取課表」，小工具每小時會從網站抓一次最新的課表。", 14));
        col.addView(text("加小工具：按下面的「加到桌面」，或長按桌面空白處 → 小工具 → 台科課表。", 14));

        col.addView(gap());
        name = new EditText(this);
        name.setHint("排課助手的暱稱（登入後會自動帶入）");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        name.setText(store.name());
        name.setOnEditorActionListener((v, a, e) -> { save(); return true; });
        col.addView(name);

        col.addView(button("儲存並讀取", v -> save()));
        col.addView(button("加到桌面", v -> pin()));

        col.addView(gap());
        col.addView(text("小工具字體大小", 16));
        String[] labels = {"小", "標準", "大", "特大"};
        float[] scales = {0.85f, 1f, 1.2f, 1.4f};
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(labels[i]);
            rb.setId(1000 + i);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            rb.setPadding(0, 0, dp(16), 0);
            rg.addView(rb);
            if (Math.abs(store.fontScale() - scales[i]) < 0.01f) rb.setChecked(true);
        }
        rg.setOnCheckedChangeListener((g, id) -> {
            store.setFontScale(scales[id - 1000]);
            TimetableWidget.renderAll(this);
            status.setText("✓ 小工具字體改成「" + labels[id - 1000] + "」");
        });
        col.addView(rg);
        col.addView(button("回到排課畫面", v -> finish()));

        status = text("", 14);
        status.setPadding(0, dp(12), 0, 0);
        col.addView(status);
        showStatus(null);

        col.addView(gap());
        col.addView(text("點小工具會打開這個 App。在電腦上改了課表想馬上看到，回到這裡按「儲存並讀取」。", 13));

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
    }

    private void save() {
        String n = name.getText().toString().trim();
        if (n.isEmpty()) { status.setText("請先輸入暱稱"); return; }
        if (!n.equals(store.name())) store.setName(n);
        status.setText("讀取中…");
        new Thread(() -> {
            String err = store.fetch();
            ui.post(() -> {
                showStatus(err);
                TimetableWidget.renderAll(this);
            });
        }).start();
    }

    private void showStatus(String err) {
        if (store.name().isEmpty() && !store.hasLocal()) { status.setText("還沒有課表：回到排課畫面排課，或輸入暱稱讀取"); return; }
        if (err == null) err = store.error();
        if (err != null) { status.setText("⚠ " + err); return; }
        if (store.cached() == null) { status.setText("還沒讀取過課表"); return; }
        int n = store.cached().optJSONArray("items") == null ? 0 : store.cached().optJSONArray("items").length();
        status.setText("✓ 小工具已有課表" + (store.name().isEmpty() ? "" : "（" + store.name() + "）") + "，共 " + n + " 門課");
    }

    private void pin() {
        AppWidgetManager mgr = getSystemService(AppWidgetManager.class);
        if (mgr != null && mgr.isRequestPinAppWidgetSupported()) {
            mgr.requestPinAppWidget(new ComponentName(this, TimetableWidget.class), null, null);
        } else {
            status.setText("這支手機不支援直接加入，請長按桌面空白處 → 小工具 → 台科課表。");
        }
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setOnClickListener(l);
        btn.setGravity(Gravity.CENTER);
        return btn;
    }

    private View gap() {
        View v = new View(this);
        v.setMinimumHeight(dp(16));
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
