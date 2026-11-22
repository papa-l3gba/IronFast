package com.ludwig.pushup;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONObject;

/**
 * Shows the running workout as a media-style player on the lock screen and in the notification shade,
 * with Pause/Resume and Skip (set done / skip rest) buttons. The page sends its state; this service only shows it,
 * and switches to the "after" state on its own when a countdown ends while the app is hidden.
 */
public class WorkoutService extends Service {
    static final String CHANNEL = "workout";
    static final int NOTIF_ID = 2;
    static final String A_PAUSE = "com.ludwig.pushup.PAUSE", A_SKIP = "com.ludwig.pushup.SKIP";

    private static WorkoutService inst;
    private static String last = "";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MediaSession ms;
    private String exName = "", title = "", text = "", skip = "Skip", big = "";
    private String aTitle = "", aText = "", aSkip = "";
    private int color = 0xff3b9bff;
    private boolean paused;
    private long startAt, dur, pos; // startAt = wall-clock start of the current phase; dur = countdown length (0 = counts up)
    private final Runnable rerender = new Runnable() { public void run() { render(); } };

    /** Called from the page (any thread) with the workout state as JSON. */
    static void update(final Context c, final String json) {
        final Context app = c.getApplicationContext();
        MAIN.post(new Runnable() {
            public void run() {
                boolean on = false;
                try { on = new JSONObject(json).optBoolean("on", false); } catch (Exception ignored) { }
                if (!on) {
                    last = "";
                    if (inst != null) inst.stopSelf();
                    return;
                }
                last = json;
                if (inst != null) { inst.apply(json); return; }
                try {
                    Intent i = new Intent(app, WorkoutService.class);
                    if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i); else app.startService(i);
                } catch (Exception ignored) { }
            }
        });
    }

    /** Rest alarm went off: refresh so the lock screen shows the next set. */
    static void refresh() {
        MAIN.post(new Runnable() { public void run() { if (inst != null) inst.render(); } });
    }

    static void stop(Context c) {
        last = "";
        MAIN.post(new Runnable() { public void run() { if (inst != null) inst.stopSelf(); } });
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        ensureChannel();
        ms = new MediaSession(this, "PumpItUp");
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { MainActivity.mediaAction("play"); }
            @Override public void onPause() { MainActivity.mediaAction("pause"); }
            @Override public void onSkipToNext() { MainActivity.mediaAction("skip"); }
            @Override public void onStop() { MainActivity.mediaAction("pause"); }
        });
        ms.setSessionActivity(openApp());
        ms.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (A_PAUSE.equals(a)) MainActivity.mediaAction("toggle");
        else if (A_SKIP.equals(a)) MainActivity.mediaAction("skip");
        if (last.isEmpty()) {
            // Nothing to show (workout ended). Still must go foreground once before stopping when started that way.
            goForeground((Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this))
                    .setSmallIcon(R.drawable.ic_stat).setContentTitle("Workout").build());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (a == null) apply(last); else render();
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) { stopSelf(); }

    @Override
    public void onDestroy() {
        MAIN.removeCallbacks(rerender);
        if (inst == this) inst = null;
        try { ms.setActive(false); ms.release(); } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE); else stopForeground(true);
        super.onDestroy();
    }

    private void apply(String json) {
        try {
            JSONObject o = new JSONObject(json);
            exName = o.optString("ex", "");
            title = o.optString("title", "");
            text = o.optString("text", "");
            skip = o.optString("skip", "Skip");
            big = o.optString("big", "");
            try { color = Color.parseColor(o.optString("color", "#3b9bff")); } catch (Exception e) { color = 0xff3b9bff; }
            paused = o.optBoolean("paused", false);
            pos = Math.max(0, o.optLong("pos", 0));
            dur = Math.max(0, o.optLong("dur", 0));
            startAt = System.currentTimeMillis() - pos;
            JSONObject af = o.optJSONObject("after");
            aTitle = af == null ? "" : af.optString("title", "");
            aText = af == null ? "" : af.optString("text", "");
            aSkip = af == null ? "" : af.optString("skip", "");
        } catch (Exception ignored) { }
        render();
    }

    private void render() {
        MAIN.removeCallbacks(rerender);
        long now = System.currentTimeMillis();
        // Countdown finished while the app was hidden: move on to what comes next (e.g. rest -> next set).
        if (!paused && dur > 0 && now >= startAt + dur && !aTitle.isEmpty()) {
            startAt = startAt + dur;
            dur = 0;
            title = aTitle; text = aText; skip = aSkip.isEmpty() ? skip : aSkip;
            aTitle = ""; aText = ""; aSkip = "";
        }
        long elapsed = paused ? pos : Math.max(0, now - startAt);
        if (paused) startAt = now - pos; // keep the frozen position if we re-render while paused
        long endAt = startAt + dur;

        Bitmap art = art();
        MediaMetadata.Builder md = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, (paused ? "Paused · " : "") + title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, text)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, exName)
                .putBitmap(MediaMetadata.METADATA_KEY_ART, art)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        if (dur > 0) md.putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
        ms.setMetadata(md.build());
        ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT)
                .setState(paused ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_PLAYING,
                        dur > 0 ? Math.min(elapsed, dur) : elapsed, paused ? 0f : 1f, SystemClock.elapsedRealtime())
                .build());

        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle((paused ? "Paused · " : "") + title)
                .setContentText(text)
                .setSubText(exName)
                .setLargeIcon(art)
                .setColor(color)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setContentIntent(openApp())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, paused ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause),
                        paused ? "Resume" : "Pause", action(A_PAUSE, 11)).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_media_next), skip, action(A_SKIP, 12)).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1));
        if (!paused) {
            // Live clock on the notification: counts down during rest / get ready, counts up during a set.
            b.setShowWhen(true).setUsesChronometer(true).setWhen(dur > 0 ? endAt : startAt);
            if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(dur > 0);
        } else {
            b.setShowWhen(false);
        }
        goForeground(b.build());

        if (!paused && dur > 0 && !aTitle.isEmpty()) MAIN.postDelayed(rerender, Math.max(50, endAt - now + 50));
    }

    private void goForeground(Notification n) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTIF_ID, n);
        } catch (Exception e) {
            try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTIF_ID, n); } catch (Exception ignored) { }
        }
    }

    /** Square picture for the player: the exercise colour with the set number, e.g. "2/4". */
    private Bitmap art() {
        int s = 320;
        Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        c.drawColor(Color.BLACK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setAlpha(70);
        c.drawCircle(s / 2f, s / 2f, s * 0.42f, p);
        p.setAlpha(255);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.06f);
        c.drawCircle(s / 2f, s / 2f, s * 0.38f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(s * 0.24f);
        c.drawText(big, s / 2f, s / 2f + s * 0.06f, p);
        p.setFakeBoldText(false);
        p.setTextSize(s * 0.075f);
        p.setColor(0xffbbbbc4);
        c.drawText("SET", s / 2f, s / 2f - s * 0.14f, p);
        return bm;
    }

    private PendingIntent openApp() {
        Intent open = new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return PendingIntent.getActivity(this, 10, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent action(String a, int req) {
        Intent i = new Intent(this, WorkoutService.class).setAction(a);
        return PendingIntent.getService(this, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Workout on lock screen", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Shows your current exercise, set and rest time with pause and skip buttons");
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }
}
