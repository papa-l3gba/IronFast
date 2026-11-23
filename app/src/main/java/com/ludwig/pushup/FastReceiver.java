package com.ludwig.pushup;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

/** Fasting notifications ("Fast started", "Goal reached!") and keeping the fasting widget fresh. */
public class FastReceiver extends BroadcastReceiver {
    static final String CHANNEL = "fasting";
    static final String SOON = "com.ludwig.pushup.FAST_SOON";
    static final String GOAL = "com.ludwig.pushup.FAST_GOAL";
    static final String TICK = "com.ludwig.pushup.FAST_TICK";

    static JSONObject state(Context c) {
        try { return new JSONObject(ReminderReceiver.prefs(c).getString("fast", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    private static PendingIntent pi(Context c, String action, int req, int flags) {
        Intent i = new Intent(c, FastReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, req, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancel(Context c, AlarmManager am, String action, int req) {
        PendingIntent p = pi(c, action, req, PendingIntent.FLAG_NO_CREATE);
        if (p != null) { am.cancel(p); p.cancel(); }
    }

    private static void at(Context c, AlarmManager am, long when, String action, int req) {
        PendingIntent p = pi(c, action, req, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        } catch (Exception e) {
            am.set(AlarmManager.RTC_WAKEUP, when, p);
        }
    }

    /** Called when the page changes the fast, after boot and after each alarm. */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        JSONObject s = state(c);
        long cur = s.optLong("cur", 0), goal = (long) (s.optDouble("g", 16) * 3600000L), now = System.currentTimeMillis();
        boolean notif = s.optBoolean("notify", true);
        cancel(c, am, SOON, 41);
        cancel(c, am, GOAL, 42);
        cancel(c, am, TICK, 43);
        if (cur <= 0) return;
        long end = cur + goal;
        if (notif && end > now) at(c, am, end, GOAL, 42);
        // Redraw the widget ring every 15 minutes while fasting.
        am.setInexactRepeating(AlarmManager.RTC, now + AlarmManager.INTERVAL_FIFTEEN_MINUTES, AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                pi(c, TICK, 43, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static String hours(double g) {
        long d = (long) Math.floor(g / 24);
        double h = g - d * 24;
        String hs = h == Math.floor(h) ? String.valueOf((long) h) : String.valueOf(h);
        if (d == 0) return hs + " hours";
        return d + (d == 1 ? " day" : " days") + (h > 0 ? " " + hs + "h" : "");
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        FastWidget.updateAll(c);
        if (TICK.equals(a) || a == null) return;
        JSONObject s = state(c);
        long cur = s.optLong("cur", 0);
        if (cur <= 0) return;
        double g = s.optDouble("g", 16);
        if (!GOAL.equals(a)) return;
        notifyNow(c, 42, "Goal reached!", "You fasted " + hours(g) + ". Great job! Open the app to end your fast.");
    }

    /** Right away when a fast starts (if notifications are on). */
    static void started(Context c, JSONObject s) {
        if (!s.optBoolean("notify", true)) return;
        String end = s.optString("endTxt", "");
        notifyNow(c, 41, "Fast started", "Goal " + hours(s.optDouble("g", 16)) + (end.isEmpty() ? "" : " · ends " + end) + ". You've got this!");
    }

    static void notifyNow(Context c, int id, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Fasting", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Tells you when your fast starts and when you reach your goal");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        PendingIntent pi = PendingIntent.getActivity(c, 44, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(0xFF22C55E)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(id, b.build()); } catch (Exception ignored) { }
    }
}
