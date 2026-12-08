package com.ludwig.pushup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.ludwig.pushup.workout.MediaState

/**
 * Shows the running workout as a media-style player on the lock screen and in the notification shade,
 * with Pause/Resume and Skip (set done / skip rest) buttons. It switches to the "after" state on its own
 * when a countdown ends while the app is hidden.
 */
class WorkoutService : Service() {
    private var ms: MediaSession? = null
    private var st: MediaState? = null
    private var startAt = 0L
    private val rerender = Runnable { render() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        inst = this
        ensureChannel(this)
        ms = MediaSession(this, "IronFast").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = action("play")
                override fun onPause() = action("pause")
                override fun onSkipToNext() = action("skip")
                override fun onStop() = action("pause")
            })
            setSessionActivity(openApp(this@WorkoutService, 10))
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            A_PAUSE -> action("toggle")
            A_SKIP -> action("skip")
        }
        val s = last
        if (s == null) {
            // Nothing to show (workout ended). Must still go foreground once before stopping.
            goForeground(Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle("Workout").build())
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == null) show(s) else render()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()

    override fun onDestroy() {
        MAIN.removeCallbacks(rerender)
        if (inst === this) inst = null
        runCatching { ms?.isActive = false; ms?.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun show(s: MediaState) {
        st = s
        startAt = System.currentTimeMillis() - s.pos.coerceAtLeast(0)
        render()
    }

    private fun render() {
        MAIN.removeCallbacks(rerender)
        var s = st ?: return
        val now = System.currentTimeMillis()
        // Countdown finished while the app was hidden: move on to what comes next (rest -> next set).
        if (!s.paused && s.dur > 0 && now >= startAt + s.dur && s.afterTitle.isNotEmpty()) {
            startAt += s.dur
            s = s.copy(dur = 0, title = s.afterTitle, text = s.afterText, skip = s.afterSkip.ifEmpty { s.skip }, afterTitle = "", afterText = "", afterSkip = "")
            st = s
        }
        if (s.paused) startAt = now - s.pos
        val elapsed = if (s.paused) s.pos else (now - startAt).coerceAtLeast(0)
        val endAt = startAt + s.dur
        val art = art(s)
        val title = (if (s.paused) "Paused · " else "") + s.title
        val session = ms ?: return
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, s.text)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, s.ex)
                .putBitmap(MediaMetadata.METADATA_KEY_ART, art)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .apply { if (s.dur > 0) putLong(MediaMetadata.METADATA_KEY_DURATION, s.dur) }
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT)
                .setState(
                    if (s.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING,
                    if (s.dur > 0) minOf(elapsed, s.dur) else elapsed, if (s.paused) 0f else 1f, SystemClock.elapsedRealtime(),
                ).build(),
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(s.text)
            .setSubText(s.ex)
            .setLargeIcon(art)
            .setColor(s.color)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setContentIntent(openApp(this, 10))
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, if (s.paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause),
                    if (s.paused) "Resume" else "Pause", action(A_PAUSE, 11),
                ).build(),
            )
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_media_next), s.skip, action(A_SKIP, 12)).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1))
        if (!s.paused) {
            // Live clock: counts down during rest / get ready, counts up during a set.
            b.setShowWhen(true).setUsesChronometer(true).setWhen(if (s.dur > 0) endAt else startAt).setChronometerCountDown(s.dur > 0)
        } else b.setShowWhen(false)
        goForeground(b.build())
        if (!s.paused && s.dur > 0 && s.afterTitle.isNotEmpty()) MAIN.postDelayed(rerender, (endAt - now + 50).coerceAtLeast(50))
    }

    private fun goForeground(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(NOTIF_ID, n)
        } catch (_: Exception) {
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, n) }
        }
    }

    /** Square picture for the player: the exercise color with the set number, e.g. "2/4". */
    private fun art(s: MediaState): Bitmap {
        val n = 320
        val bm = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        c.drawColor(Color.BLACK)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = s.color; p.alpha = 70
        c.drawCircle(n / 2f, n / 2f, n * 0.42f, p)
        p.alpha = 255; p.style = Paint.Style.STROKE; p.strokeWidth = n * 0.06f
        c.drawCircle(n / 2f, n / 2f, n * 0.38f, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; p.textSize = n * 0.24f
        c.drawText(s.big, n / 2f, n / 2f + n * 0.06f, p)
        p.isFakeBoldText = false; p.textSize = n * 0.075f; p.color = 0xffbbbbc4.toInt()
        c.drawText("SET", n / 2f, n / 2f - n * 0.14f, p)
        return bm
    }

    private fun action(a: String, req: Int): PendingIntent =
        PendingIntent.getService(this, req, Intent(this, WorkoutService::class.java).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val CHANNEL = "workout"
        const val NOTIF_ID = 2
        const val A_PAUSE = "com.ludwig.pushup.PAUSE"
        const val A_SKIP = "com.ludwig.pushup.SKIP"
        private val MAIN = Handler(Looper.getMainLooper())
        private var inst: WorkoutService? = null
        private var last: MediaState? = null

        private fun action(a: String) {
            MAIN.post { IronApp.ctl?.engine?.media(a) }
        }

        /** Show (or hide, with null) the workout on the lock screen. */
        fun update(c: Context, s: MediaState?) {
            val app = c.applicationContext
            MAIN.post {
                if (s == null) {
                    last = null
                    inst?.stopSelf()
                    return@post
                }
                last = s
                inst?.let { it.show(s); return@post }
                runCatching { app.startForegroundService(Intent(app, WorkoutService::class.java)) }
            }
        }

        /** Rest alarm went off: refresh so the lock screen shows the next set. */
        fun refresh() = MAIN.post { inst?.render() }

        fun stop() {
            last = null
            MAIN.post { inst?.stopSelf() }
        }

        fun ensureChannel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Workout on lock screen", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows your current exercise, set and rest time with pause and skip buttons"
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }

        /** Same intent as the launcher icon, so it brings back the running app instead of starting a new one. */
        fun openApp(c: Context, req: Int): PendingIntent {
            val open = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return PendingIntent.getActivity(c, req, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
