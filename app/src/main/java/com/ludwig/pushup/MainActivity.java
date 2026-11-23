package com.ludwig.pushup;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView web;
    private DriveSync drive;
    private HealthBridge health;

    void js(final String code) {
        runOnUiThread(new Runnable() { public void run() { if (web != null) web.evaluateJavascript(code, null); } });
    }
    private static final int REQ_PICK = 1;
    private static final int REQ_SAVE = 2;
    private String pending = "";
    private static final String NAME = "PumpItUp-backup.json";
    private static final int REQ_NOTIFY = 3;

    // When the current countdown ends (epoch ms, 0 = none). Set from the page; used to alert while in the background.
    private volatile long alertAt = 0;
    private volatile String alertTitle = "", alertText = "";
    private boolean askedNotify = false;
    private volatile boolean stopped = false, workoutOn = false;
    private static java.lang.ref.WeakReference<MainActivity> host = new java.lang.ref.WeakReference<>(null);

    /** A lock-screen / notification button was pressed: hand it to the page ("play", "pause", "toggle", "skip"). */
    static void mediaAction(final String a) {
        final MainActivity m = host.get();
        if (m == null || m.web == null) return;
        m.runOnUiThread(new Runnable() {
            public void run() { m.web.evaluateJavascript("window.__media&&window.__media('" + a + "')", null); }
        });
    }

    private class Bridge {
        @JavascriptInterface
        public void setAlert(double at, String title, String text) {
            alertAt = (long) at;
            alertTitle = title;
            alertText = text;
            // Changed from the lock screen while the app is hidden: update the system alarm right away.
            if (stopped) {
                if (alertAt > System.currentTimeMillis() + 300) AlertReceiver.schedule(MainActivity.this, alertAt, alertTitle, alertText);
                else AlertReceiver.cancel(MainActivity.this);
            }
        }

        /** Copy of the page's saved data, kept in a file that Android's Google backup includes. */
        @JavascriptInterface
        public void mirror(String json) {
            try {
                File tmp = new File(getFilesDir(), "pumpitup-data.json.tmp");
                FileOutputStream o = new FileOutputStream(tmp);
                o.write(json.getBytes("UTF-8"));
                o.close();
                if (!tmp.renameTo(new File(getFilesDir(), "pumpitup-data.json"))) tmp.delete();
                new android.app.backup.BackupManager(MainActivity.this).dataChanged();
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public String loadMirror() {
            try {
                File f = new File(getFilesDir(), "pumpitup-data.json");
                return f.exists() ? readAll(new FileInputStream(f)) : "";
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public String driveStatus() { return drive.status(); }
        @JavascriptInterface public void driveSignIn() { drive.signIn(); }
        @JavascriptInterface public void driveSignOut() { drive.signOut(); }
        @JavascriptInterface public void driveDownload() { drive.download(); }
        @JavascriptInterface public void driveUpload(String json) { drive.upload(json); }

        @JavascriptInterface public String hcStatus() { return health.status(); }
        @JavascriptInterface public void hcConnect() { health.connect(); }
        @JavascriptInterface public void hcSettings() { health.openSettings(); }
        @JavascriptInterface public void hcRefresh() { health.refresh(); }
        @JavascriptInterface public void hcWorkout(String json) { health.writeWorkout(json); }
        @JavascriptInterface public void hcWater(String json) { health.writeWater(json); }
        /** Opens another app (Samsung Health). Returns false when it is not installed. */
        @JavascriptInterface public boolean openApp(String pkg) {
            final Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            runOnUiThread(new Runnable() { public void run() { try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } } });
            return true;
        }
        @JavascriptInterface public String hcSteps() { return String.valueOf(HealthBridge.shownToday(MainActivity.this)); }

        /** Fasting state from the page: schedules the "2 hours left" / "Goal reached!" alerts and updates the fasting widget. */
        @JavascriptInterface
        public void fast(String json) {
            ReminderReceiver.prefs(MainActivity.this).edit().putString("fast", json).apply();
            FastReceiver.schedule(MainActivity.this);
            FastWidget.updateAll(MainActivity.this);
            try { org.json.JSONObject o = new org.json.JSONObject(json); if (o.optBoolean("started", false)) FastReceiver.started(MainActivity.this, o); } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void ding() { Chime.play(MainActivity.this); }

        @JavascriptInterface
        public void stats(String json) {
            ReminderReceiver.prefs(MainActivity.this).edit().putString("stats", json).apply();
            WidgetProvider.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public String getReminder() {
            android.content.SharedPreferences p = ReminderReceiver.prefs(MainActivity.this);
            return "{\"on\":" + p.getBoolean("rem_on", false) + ",\"h\":" + p.getInt("rem_h", 18) + ",\"m\":" + p.getInt("rem_m", 0) + "}";
        }

        @JavascriptInterface
        public void setReminder(boolean on, int h, int m) {
            ReminderReceiver.prefs(MainActivity.this).edit().putBoolean("rem_on", on).putInt("rem_h", h).putInt("rem_m", m).apply();
            ReminderReceiver.schedule(MainActivity.this);
        }

        @JavascriptInterface
        public void media(String json) {
            try { workoutOn = new JSONObject(json).optBoolean("on", false); } catch (Exception e) { workoutOn = false; }
            WorkoutService.update(MainActivity.this, json);
        }

        @JavascriptInterface
        public void askNotify() {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (Build.VERSION.SDK_INT >= 33 && !askedNotify
                            && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                        askedNotify = true;
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
                    }
                }
            });
        }

        @JavascriptInterface
        public void save(final String json, final boolean force) {
            final int res = write(json, force);
            runOnUiThread(new Runnable() {
                public void run() { web.evaluateJavascript("window.__backupDone&&window.__backupDone(" + res + ")", null); }
            });
        }

        @JavascriptInterface
        public void export(final String json) {
            pending = json;
            runOnUiThread(new Runnable() {
                public void run() {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, NAME);
                    startActivityForResult(i, REQ_SAVE);
                }
            });
        }

        @JavascriptInterface
        public void pick() {
            runOnUiThread(new Runnable() {
                public void run() {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_PICK);
                }
            });
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    private static long totalOf(String json) {
        try { return new JSONObject(json).optLong("total", 0); } catch (Exception e) { return 0; }
    }

    private static boolean canWrite(ContentResolver r, Uri u) {
        try {
            android.os.ParcelFileDescriptor fd = r.openFileDescriptor(u, "rw");
            if (fd == null) return false;
            fd.close();
            return true;
        } catch (Exception e) { return false; }
    }

    /** Remove extra backup copies this app made, but only ones that hold no more push-ups than the backup just saved. */
    private static void cleanUp(ContentResolver r, java.util.List<Uri> extras, long keptTotal) {
        for (Uri u : extras) {
            try {
                InputStream in = r.openInputStream(u);
                if (in == null) continue;
                if (totalOf(readAll(in)) <= keptTotal) r.delete(u, null, null);
            } catch (Exception ignored) { }
        }
    }

    /** 1 = saved, 2 = skipped (existing backup has more push-ups), 0 = failed */
    private int write(String json, boolean force) {
        try {
            byte[] data = json.getBytes("UTF-8");
            long newTotal = totalOf(json);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver r = getContentResolver();
                Uri col = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                Uri target = null;
                java.util.ArrayList<Uri> extras = new java.util.ArrayList<>();
                // Match "PumpItUp-backup.json" and the copies Android names "PumpItUp-backup (1).json" etc.
                // Newest first, so we keep writing to the same file instead of making a new one every set.
                Cursor c = r.query(col, new String[]{MediaStore.MediaColumns._ID},
                        MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", new String[]{"PumpItUp-backup%.json"},
                        MediaStore.MediaColumns.DATE_MODIFIED + " DESC");
                if (c != null) {
                    try {
                        while (c.moveToNext()) {
                            Uri u = ContentUris.withAppendedId(col, c.getLong(0));
                            if (target == null && canWrite(r, u)) target = u; else extras.add(u);
                        }
                    } finally { c.close(); }
                }
                if (target != null) {
                    try {
                        if (!force) {
                            InputStream in = r.openInputStream(target);
                            if (in != null && totalOf(readAll(in)) > newTotal) return 2;
                        }
                        OutputStream o = r.openOutputStream(target, "wt");
                        o.write(data); o.close();
                        cleanUp(r, extras, newTotal);
                        return 1;
                    } catch (Exception e) { target = null; }
                }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, NAME);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                target = r.insert(col, v);
                if (target == null) return 0;
                OutputStream o = r.openOutputStream(target, "wt");
                o.write(data); o.close();
                cleanUp(r, extras, newTotal);
                return 1;
            } else {
                File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                d.mkdirs();
                File f = new File(d, NAME);
                if (!force && f.exists() && totalOf(readAll(new FileInputStream(f))) > newTotal) return 2;
                FileOutputStream o = new FileOutputStream(f);
                o.write(data); o.close();
                return 1;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        drive = new DriveSync(this);
        health = new HealthBridge(this);
        web.addJavascriptInterface(new Bridge(), "Android");
        host = new java.lang.ref.WeakReference<>(this);
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        AlertReceiver.ensureChannel(this);
        ReminderReceiver.schedule(this);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == DriveSync.REQ_AUTH) { drive.onResult(res, data); return; }
        if (req == REQ_SAVE) {
            int ok = 0;
            if (res == RESULT_OK && data != null && data.getData() != null) {
                try {
                    OutputStream o = getContentResolver().openOutputStream(data.getData(), "wt");
                    o.write(pending.getBytes("UTF-8")); o.close();
                    ok = 3;
                } catch (Exception e) { ok = 0; }
            } else { ok = 4; }
            web.evaluateJavascript("window.__backupDone&&window.__backupDone(" + ok + ")", null);
            return;
        }
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                String text = readAll(getContentResolver().openInputStream(data.getData()));
                web.evaluateJavascript("window.__restore&&window.__restore(" + JSONObject.quote(text) + ")", null);
            } catch (Exception e) {
                web.evaluateJavascript("window.__restore&&window.__restore('')", null);
            }
        }
    }

    // During a workout, Back just hides the app so the workout keeps going on the lock screen.
    // Back first closes an open screen (Progress, Settings, a pop-up) inside the page.
    @Override public void onBackPressed() {
        if (web == null) { if (workoutOn) moveTaskToBack(true); else finish(); return; }
        web.evaluateJavascript("(window.__back&&window.__back())?1:0", new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if ("1".equals(v)) return;
                if (workoutOn) moveTaskToBack(true); else finish();
            }
        });
    }

    @Override protected void onDestroy() {
        if (host.get() == this) host = new java.lang.ref.WeakReference<>(null);
        WorkoutService.stop(this);
        super.onDestroy();
    }
    @Override protected void onPause() { super.onPause(); web.onPause(); health.stop(); }
    @Override protected void onResume() {
        super.onResume(); web.onResume();
        health.start();
        if (ReminderReceiver.prefs(this).getBoolean("hc_on", false)) health.refresh();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == HealthBridge.REQ_HEALTH || req == HealthBridge.REQ_ACT) health.onPermissions(req);
    }

    // App hidden or screen off: hand the countdown to the system so it still alerts on time.
    @Override protected void onStop() {
        super.onStop();
        stopped = true;
        if (alertAt > System.currentTimeMillis() + 300) AlertReceiver.schedule(this, alertAt, alertTitle, alertText);
    }

    // Back in view: the page catches up from the clock and beeps itself, so drop the system alert.
    @Override protected void onStart() {
        super.onStart();
        stopped = false;
        AlertReceiver.cancel(this);
    }
}
