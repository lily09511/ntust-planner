package tw.ntust.planner;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** 每小時在背景讀一次 Moodle 行事曆，更新小工具和提醒。 */
public class SyncJob extends JobService {
    private static final int ID = 1;

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == ID) return; // 已經排好了
        try {
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, SyncJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(3600000L)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException ignored) { } // 排不進去也不要讓 App 閃退
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                new Moodle(app).sync();
                TimetableWidget.renderAll(app);
                Notifier.reschedule(app);
            } finally {
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
