package com.ludwig.pushup

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.ludwig.pushup.data.long
import com.ludwig.pushup.data.num

/** Home screen widget for fasting: green ring, live time and time left. Tap to open the app. */
class FastWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        runCatching { m.updateAppWidget(ids, views(c)) }
    }

    companion object {
        fun updateAll(c: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(c) ?: return
                val ids = m.getAppWidgetIds(ComponentName(c, FastWidget::class.java))
                if (ids != null && ids.isNotEmpty()) m.updateAppWidget(ids, views(c))
            }
        }

        private fun ring(f: Float): Bitmap {
            val n = 240
            val w = 22f
            val pad = w / 2 + 6
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            val r = RectF(pad, pad, n - pad, n - pad)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; color = 0x5514532D }
            cv.drawArc(r, 0f, 360f, false, p)
            if (f > 0) {
                p.shader = LinearGradient(0f, 0f, n.toFloat(), n.toFloat(), 0xFF15803D.toInt(), 0xFF4ADE80.toInt(), Shader.TileMode.CLAMP)
                cv.drawArc(r, -90f, maxOf(2f, minOf(1f, f) * 360f), false, p)
            }
            return b
        }

        private fun dur(ms: Long): String {
            val m = (ms / 60000).coerceAtLeast(0)
            val d = m / 1440
            val h = (m / 60) % 24
            return if (d > 0) "${d}d ${h}h" else "${m / 60}h ${m % 60}m"
        }

        fun views(c: Context): RemoteViews {
            val s = FastReceiver.state(c)
            val cur = s.long("cur") ?: 0
            val now = System.currentTimeMillis()
            val goal = ((s.num("g") ?: 16.0) * 3_600_000L).toLong()
            val v = RemoteViews(c.packageName, R.layout.widget_fast)
            if (cur > 0) {
                val el = (now - cur).coerceAtLeast(0)
                v.setImageViewBitmap(R.id.f_ring, ring(if (goal > 0) el.toFloat() / goal else 0f))
                v.setChronometer(R.id.f_time, SystemClock.elapsedRealtime() - el, null, true)
                v.setViewVisibility(R.id.f_time, View.VISIBLE)
                v.setViewVisibility(R.id.f_idle, View.GONE)
                v.setTextViewText(R.id.f_label, if (el >= goal) "GOAL REACHED" else "FASTING")
                v.setTextViewText(R.id.f_left, if (el >= goal) "+" + dur(el - goal) + " over goal" else dur(goal - el) + " left")
            } else {
                v.setImageViewBitmap(R.id.f_ring, ring(0f))
                v.setViewVisibility(R.id.f_time, View.GONE)
                v.setViewVisibility(R.id.f_idle, View.VISIBLE)
                v.setTextViewText(R.id.f_label, "FASTING")
                v.setTextViewText(R.id.f_left, "Tap to start")
            }
            v.setOnClickPendingIntent(R.id.f_root, WorkoutService.openApp(c, 45))
            return v
        }
    }
}
