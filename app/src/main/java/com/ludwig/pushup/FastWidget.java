package com.ludwig.pushup;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Home screen widget for fasting: green ring, live time and time left. Tap to open the app. */
public class FastWidget extends AppWidgetProvider {

    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            if (m == null) return;
            int[] ids = m.getAppWidgetIds(new ComponentName(c, FastWidget.class));
            if (ids != null && ids.length > 0) m.updateAppWidget(ids, views(c));
        } catch (Exception ignored) { }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        try { m.updateAppWidget(ids, views(c)); } catch (Exception ignored) { }
    }

    static Bitmap ring(float f) {
        int n = 240;
        float w = 22, pad = w / 2 + 6;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        RectF r = new RectF(pad, pad, n - pad, n - pad);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x5514532D);
        cv.drawArc(r, 0, 360, false, p);
        if (f > 0) {
            p.setShader(new LinearGradient(0, 0, n, n, 0xFF15803D, 0xFF4ADE80, Shader.TileMode.CLAMP));
            cv.drawArc(r, -90, Math.max(2f, Math.min(1f, f) * 360f), false, p);
        }
        return b;
    }

    static String dur(long ms) {
        long m = Math.max(0, ms / 60000), d = m / 1440, h = (m / 60) % 24;
        if (d > 0) return d + "d " + h + "h";
        return (m / 60) + "h " + (m % 60) + "m";
    }

    static RemoteViews views(Context c) {
        JSONObject s = FastReceiver.state(c);
        long cur = s.optLong("cur", 0), now = System.currentTimeMillis();
        long goal = (long) (s.optDouble("g", 16) * 3600000L);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_fast);
        if (cur > 0) {
            long el = Math.max(0, now - cur);
            v.setImageViewBitmap(R.id.f_ring, ring(goal > 0 ? (float) el / goal : 0));
            v.setChronometer(R.id.f_time, SystemClock.elapsedRealtime() - el, null, true);
            v.setViewVisibility(R.id.f_time, View.VISIBLE);
            v.setViewVisibility(R.id.f_idle, View.GONE);
            v.setTextViewText(R.id.f_label, el >= goal ? "GOAL REACHED" : "FASTING");
            v.setTextViewText(R.id.f_left, el >= goal ? "+" + dur(el - goal) + " over goal" : dur(goal - el) + " left");
        } else {
            v.setImageViewBitmap(R.id.f_ring, ring(0));
            v.setViewVisibility(R.id.f_time, View.GONE);
            v.setViewVisibility(R.id.f_idle, View.VISIBLE);
            v.setTextViewText(R.id.f_label, "FASTING");
            v.setTextViewText(R.id.f_left, "Tap to start");
        }
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        v.setOnClickPendingIntent(R.id.f_root,
                PendingIntent.getActivity(c, 45, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
