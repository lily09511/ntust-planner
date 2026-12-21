package tw.ntust.planner;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 截止前 1 天、3 小時各提醒一次。每次資料變動就整批重排。 */
public class Notifier extends BroadcastReceiver {
    private static final String CH = "due";
    private static final long[] BEFORE = {24L * 3600000L, 3L * 3600000L};
    private static final String[] BEFORE_TXT = {"明天", "3 小時後"};

    static void reschedule(Context ctx) {
        Context app = ctx.getApplicationContext();
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        SharedPreferences p = app.getSharedPreferences("notify", Context.MODE_PRIVATE);
        // 先取消上次排的
        for (String rc : p.getStringSet("codes", new HashSet<>())) {
            try { am.cancel(pi(app, Integer.parseInt(rc), null, null)); } catch (Exception ignored) { }
        }
        Set<String> codes = new HashSet<>();
        long now = System.currentTimeMillis();
        List<Todos.Item> items = Todos.upcoming(app);
        for (int i = 0; i < items.size() && codes.size() < 60; i++) {
            Todos.Item it = items.get(i);
            for (int j = 0; j < BEFORE.length; j++) {
                long at = it.due - BEFORE[j];
                if (at <= now) continue;
                int rc = (it.key + j).hashCode();
                String kind = "exam".equals(it.kind) ? "考試" : "作業";
                String title = kind + BEFORE_TXT[j] + "截止：" + it.title;
                String text = (it.course.isEmpty() ? "" : it.course + " · ") + new java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.TAIWAN).format(it.due);
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(app, rc, title, text));
                codes.add(String.valueOf(rc));
            }
        }
        p.edit().putStringSet("codes", codes).apply();
    }

    private static PendingIntent pi(Context c, int rc, String title, String text) {
        Intent i = new Intent(c, Notifier.class).setAction("tw.ntust.planner.DUE");
        if (title != null) i.putExtra("title", title).putExtra("text", text);
        return PendingIntent.getBroadcast(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(new NotificationChannel(CH, "作業、考試提醒", NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            SyncJob.schedule(c);
            reschedule(c);
            return;
        }
        String title = intent.getStringExtra("title");
        if (title == null) return;
        ensureChannel(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class).putExtra("tab", "todo")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(intent.getStringExtra("text"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        try { nm.notify(title.hashCode(), n); } catch (SecurityException ignored) { }
    }
}
