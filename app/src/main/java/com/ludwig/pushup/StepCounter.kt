package com.ludwig.pushup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import java.time.LocalDate

/**
 * Live steps from the phone's step counter, anchored to Samsung Health's total for today
 * (the step counter only knows "steps since the phone started").
 */
object StepCounter {
    fun hasPermission(c: Context): Boolean = c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun sensor(c: Context): Sensor? = c.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    /** Feed a raw step-counter reading; returns today's steps. */
    fun counted(c: Context, v: Float): Long {
        val p = Prefs.of(c)
        val today = LocalDate.now().toString()
        val ed = p.edit()
        var base = p.getLong("st_base", 0)
        var anchor = p.getFloat("st_anchor", -1f)
        if (today != p.getString("st_day", "")) { // new day: start from zero until Health Connect says more
            base = 0; anchor = v
            ed.putString("st_day", today).putLong("st_base", 0)
        }
        if (anchor < 0 || v < anchor) { // first reading, or the phone restarted
            anchor = v
            base = maxOf(base, p.getLong("st_shown", 0))
            ed.putLong("st_base", base)
        }
        val shown = base + (v - anchor).toLong()
        ed.putFloat("st_anchor", anchor).putFloat("st_last", v).putLong("st_lastT", System.currentTimeMillis()).putLong("st_shown", shown).apply()
        return shown
    }

    /** Health Connect gave today's total: use it as the new base for the live count. */
    fun anchor(c: Context, hcToday: Long) {
        val p = Prefs.of(c)
        val today = LocalDate.now().toString()
        val shown = if (today == p.getString("st_day", "")) p.getLong("st_shown", 0) else 0
        val base = maxOf(hcToday, shown)
        p.edit().putString("st_day", today).putLong("st_base", base).putLong("st_shown", base)
            // Only reuse the last sensor reading if it is fresh; otherwise the next reading becomes the anchor.
            .putFloat("st_anchor", if (System.currentTimeMillis() - p.getLong("st_lastT", 0) < 120000) p.getFloat("st_last", -1f) else -1f)
            .apply()
        WidgetProvider.updateAll(c)
    }

    /** Today's steps as last known, or -1 when there is no count for today. */
    fun shownToday(c: Context): Long {
        val p = Prefs.of(c)
        if (!p.getBoolean("hc_on", false)) return -1
        return if (LocalDate.now().toString() == p.getString("st_day", "")) p.getLong("st_shown", 0) else -1
    }
}
