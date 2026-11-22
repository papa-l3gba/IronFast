package com.ludwig.pushup;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Home screen widget: reps done today (all exercises) and the day streak. */
public class WidgetProvider extends AppWidgetProvider {

    static String day(int offset) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offset);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            if (m == null) return;
            int[] ids = m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class));
            if (ids != null && ids.length > 0) m.updateAppWidget(ids, views(c));
        } catch (Exception ignored) { }
    }

    @Override
    public void onUpdate(final Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, views(c));
        // Every so often (about every 30 min): read the step counter once so the widget's steps stay fresh.
        if (!ReminderReceiver.prefs(c).getBoolean("hc_on", false) || !HealthBridge.hasAct(c)) return;
        final android.hardware.Sensor s = HealthBridge.sensor(c);
        if (s == null) return;
        final android.hardware.SensorManager sm = (android.hardware.SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        final PendingResult pr = goAsync();
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final boolean[] done = {false};
        final android.hardware.SensorEventListener l = new android.hardware.SensorEventListener() {
            public void onSensorChanged(android.hardware.SensorEvent e) {
                if (done[0]) return;
                done[0] = true;
                HealthBridge.counted(c, e.values[0]);
                sm.unregisterListener(this);
                AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c, WidgetProvider.class), views(c));
                pr.finish();
            }
            public void onAccuracyChanged(android.hardware.Sensor x, int a) { }
        };
        try {
            sm.registerListener(l, s, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
            h.postDelayed(new Runnable() {
                public void run() { if (!done[0]) { done[0] = true; sm.unregisterListener(l); pr.finish(); } }
            }, 8000);
        } catch (Exception e) { pr.finish(); }
    }

    static RemoteViews views(Context c) {
        String last = "";
        int streak = 0, total = 0;
        StringBuilder sb = new StringBuilder();
        String today = day(0), yesterday = day(-1);
        try {
            JSONObject s = new JSONObject(ReminderReceiver.prefs(c).getString("stats", "{}"));
            last = s.optString("last", "");
            streak = s.optInt("streak", 0);
            JSONObject d = s.optJSONObject("day");
            JSONObject names = s.optJSONObject("names");
            if (d != null && today.equals(last)) {
                java.util.Iterator<String> it = d.keys();
                while (it.hasNext()) {
                    String x = it.next();
                    int n = d.optInt(x);
                    if (n <= 0) continue;
                    total += n;
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(ReminderReceiver.name(names, x, true)).append(' ').append(n);
                }
            }
        } catch (Exception ignored) { }
        if (!today.equals(last) && !yesterday.equals(last)) streak = 0; // streak broken

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_total, String.valueOf(total));
        v.setTextViewText(R.id.w_streak, streak > 0 ? "🔥 " + streak + "-day streak" : "Start a streak today");
        long steps = HealthBridge.shownToday(c);
        v.setTextViewText(R.id.w_steps, steps >= 0 ? "👟 " + String.format(Locale.US, "%,d", steps) + " steps" : "");
        v.setViewVisibility(R.id.w_steps, steps >= 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setTextViewText(R.id.w_break, sb.length() > 0 ? sb.toString() : "No reps yet today");
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        v.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(c, 30, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
