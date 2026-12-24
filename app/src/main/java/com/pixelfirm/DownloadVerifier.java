package com.pixelfirm;

import android.app.DownloadManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.ParcelFileDescriptor;
import android.os.PersistableBundle;

import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Checks a finished firmware download against the SHA-256 Google publishes for it.
 * DownloadManager's completion broadcast starts a one-off job, because hashing a 2–3 GB
 * file takes longer than a broadcast receiver is allowed to run.
 */
public final class DownloadVerifier {
    private DownloadVerifier() {}

    static final String EXTRA_ID = "download_id";

    /** Receives DownloadManager's ACTION_DOWNLOAD_COMPLETE for downloads this app started. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id < 0 || !new Store(ctx).hasExpectedHash(id)) return;
            PersistableBundle extras = new PersistableBundle();
            extras.putLong(EXTRA_ID, id);
            JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            js.schedule(new JobInfo.Builder(6000 + (int) (id % 1000), new ComponentName(ctx, Job.class))
                    .setExtras(extras)
                    .setOverrideDeadline(2000)
                    .build());
        }
    }

    public static class Job extends JobService {
        private volatile Thread worker;

        @Override
        public boolean onStartJob(final JobParameters params) {
            final long id = params.getExtras().getLong(EXTRA_ID, -1);
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        verify(getApplicationContext(), id);
                    } catch (Throwable ignored) {
                        // never crash the job
                    }
                    jobFinished(params, false);
                }
            }, "pixelfirm-verify");
            worker.start();
            return true;
        }

        @Override
        public boolean onStopJob(JobParameters params) {
            Thread t = worker;
            if (t != null) t.interrupt();
            return true; // retry later; the expected hash is only removed once verification finishes
        }
    }

    static void verify(Context ctx, long id) throws Exception {
        Store st = new Store(ctx);
        String[] expected = st.peekExpectedHash(id);
        if (expected == null) return;
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        Cursor c = dm.query(new DownloadManager.Query().setFilterById(id));
        int status = -1;
        try {
            if (c != null && c.moveToFirst()) status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
        } finally {
            if (c != null) c.close();
        }
        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            st.takeExpectedHash(id);
            return; // failed or cancelled downloads are reported by DownloadManager itself
        }
        String actual;
        ParcelFileDescriptor pfd = dm.openDownloadedFile(id);
        InputStream in = new FileInputStream(pfd.getFileDescriptor());
        try {
            actual = sha256(in);
        } finally {
            in.close();
            pfd.close();
        }
        st.takeExpectedHash(id);
        boolean ok = actual.equalsIgnoreCase(expected[0]);
        String title = expected[1].length() > 0 ? expected[1] : "Firmware download";
        Notification.Builder b = Notifier.builder(ctx)
                .setSmallIcon(R.drawable.ic_stat)
                .setAutoCancel(true)
                .setColor(ok ? 0xFF146C2E : 0xFFB3261E)
                .setContentTitle(ok ? "Verified: " + title : "Checksum mismatch: " + title)
                .setContentText(ok ? "SHA-256 matches Google's published checksum"
                        : "This file doesn't match Google's checksum. Delete it and download again.")
                .setStyle(new Notification.BigTextStyle().bigText(
                        (ok ? "SHA-256 matches Google's published checksum.\n\n"
                                : "This file doesn't match Google's checksum. Don't flash it — delete it and download again.\n\n")
                                + "Expected: " + expected[0].toLowerCase(Locale.US) + "\nActual:   " + actual));
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            nm.notify((int) (7000 + id % 1000), b.build());
        } catch (SecurityException ignored) {
            // notifications not allowed
        }
    }

    static String sha256(InputStream in) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[1 << 20];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder(64);
        for (byte x : md.digest()) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }
}
