package tw.ntust.planner;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.RemoteViews;

/** 桌面小工具：整週課表。每小時自動向網站讀一次，點一下打開排課網站。 */
public class TimetableWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "tw.ntust.planner.REFRESH";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        SyncJob.schedule(ctx);
        renderAll(ctx);           // 先用上次的資料畫，畫面不會空白
        refreshAsync(ctx);        // 再向網站讀最新的
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        render(ctx, mgr, id);     // 調整大小時重畫
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) {
            renderAll(ctx);
            refreshAsync(ctx);
        }
    }

    private void refreshAsync(Context ctx) {
        final PendingResult pr = goAsync();
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                Store st = new Store(app);
                if (!st.name().isEmpty()) st.fetch();
                renderAll(app);
            } finally {
                pr.finish();
            }
        }).start();
    }

    static void renderAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        for (int id : mgr.getAppWidgetIds(new ComponentName(ctx, TimetableWidget.class))) render(ctx, mgr, id);
    }

    static void render(Context ctx, AppWidgetManager mgr, int id) {
        Renderer.res = ctx.getResources();
        Store st = new Store(ctx);
        Bundle o = mgr.getAppWidgetOptions(id);
        boolean portrait = ctx.getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE;
        int w = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
        int h = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        if (w <= 0) w = 250;
        if (h <= 0) h = 250;
        boolean dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        float density = ctx.getResources().getDisplayMetrics().density;

        boolean named = !st.name().isEmpty() || st.hasLocal();
        String err = st.error();
        String msg = !named ? "點一下打開 App 排課，排好的課會顯示在這裡"
                : err != null ? err : st.cached() == null ? "讀取中…" : null;
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        rv.setImageViewBitmap(R.id.img, new Renderer(density, dark, st.fontScale()).draw(w, h, named ? st.cached() : null, msg, st.fetchedAt(), Todos.upcoming(ctx), Todos.catMood(ctx)));

        // 點小工具：打開 App 的排課畫面
        Intent click = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 0, click,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        mgr.updateAppWidget(id, rv);
    }
}
