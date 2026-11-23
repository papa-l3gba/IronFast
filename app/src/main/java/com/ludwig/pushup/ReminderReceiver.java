package com.ludwig.pushup;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.util.Calendar;

/** Daily "time to train" notification at the time picked in the app. Skipped on days you already trained. */
public class ReminderReceiver extends BroadcastReceiver {
    static final String PREFS = "pumpitup";
    static final String CHANNEL = "reminder";
    static final String ACTION = "com.ludwig.pushup.REMIND";
    static final int NOTIF_ID = 3;
    private static final int REQ = 21;

    /** Display name for an exercise id; custom exercises carry their name in stats.names. */
    static String name(JSONObject names, String x, boolean shortName) {
        if ("push".equals(x)) return "Push-ups";
        if ("bench".equals(x)) return shortName ? "Bench" : "Bench press";
        if ("db".equals(x)) return "Dumbbell";
        String n = names != null ? names.optString(x, "") : "";
        return n.length() > 0 ? n : "Workout";
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION);
        PendingIntent pi = PendingIntent.getBroadcast(c, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("rem_on", false)) return;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, p.getInt("rem_h", 18));
        cal.set(Calendar.MINUTE, p.getInt("rem_m", 0));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 60000) cal.add(Calendar.DAY_OF_YEAR, 1);
        long at = cal.getTimeInMillis();
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        try { FastReceiver.schedule(c); FastWidget.updateAll(c); } catch (Exception ignored) { }
        schedule(c); // boot, app update, or the reminder itself: set up the next one
        WidgetProvider.updateAll(c);
        if (!ACTION.equals(a)) return;

        String today = WidgetProvider.day(0), yesterday = WidgetProvider.day(-1);
        String last = "";
        int streak = 0;
        String todo = null; // today's planned exercises not done yet, when a weekly plan is set
        try {
            JSONObject s = new JSONObject(prefs(c).getString("stats", "{}"));
            last = s.optString("last", "");
            streak = s.optInt("streak", 0);
            org.json.JSONArray plan = s.optJSONArray("plan");
            if (plan != null && plan.length() == 7) {
                int wd = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
                org.json.JSONArray p = plan.optJSONArray(wd);
                if (p == null || p.length() == 0) return; // rest day
                JSONObject day = s.optJSONObject("day");
                JSONObject names = s.optJSONObject("names");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < p.length(); i++) {
                    String x = p.optString(i);
                    boolean done = today.equals(last) && day != null && day.optInt(x) > 0;
                    if (done) continue;
                    if (sb.length() > 0) sb.append(" + ");
                    sb.append(name(names, x, false));
                }
                if (sb.length() == 0) return; // today's plan already done
                todo = sb.toString();
            }
        } catch (Exception ignored) { }
        if (todo == null && today.equals(last)) return; // already trained today

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Reminds you to work out at the time you picked");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        PendingIntent pi = PendingIntent.getActivity(c, 22, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = todo != null ? "Today's plan: " + todo
                : yesterday.equals(last) && streak > 0
                ? "Keep your " + streak + "-day streak going!"
                : "A few sets today? Push-ups, bench press or dumbbells.";
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Time to pump it up 💪")
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER);
        nm.notify(NOTIF_ID, b.build());
    }
}
