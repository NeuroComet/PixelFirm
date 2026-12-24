package com.pixelfirm;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Periodic background check across every channel. */
public class CheckJob extends JobService {
    static final int JOB_ID = 4201;
    static final int JOB_ID_NOW = 4202;
    static final String EXTRA_MANUAL = "manual";
    private volatile Thread worker;

    @Override
    public boolean onStartJob(final JobParameters params) {
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Engine.Outcome o = Engine.runCheck(getApplicationContext(), null);
                    if (params.getExtras().getBoolean(EXTRA_MANUAL, false)) {
                        Notifier.notifySummary(getApplicationContext(), o);
                    }
                } catch (Throwable ignored) {
                    // never crash the job
                }
                jobFinished(params, false);
            }
        }, "pixelfirm-job");
        worker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        Thread t = worker;
        if (t != null) t.interrupt();
        return true;
    }

    /** Runs one check as soon as there's a network, then reports the result (Quick Settings tile). */
    public static void runNow(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        android.os.PersistableBundle extras = new android.os.PersistableBundle();
        extras.putBoolean(EXTRA_MANUAL, true);
        js.schedule(new JobInfo.Builder(JOB_ID_NOW, new ComponentName(ctx, CheckJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setExtras(extras)
                .build());
    }

    public static void schedule(Context ctx) {
        Store st = new Store(ctx);
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!st.flag(Store.F_AUTO, true)) {
            js.cancel(JOB_ID);
            return;
        }
        long period = Math.max(1, st.intervalHours()) * 3600_000L;
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(ctx, CheckJob.class))
                .setRequiredNetworkType(st.flag(Store.F_UNMETERED, false)
                        ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(period)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }
}
