package com.pixelfirm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

public final class Notifier {
    private Notifier() {}

    static final String CHANNEL = "updates";

    static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            Class<?> chCls = Class.forName("android.app.NotificationChannel");
            Object ch = chCls.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(CHANNEL, "New firmware & updates", 3 /* IMPORTANCE_DEFAULT */);
            chCls.getMethod("setDescription", String.class)
                    .invoke(ch, "New Pixel builds, OTA offers, bulletins and Google System updates");
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationManager.class.getMethod("createNotificationChannel", chCls).invoke(nm, ch);
        } catch (Exception ignored) {
            // best effort
        }
    }

    @SuppressWarnings("deprecation")
    static Notification.Builder builder(Context ctx) {
        ensureChannel(ctx);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(ctx, CHANNEL);
            } catch (Exception e) {
                b = new Notification.Builder(ctx);
            }
        } else {
            b = new Notification.Builder(ctx);
        }
        return b;
    }

    /** Result of a check the user asked for: always posts, even when nothing is new. */
    public static void notifySummary(Context ctx, Engine.Outcome o) {
        if (!o.events.isEmpty()) {
            if (!new Store(ctx).flag(Store.F_NOTIFY, true)) notify(ctx, o.events); // already posted otherwise
            return;
        }
        DeviceInfo d = DeviceInfo.read(ctx);
        String target = d.isPixel() ? d.device : null;
        int news = 0;
        StringBuilder lines = new StringBuilder();
        if (target != null) {
            for (Engine.ChannelStatus s : Engine.statuses(o.report, d, target, true)) {
                if (s.level == Engine.UPDATE || s.level == Engine.TEST) news++;
                lines.append(s.title).append(": ").append(s.headline).append('\n');
            }
        }
        Intent open = new Intent(ctx, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 2, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = news == 0 ? "No new firmware" : news + (news == 1 ? " channel has" : " channels have") + " something newer";
        Notification.Builder b = builder(ctx)
                .setSmallIcon(R.drawable.ic_stat).setContentIntent(pi).setAutoCancel(true).setColor(0xFF1A73E8)
                .setContentTitle(title)
                .setContentText(o.report.errors.isEmpty() ? "All channels checked" : o.report.errors.size() + " source(s) had trouble")
                .setStyle(new Notification.BigTextStyle().bigText(lines.toString().trim()));
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            nm.notify(4202, b.build());
        } catch (SecurityException ignored) {
            // notification permission not granted
        }
    }

    public static void notify(Context ctx, List<Store.Event> events) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        Intent open = new Intent(ctx, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("tab", events.size() == 1 ? 0 : 4);
        PendingIntent pi = PendingIntent.getActivity(ctx, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = builder(ctx)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setColor(0xFF1A73E8);
        if (events.size() == 1) {
            Store.Event e = events.get(0);
            b.setContentTitle(e.title).setContentText(e.text)
                    .setStyle(new Notification.BigTextStyle().bigText(e.text));
        } else {
            Notification.InboxStyle in = new Notification.InboxStyle();
            for (int i = 0; i < events.size() && i < 7; i++) in.addLine(events.get(i).title + " — " + events.get(i).text);
            if (events.size() > 7) in.setSummaryText("+" + (events.size() - 7) + " more");
            b.setContentTitle(events.size() + " new updates found")
                    .setContentText(events.get(0).title)
                    .setStyle(in);
        }
        try {
            nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), b.build());
        } catch (SecurityException ignored) {
            // notification permission not granted
        }
    }
}
