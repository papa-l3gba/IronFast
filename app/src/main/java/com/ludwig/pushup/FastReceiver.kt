package com.ludwig.pushup

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.bool
import com.ludwig.pushup.data.long
import com.ludwig.pushup.data.num
import com.ludwig.pushup.data.obj
import com.ludwig.pushup.data.parseJson
import kotlinx.serialization.json.JsonObject

/** Fasting notifications ("Fast started", "Goal reached!") and keeping the fasting widget fresh. */
class FastReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val a = intent.action
        FastWidget.updateAll(c)
        if (a != GOAL) return
        val s = state(c)
        if ((s.long("cur") ?: 0) <= 0) return
        val g = s.num("g") ?: 16.0
        notifyNow(c, 42, "Goal reached!", "You fasted " + Fmt.goalLong(g) + ". Great job! Open the app to end your fast.")
    }

    companion object {
        const val CHANNEL = "fasting"
        const val SOON = "com.ludwig.pushup.FAST_SOON"
        const val GOAL = "com.ludwig.pushup.FAST_GOAL"
        const val TICK = "com.ludwig.pushup.FAST_TICK"

        /** {cur, g, notify, started, endTxt} as last saved by the app */
        fun state(c: Context): JsonObject = parseJson(Prefs.of(c).getString("fast", "{}")).obj ?: JsonObject(emptyMap())

        private fun pi(c: Context, action: String, req: Int, flags: Int): PendingIntent? =
            PendingIntent.getBroadcast(c, req, Intent(c, FastReceiver::class.java).setAction(action), flags or PendingIntent.FLAG_IMMUTABLE)

        private fun cancel(c: Context, am: AlarmManager, action: String, req: Int) {
            pi(c, action, req, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
        }

        /** Save the fast for the alarms and the widget, then set up the alarms. */
        fun save(c: Context, json: String, started: Boolean, goalHours: Double, endTxt: String) {
            Prefs.of(c).edit().putString("fast", json).apply()
            schedule(c)
            FastWidget.updateAll(c)
            if (started && (parseJson(json).obj?.bool("notify") != false)) {
                notifyNow(c, 41, "Fast started", "Goal " + Fmt.goalLong(goalHours) + (if (endTxt.isEmpty()) "" else " · ends $endTxt") + ". You've got this!")
            }
        }

        /** Called when the fast changes, after boot and after each alarm. */
        fun schedule(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val s = state(c)
            val cur = s.long("cur") ?: 0
            val goal = ((s.num("g") ?: 16.0) * 3_600_000L).toLong()
            val now = System.currentTimeMillis()
            val notif = s.bool("notify") ?: true
            cancel(c, am, SOON, 41); cancel(c, am, GOAL, 42); cancel(c, am, TICK, 43)
            if (cur <= 0) return
            val end = cur + goal
            if (notif && end > now) pi(c, GOAL, 42, PendingIntent.FLAG_UPDATE_CURRENT)?.let { AlertReceiver.exact(am, end, it) }
            // Redraw the widget ring every 15 minutes while fasting.
            pi(c, TICK, 43, PendingIntent.FLAG_UPDATE_CURRENT)?.let {
                am.setInexactRepeating(AlarmManager.RTC, now + AlarmManager.INTERVAL_FIFTEEN_MINUTES, AlarmManager.INTERVAL_FIFTEEN_MINUTES, it)
            }
        }

        fun notifyNow(c: Context, id: Int, title: String, text: String) {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Fasting", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Tells you when your fast starts and when you reach your goal"
                        enableVibration(true)
                    },
                )
            }
            val b = Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setColor(0xFF22C55E.toInt())
                .setContentIntent(WorkoutService.openApp(c, 44))
                .setAutoCancel(true)
            runCatching { nm.notify(id, b.build()) }
        }

    }
}
