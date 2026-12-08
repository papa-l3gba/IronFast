package com.ludwig.pushup

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import com.ludwig.pushup.data.int
import com.ludwig.pushup.data.obj
import com.ludwig.pushup.data.parseJson
import com.ludwig.pushup.data.str
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.util.Locale

/** Home screen widget: reps done today (all exercises) and the day streak. */
class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        runCatching { m.updateAppWidget(ids, views(c)) }
        // About every 30 min: read the step counter once so the widget's steps stay fresh.
        if (!Prefs.of(c).getBoolean("hc_on", false) || !StepCounter.hasPermission(c)) return
        val s = StepCounter.sensor(c) ?: return
        val sm = c.getSystemService(SensorManager::class.java) ?: return
        val pr = goAsync()
        var done = false
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (done) return
                done = true
                StepCounter.counted(c, e.values[0])
                sm.unregisterListener(this)
                runCatching { AppWidgetManager.getInstance(c).updateAppWidget(ComponentName(c, WidgetProvider::class.java), views(c)) }
                pr.finish()
            }

            override fun onAccuracyChanged(x: Sensor?, a: Int) {}
        }
        try {
            sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL)
            Handler(Looper.getMainLooper()).postDelayed({ if (!done) { done = true; sm.unregisterListener(l); pr.finish() } }, 8000)
        } catch (_: Exception) {
            pr.finish()
        }
    }

    companion object {
        fun day(offset: Long): String = LocalDate.now().plusDays(offset).toString()

        /** Display name for an exercise id; your own exercises carry their name in stats.names. */
        fun name(names: JsonObject?, x: String, short: Boolean): String = when (x) {
            "push" -> "Push-ups"
            "bench" -> if (short) "Bench" else "Bench press"
            "db" -> "Dumbbell"
            else -> names?.str(x)?.takeIf { it.isNotEmpty() } ?: "Workout"
        }

        fun stats(c: Context): JsonObject = parseJson(Prefs.of(c).getString("stats", "{}")).obj ?: JsonObject(emptyMap())

        fun updateAll(c: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(c) ?: return
                val ids = m.getAppWidgetIds(ComponentName(c, WidgetProvider::class.java))
                if (ids != null && ids.isNotEmpty()) m.updateAppWidget(ids, views(c))
            }
        }

        fun views(c: Context): RemoteViews {
            val today = day(0); val yesterday = day(-1)
            val s = stats(c)
            val last = s.str("last") ?: ""
            var streak = s.int("streak") ?: 0
            var total = 0
            val sb = StringBuilder()
            val d = s["day"].obj
            val names = s["names"].obj
            if (d != null && today == last) {
                for (x in d.keys) {
                    val n = d.int(x) ?: 0
                    if (n <= 0) continue
                    total += n
                    if (sb.isNotEmpty()) sb.append(" · ")
                    sb.append(name(names, x, true)).append(' ').append(n)
                }
            }
            if (today != last && yesterday != last) streak = 0 // streak broken
            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setTextViewText(R.id.w_total, total.toString())
            v.setTextViewText(R.id.w_streak, if (streak > 0) "🔥 $streak-day streak" else "Start a streak today")
            val steps = StepCounter.shownToday(c)
            v.setTextViewText(R.id.w_steps, if (steps >= 0) "👟 " + String.format(Locale.US, "%,d", steps) + " steps" else "")
            v.setViewVisibility(R.id.w_steps, if (steps >= 0) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.w_break, if (sb.isNotEmpty()) sb.toString() else "No reps yet today")
            v.setOnClickPendingIntent(R.id.w_root, WorkoutService.openApp(c, 30))
            return v
        }
    }
}
