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
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, views(c));
    }

    static RemoteViews views(Context c) {
        String last = "";
        int streak = 0, push = 0, bench = 0, db = 0;
        try {
            JSONObject s = new JSONObject(ReminderReceiver.prefs(c).getString("stats", "{}"));
            last = s.optString("last", "");
            streak = s.optInt("streak", 0);
            JSONObject d = s.optJSONObject("day");
            if (d != null) { push = d.optInt("push"); bench = d.optInt("bench"); db = d.optInt("db"); }
        } catch (Exception ignored) { }
        String today = day(0), yesterday = day(-1);
        boolean isToday = today.equals(last);
        if (!isToday) { push = 0; bench = 0; db = 0; }
        if (!isToday && !yesterday.equals(last)) streak = 0; // streak broken

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_total, String.valueOf(push + bench + db));
        v.setTextViewText(R.id.w_streak, streak > 0 ? "🔥 " + streak + "-day streak" : "Start a streak today");
        StringBuilder sb = new StringBuilder();
        if (push > 0) sb.append("Push-ups ").append(push);
        if (bench > 0) sb.append(sb.length() > 0 ? " · " : "").append("Bench ").append(bench);
        if (db > 0) sb.append(sb.length() > 0 ? " · " : "").append("Dumbbell ").append(db);
        v.setTextViewText(R.id.w_break, sb.length() > 0 ? sb.toString() : "No reps yet today");
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        v.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(c, 30, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
