package com.ludwig.pushup

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ludwig.pushup.data.int
import com.ludwig.pushup.data.obj
import com.ludwig.pushup.data.arr
import com.ludwig.pushup.data.asString
import com.ludwig.pushup.data.str
import java.util.Calendar

/** Daily "time to train" notification at the time picked in the app. Skipped on days you already trained. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        runCatching { FastReceiver.schedule(c); FastWidget.updateAll(c) }
        schedule(c) // boot, app update, or the reminder itself: set up the next one
        WidgetProvider.updateAll(c)
        if (intent.action != ACTION) return

        val today = WidgetProvider.day(0); val yesterday = WidgetProvider.day(-1)
        val s = WidgetProvider.stats(c)
        val last = s.str("last") ?: ""
        val streak = s.int("streak") ?: 0
        var todo: String? = null // today's planned exercises not done yet, when a weekly plan is set
        val plan = s["plan"].arr
        if (plan != null && plan.size == 7) {
            val wd = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
            val p = plan[wd].arr
            if (p == null || p.isEmpty()) return // rest day
            val day = s["day"].obj
            val names = s["names"].obj
            val left = p.mapNotNull { it.asString }.filter { x -> !(today == last && (day?.int(x) ?: 0) > 0) }
            if (left.isEmpty()) return // today's plan already done
            todo = left.joinToString(" + ") { WidgetProvider.name(names, it, false) }
        }
        if (todo == null && today == last) return // already trained today

        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Reminds you to work out at the time you picked"
            })
        }
        val text = when {
            todo != null -> "Today's plan: $todo"
            yesterday == last && streak > 0 -> "Keep your $streak-day streak going!"
            else -> "A few sets today? Push-ups, bench press or dumbbells."
        }
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Time to train 💪")
            .setContentText(text)
            .setContentIntent(WorkoutService.openApp(c, 22))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
        runCatching { nm.notify(NOTIF_ID, b.build()) }
    }

    companion object {
        const val CHANNEL = "reminder"
        const val ACTION = "com.ludwig.pushup.REMIND"
        const val NOTIF_ID = 3
        private const val REQ = 21

        fun schedule(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(c, REQ, Intent(c, ReminderReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.cancel(pi)
            val p = Prefs.of(c)
            if (!p.getBoolean("rem_on", false)) return
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, p.getInt("rem_h", 18)); set(Calendar.MINUTE, p.getInt("rem_m", 0))
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= System.currentTimeMillis() + 60000) cal.add(Calendar.DAY_OF_YEAR, 1)
            AlertReceiver.exact(am, cal.timeInMillis, pi)
        }
    }
}
