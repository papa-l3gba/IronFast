package com.ludwig.pushup

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.ludwig.pushup.workout.Chime

/** Fires when a rest (or get-ready) countdown ends while the app is in the background or the screen is off. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val title = intent.getStringExtra("title").orEmpty()
        val text = intent.getStringExtra("text").orEmpty()
        ensureChannel(c)
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifEmpty { "Rest over" })
            .setContentText(text)
            .setContentIntent(WorkoutService.openApp(c, 0))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
        val shown = nm.areNotificationsEnabled()
        runCatching { nm.notify(NOTIF_ID, b.build()) }
        WorkoutService.refresh()
        if (title == "Rest over") Chime.play(c)
        // Still buzz if notifications are turned off for the app.
        if (!shown) runCatching {
            @Suppress("DEPRECATION")
            (c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(VibrationEffect.createWaveform(PATTERN, -1))
        }
    }

    companion object {
        const val CHANNEL = "timer"
        const val NOTIF_ID = 1
        private const val REQ = 7
        private val PATTERN = longArrayOf(0, 300, 150, 300, 150, 500)

        fun schedule(c: Context, at: Long, title: String, text: String) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val i = Intent(c, AlertReceiver::class.java).putExtra("title", title).putExtra("text", text)
            val pi = PendingIntent.getBroadcast(c, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            exact(am, at, pi)
        }

        fun cancel(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(c, REQ, Intent(c, AlertReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) { am.cancel(pi); pi.cancel() }
            c.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
        }

        fun exact(am: AlarmManager, at: Long, pi: PendingIntent) {
            try {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } catch (_: Exception) {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }

        fun ensureChannel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Workout timer", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Tells you when rest is over"
                    enableVibration(true)
                    vibrationPattern = PATTERN
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                },
            )
        }
    }
}
