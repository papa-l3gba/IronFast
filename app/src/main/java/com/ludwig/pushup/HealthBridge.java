package com.ludwig.pushup;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Samsung Health / Health Connect link (Android 14+ built-in Health Connect).
 * Reads steps, body weight and heart rate; writes finished workouts as exercise sessions.
 * Live steps come from the phone's step counter while the app is open, anchored to the Health Connect total.
 */
public class HealthBridge implements SensorEventListener {
    static final int REQ_HEALTH = 40, REQ_ACT = 41;
    static final String P_STEPS = "android.permission.health.READ_STEPS";
    static final String P_WEIGHT = "android.permission.health.READ_WEIGHT";
    static final String P_HR = "android.permission.health.READ_HEART_RATE";
    static final String P_EXERCISE = "android.permission.health.WRITE_EXERCISE";
    static final String P_DIST = "android.permission.health.READ_DISTANCE";
    static final String P_RDEX = "android.permission.health.READ_EXERCISE";
    static final String P_WATER = "android.permission.health.WRITE_HYDRATION";
    static final String P_ACT = "android.permission.ACTIVITY_RECOGNITION";
    static final String[] HEALTH = {P_STEPS, P_WEIGHT, P_HR, P_EXERCISE, P_DIST, P_RDEX, P_WATER};

    private final MainActivity a;
    private boolean listening = false;
    private long lastWidget = 0;

    HealthBridge(MainActivity a) { this.a = a; }

    static boolean supported() { return Build.VERSION.SDK_INT >= 34; }

    private static boolean has(Context c, String p) {
        return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasAct(Context c) { return Build.VERSION.SDK_INT < 29 || has(c, P_ACT); }

    String status() {
        try {
            JSONObject o = new JSONObject();
            o.put("sup", supported());
            int n = 0;
            if (supported()) for (String p : HEALTH) if (has(a, p)) n++;
            o.put("granted", n);
            o.put("all", HEALTH.length);
            o.put("steps", supported() && has(a, P_STEPS));
            o.put("write", supported() && has(a, P_EXERCISE));
            o.put("water", supported() && has(a, P_WATER));
            o.put("walk", supported() && has(a, P_DIST) && has(a, P_RDEX));
            o.put("act", hasAct(a));
            o.put("sensor", sensor(a) != null);
            o.put("live", shownToday(a));
            return o.toString();
        } catch (Exception e) { return "{\"sup\":false}"; }
    }

    /** One tap: ask for the Health Connect permissions, then the step counter permission. */
    void connect() {
        a.runOnUiThread(new Runnable() {
            public void run() {
                if (supported()) a.requestPermissions(HEALTH, REQ_HEALTH);
                else askActivity();
            }
        });
    }

    void askActivity() {
        if (Build.VERSION.SDK_INT >= 29 && !has(a, P_ACT)) a.requestPermissions(new String[]{P_ACT}, REQ_ACT);
        else afterPermissions();
    }

    void onPermissions(int req) {
        if (req == REQ_HEALTH) { askActivity(); return; }
        afterPermissions();
    }

    private void afterPermissions() {
        prefs(a).edit().putBoolean("hc_on", true).apply();
        start();
        a.js("window.__hc&&window.__hc('perm'," + JSONObject.quote(status()) + ")");
        refresh();
    }

    /** Opens Health Connect's page for this app (used when the permission popup no longer shows). */
    void openSettings() {
        a.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    Intent i = new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS");
                    i.putExtra(Intent.EXTRA_PACKAGE_NAME, a.getPackageName());
                    a.startActivity(i);
                } catch (Exception e) {
                    try { a.startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")); }
                    catch (Exception ignored) { }
                }
            }
        });
    }

    // ---------- reading ----------

    void refresh() {
        if (!supported()) return;
        try { Api.read(this); } catch (Throwable t) { send(new JSONObject(), "read failed"); }
    }

    void send(JSONObject data, String err) {
        try {
            if (err != null) data.put("err", err);
            data.put("status", new JSONObject(status()));
            data.put("live", shownToday(a));
        } catch (Exception ignored) { }
        a.js("window.__hc&&window.__hc('data'," + JSONObject.quote(data.toString()) + ")");
    }

    /** Health Connect gave today's total: use it as the new base for the live count. */
    void anchor(long hcToday) {
        SharedPreferences p = prefs(a);
        String today = LocalDate.now().toString();
        long shown = today.equals(p.getString("st_day", "")) ? p.getLong("st_shown", 0) : 0;
        long base = Math.max(hcToday, shown);
        p.edit().putString("st_day", today).putLong("st_base", base).putLong("st_shown", base)
                // Only reuse the last sensor reading if it is fresh; otherwise the next reading becomes the anchor.
                .putFloat("st_anchor", System.currentTimeMillis() - p.getLong("st_lastT", 0) < 120000 ? p.getFloat("st_last", -1f) : -1f).apply();
        WidgetProvider.updateAll(a);
    }

    // ---------- writing ----------

    void writeWorkout(String json) {
        if (!supported() || !has(a, P_EXERCISE)) return;
        try { Api.write(this, new JSONObject(json)); } catch (Throwable ignored) { }
    }

    /** Today's water: one Health Connect record per day, replaced each time the number of glasses changes. */
    void writeWater(String json) {
        if (!supported() || !has(a, P_WATER)) return;
        try { Api.water(this, new JSONObject(json)); } catch (Throwable ignored) { }
    }

    // ---------- live steps ----------

    static Sensor sensor(Context c) {
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        return sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
    }

    void start() {
        if (listening || !hasAct(a) || !prefs(a).getBoolean("hc_on", false)) return;
        Sensor s = sensor(a);
        if (s == null) return;
        SensorManager sm = (SensorManager) a.getSystemService(Context.SENSOR_SERVICE);
        listening = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
    }

    void stop() {
        if (!listening) return;
        SensorManager sm = (SensorManager) a.getSystemService(Context.SENSOR_SERVICE);
        sm.unregisterListener(this);
        listening = false;
    }

    @Override public void onSensorChanged(SensorEvent e) {
        long n = counted(a, e.values[0]);
        a.js("window.__steps&&window.__steps(" + n + ")");
        long now = System.currentTimeMillis();
        if (now - lastWidget > 60000) { lastWidget = now; WidgetProvider.updateAll(a); }
    }

    @Override public void onAccuracyChanged(Sensor s, int acc) { }

    static SharedPreferences prefs(Context c) { return ReminderReceiver.prefs(c); }

    /** Feed a raw step-counter reading (steps since phone boot); returns today's steps. */
    static long counted(Context c, float v) {
        SharedPreferences p = prefs(c);
        String today = LocalDate.now().toString();
        SharedPreferences.Editor ed = p.edit();
        long base = p.getLong("st_base", 0);
        float anchor = p.getFloat("st_anchor", -1f);
        if (!today.equals(p.getString("st_day", ""))) { // new day: start from zero until Health Connect says more
            base = 0; anchor = v;
            ed.putString("st_day", today).putLong("st_base", 0);
        }
        if (anchor < 0 || v < anchor) { // first reading, or the phone restarted
            anchor = v;
            base = Math.max(base, p.getLong("st_shown", 0));
            ed.putLong("st_base", base);
        }
        long shown = base + (long) (v - anchor);
        ed.putFloat("st_anchor", anchor).putFloat("st_last", v).putLong("st_lastT", System.currentTimeMillis()).putLong("st_shown", shown).apply();
        return shown;
    }

    /** Today's steps as last known, or -1 when there is no count for today. */
    static long shownToday(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("hc_on", false)) return -1;
        return LocalDate.now().toString().equals(p.getString("st_day", "")) ? p.getLong("st_shown", 0) : -1;
    }

    // ---------- Android 14 platform calls, kept apart so older phones never load them ----------

    @android.annotation.TargetApi(34)
    static class Api {
        static void read(final HealthBridge hb) {
            final MainActivity a = hb.a;
            final android.health.connect.HealthConnectManager m = a.getSystemService(android.health.connect.HealthConnectManager.class);
            if (m == null) { hb.send(new JSONObject(), "Health Connect not found"); return; }
            final java.util.concurrent.Executor ex = a.getMainExecutor();
            final JSONObject out = new JSONObject();
            final ArrayList<String> errs = new ArrayList<>();
            final AtomicInteger left = new AtomicInteger(5);
            final Runnable done = new Runnable() {
                public void run() { if (left.decrementAndGet() == 0) hb.send(out, errs.isEmpty() ? null : errs.get(0)); }
            };
            ZoneId z = ZoneId.systemDefault();
            final LocalDate today = LocalDate.now();

            // Steps per day, last 60 days
            if (has(a, P_STEPS)) {
                android.health.connect.LocalTimeRangeFilter f = new android.health.connect.LocalTimeRangeFilter.Builder()
                        .setStartTime(today.minusDays(59).atStartOfDay()).setEndTime(today.plusDays(1).atStartOfDay()).build();
                android.health.connect.AggregateRecordsRequest<Long> rq = new android.health.connect.AggregateRecordsRequest.Builder<Long>(f)
                        .addAggregationType(android.health.connect.datatypes.StepsRecord.STEPS_COUNT_TOTAL).build();
                m.aggregateGroupByPeriod(rq, Period.ofDays(1), ex,
                        new android.os.OutcomeReceiver<List<android.health.connect.AggregateRecordsGroupedByPeriodResponse<Long>>, android.health.connect.HealthConnectException>() {
                            public void onResult(List<android.health.connect.AggregateRecordsGroupedByPeriodResponse<Long>> r) {
                                try {
                                    JSONObject d = new JSONObject();
                                    long t = 0;
                                    for (android.health.connect.AggregateRecordsGroupedByPeriodResponse<Long> g : r) {
                                        Long n = g.get(android.health.connect.datatypes.StepsRecord.STEPS_COUNT_TOTAL);
                                        String k = g.getStartTime().toLocalDate().toString();
                                        d.put(k, n == null ? 0 : n);
                                        if (k.equals(today.toString()) && n != null) t = n;
                                    }
                                    out.put("steps", d);
                                    hb.anchor(t);
                                } catch (Exception ignored) { }
                                done.run();
                            }
                            public void onError(android.health.connect.HealthConnectException e) { errs.add("steps: " + e.getMessage()); done.run(); }
                        });
            } else done.run();

            // Walking distance per day (meters), last 60 days
            if (has(a, P_DIST)) {
                android.health.connect.LocalTimeRangeFilter f = new android.health.connect.LocalTimeRangeFilter.Builder()
                        .setStartTime(today.minusDays(59).atStartOfDay()).setEndTime(today.plusDays(1).atStartOfDay()).build();
                android.health.connect.AggregateRecordsRequest<android.health.connect.datatypes.units.Length> rq =
                        new android.health.connect.AggregateRecordsRequest.Builder<android.health.connect.datatypes.units.Length>(f)
                                .addAggregationType(android.health.connect.datatypes.DistanceRecord.DISTANCE_TOTAL).build();
                m.aggregateGroupByPeriod(rq, Period.ofDays(1), ex,
                        new android.os.OutcomeReceiver<List<android.health.connect.AggregateRecordsGroupedByPeriodResponse<android.health.connect.datatypes.units.Length>>, android.health.connect.HealthConnectException>() {
                            public void onResult(List<android.health.connect.AggregateRecordsGroupedByPeriodResponse<android.health.connect.datatypes.units.Length>> r) {
                                try {
                                    JSONObject d = new JSONObject();
                                    for (android.health.connect.AggregateRecordsGroupedByPeriodResponse<android.health.connect.datatypes.units.Length> g : r) {
                                        android.health.connect.datatypes.units.Length n = g.get(android.health.connect.datatypes.DistanceRecord.DISTANCE_TOTAL);
                                        if (n != null) d.put(g.getStartTime().toLocalDate().toString(), Math.round(n.getInMeters()));
                                    }
                                    out.put("dist", d);
                                } catch (Exception ignored) { }
                                done.run();
                            }
                            public void onError(android.health.connect.HealthConnectException e) { errs.add("distance: " + e.getMessage()); done.run(); }
                        });
            } else done.run();

            // Walks (walking and hiking sessions from Samsung Health), last 60 days
            if (has(a, P_RDEX)) {
                android.health.connect.TimeInstantRangeFilter f = new android.health.connect.TimeInstantRangeFilter.Builder()
                        .setStartTime(today.minusDays(59).atStartOfDay(z).toInstant()).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build();
                android.health.connect.ReadRecordsRequestUsingFilters<android.health.connect.datatypes.ExerciseSessionRecord> rq =
                        new android.health.connect.ReadRecordsRequestUsingFilters.Builder<>(android.health.connect.datatypes.ExerciseSessionRecord.class)
                                .setTimeRangeFilter(f).setPageSize(1000).build();
                m.readRecords(rq, ex, new android.os.OutcomeReceiver<android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.ExerciseSessionRecord>, android.health.connect.HealthConnectException>() {
                    public void onResult(android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.ExerciseSessionRecord> r) {
                        try {
                            JSONArray w = new JSONArray();
                            for (android.health.connect.datatypes.ExerciseSessionRecord x : r.getRecords()) {
                                int t = x.getExerciseType();
                                if (t != android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING
                                        && t != android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING) continue;
                                JSONObject o = new JSONObject();
                                o.put("s", x.getStartTime().toEpochMilli());
                                o.put("e", x.getEndTime().toEpochMilli());
                                o.put("hike", t == android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING);
                                CharSequence ti = x.getTitle();
                                if (ti != null) o.put("title", ti.toString());
                                w.put(o);
                            }
                            out.put("walks", w);
                        } catch (Exception ignored) { }
                        done.run();
                    }
                    public void onError(android.health.connect.HealthConnectException e) { errs.add("walks: " + e.getMessage()); done.run(); }
                });
            } else done.run();

            // Body weight, last 90 days
            if (has(a, P_WEIGHT)) {
                android.health.connect.TimeInstantRangeFilter f = new android.health.connect.TimeInstantRangeFilter.Builder()
                        .setStartTime(Instant.now().minus(90, ChronoUnit.DAYS)).setEndTime(Instant.now().plus(1, ChronoUnit.HOURS)).build();
                android.health.connect.ReadRecordsRequestUsingFilters<android.health.connect.datatypes.WeightRecord> rq =
                        new android.health.connect.ReadRecordsRequestUsingFilters.Builder<>(android.health.connect.datatypes.WeightRecord.class)
                                .setTimeRangeFilter(f).setPageSize(500).build();
                m.readRecords(rq, ex, new android.os.OutcomeReceiver<android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.WeightRecord>, android.health.connect.HealthConnectException>() {
                    public void onResult(android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.WeightRecord> r) {
                        try {
                            JSONObject w = new JSONObject(); // date -> lbs (latest reading of that day)
                            JSONObject at = new JSONObject();
                            for (android.health.connect.datatypes.WeightRecord x : r.getRecords()) {
                                String k = ZonedDateTime.ofInstant(x.getTime(), ZoneId.systemDefault()).toLocalDate().toString();
                                long t = x.getTime().toEpochMilli();
                                if (at.optLong(k, 0) > t) continue;
                                at.put(k, t);
                                w.put(k, Math.round(x.getWeight().getInGrams() / 453.59237 * 10) / 10.0);
                            }
                            out.put("weight", w);
                        } catch (Exception ignored) { }
                        done.run();
                    }
                    public void onError(android.health.connect.HealthConnectException e) { errs.add("weight: " + e.getMessage()); done.run(); }
                });
            } else done.run();

            // Heart rate: today's average/min/max and the latest reading
            if (has(a, P_HR)) {
                android.health.connect.TimeInstantRangeFilter f = new android.health.connect.TimeInstantRangeFilter.Builder()
                        .setStartTime(today.atStartOfDay(z).toInstant()).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build();
                android.health.connect.AggregateRecordsRequest<Long> rq = new android.health.connect.AggregateRecordsRequest.Builder<Long>(f)
                        .addAggregationType(android.health.connect.datatypes.HeartRateRecord.BPM_AVG)
                        .addAggregationType(android.health.connect.datatypes.HeartRateRecord.BPM_MIN)
                        .addAggregationType(android.health.connect.datatypes.HeartRateRecord.BPM_MAX).build();
                left.incrementAndGet();
                m.aggregate(rq, ex, new android.os.OutcomeReceiver<android.health.connect.AggregateRecordsResponse<Long>, android.health.connect.HealthConnectException>() {
                    public void onResult(android.health.connect.AggregateRecordsResponse<Long> r) {
                        try {
                            JSONObject h = out.optJSONObject("hr");
                            if (h == null) { h = new JSONObject(); out.put("hr", h); }
                            Long v;
                            if ((v = r.get(android.health.connect.datatypes.HeartRateRecord.BPM_AVG)) != null) h.put("avg", v);
                            if ((v = r.get(android.health.connect.datatypes.HeartRateRecord.BPM_MIN)) != null) h.put("min", v);
                            if ((v = r.get(android.health.connect.datatypes.HeartRateRecord.BPM_MAX)) != null) h.put("max", v);
                        } catch (Exception ignored) { }
                        done.run();
                    }
                    public void onError(android.health.connect.HealthConnectException e) { errs.add("heart: " + e.getMessage()); done.run(); }
                });
                android.health.connect.TimeInstantRangeFilter f2 = new android.health.connect.TimeInstantRangeFilter.Builder()
                        .setStartTime(Instant.now().minus(2, ChronoUnit.DAYS)).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build();
                android.health.connect.ReadRecordsRequestUsingFilters<android.health.connect.datatypes.HeartRateRecord> rq2 =
                        new android.health.connect.ReadRecordsRequestUsingFilters.Builder<>(android.health.connect.datatypes.HeartRateRecord.class)
                                .setTimeRangeFilter(f2).setAscending(false).setPageSize(5).build();
                m.readRecords(rq2, ex, new android.os.OutcomeReceiver<android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.HeartRateRecord>, android.health.connect.HealthConnectException>() {
                    public void onResult(android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.HeartRateRecord> r) {
                        try {
                            long bestT = 0, bpm = 0;
                            for (android.health.connect.datatypes.HeartRateRecord x : r.getRecords())
                                for (android.health.connect.datatypes.HeartRateRecord.HeartRateSample s : x.getSamples()) {
                                    long t = s.getTime().toEpochMilli();
                                    if (t > bestT) { bestT = t; bpm = s.getBeatsPerMinute(); }
                                }
                            if (bestT > 0) {
                                JSONObject h = out.optJSONObject("hr");
                                if (h == null) { h = new JSONObject(); out.put("hr", h); }
                                h.put("last", bpm);
                                h.put("at", bestT);
                            }
                        } catch (Exception ignored) { }
                        done.run();
                    }
                    public void onError(android.health.connect.HealthConnectException e) { done.run(); }
                });
            } else done.run();
        }

        static void write(final HealthBridge hb, JSONObject w) {
            android.health.connect.HealthConnectManager m = hb.a.getSystemService(android.health.connect.HealthConnectManager.class);
            if (m == null) return;
            long end = w.optLong("end", System.currentTimeMillis());
            long start = w.optLong("start", end - 60000);
            if (end - start < 60000) start = end - 60000;
            String ex = w.optString("ex", "push");
            boolean weighted = w.optDouble("lbs", 0) > 0;
            int type = "walk".equals(ex) ? android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING
                    : "push".equals(ex) ? android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_CALISTHENICS
                    : weighted ? android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING
                    : android.health.connect.datatypes.ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING;
            String name = w.optString("name", "Workout");
            StringBuilder notes = new StringBuilder();
            notes.append(w.optInt("reps")).append(" reps in ").append(w.optInt("sets")).append(w.optInt("sets") == 1 ? " set" : " sets");
            if (weighted) notes.append(" · ").append(w.optString("lbsTxt", String.valueOf(w.optDouble("lbs")))).append(" lbs");
            notes.append(" · Pump It Up");
            if (w.has("notes")) { notes.setLength(0); notes.append(w.optString("notes")); }
            android.health.connect.datatypes.Metadata md = new android.health.connect.datatypes.Metadata.Builder()
                    .setClientRecordId("pumpitup-" + ex + "-" + start).setClientRecordVersion(1).build();
            ZoneId z = ZoneId.systemDefault();
            android.health.connect.datatypes.ExerciseSessionRecord r = new android.health.connect.datatypes.ExerciseSessionRecord.Builder(
                    md, Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), type)
                    .setStartZoneOffset(z.getRules().getOffset(Instant.ofEpochMilli(start)))
                    .setEndZoneOffset(z.getRules().getOffset(Instant.ofEpochMilli(end)))
                    .setTitle(name).setNotes(notes.toString()).build();
            int reps = w.optInt("reps", 0);
            android.health.connect.datatypes.ExerciseSessionRecord withReps = null;
            if (reps > 0 && !"walk".equals(ex)) {
                try {
                    int seg = "bench".equals(ex) ? android.health.connect.datatypes.ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
                            : android.health.connect.datatypes.ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT;
                    List<android.health.connect.datatypes.ExerciseSegment> segs = new ArrayList<>();
                    segs.add(new android.health.connect.datatypes.ExerciseSegment.Builder(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), seg)
                            .setRepetitionsCount(reps).build());
                    withReps = new android.health.connect.datatypes.ExerciseSessionRecord.Builder(md, Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), type)
                            .setStartZoneOffset(z.getRules().getOffset(Instant.ofEpochMilli(start)))
                            .setEndZoneOffset(z.getRules().getOffset(Instant.ofEpochMilli(end)))
                            .setTitle(name).setNotes(notes.toString()).setSegments(segs).build();
                } catch (Throwable t) { withReps = null; }
            }
            insert(hb, m, withReps != null ? withReps : r, withReps != null ? r : null);
        }

        /** Insert a record; if Health Connect refuses it and there is a simpler version, try that one. */
        static void insert(final HealthBridge hb, final android.health.connect.HealthConnectManager m,
                           android.health.connect.datatypes.Record r, final android.health.connect.datatypes.Record plain) {
            List<android.health.connect.datatypes.Record> list = new ArrayList<>();
            list.add(r);
            m.insertRecords(list, hb.a.getMainExecutor(), new android.os.OutcomeReceiver<android.health.connect.InsertRecordsResponse, android.health.connect.HealthConnectException>() {
                public void onResult(android.health.connect.InsertRecordsResponse res) { hb.a.js("window.__hc&&window.__hc('wrote','')"); }
                public void onError(android.health.connect.HealthConnectException e) {
                    if (plain != null) { insert(hb, m, plain, null); return; }
                    hb.a.js("window.__hc&&window.__hc('wrotefail'," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
                }
            });
        }

        static void water(final HealthBridge hb, JSONObject w) {
            final android.health.connect.HealthConnectManager m = hb.a.getSystemService(android.health.connect.HealthConnectManager.class);
            if (m == null) return;
            String day = w.optString("day", LocalDate.now().toString());
            int n = w.optInt("n", 0);
            double ml = w.optDouble("ml", 250);
            String id = "pumpitup-water-" + day;
            ZoneId z = ZoneId.systemDefault();
            if (n <= 0) {
                List<android.health.connect.RecordIdFilter> ids = new ArrayList<>();
                ids.add(android.health.connect.RecordIdFilter.fromClientRecordId(android.health.connect.datatypes.HydrationRecord.class, id));
                m.deleteRecords(ids, hb.a.getMainExecutor(), new android.os.OutcomeReceiver<Void, android.health.connect.HealthConnectException>() {
                    public void onResult(Void v) { }
                    public void onError(android.health.connect.HealthConnectException e) { }
                });
                return;
            }
            Instant s = LocalDate.parse(day).atStartOfDay(z).toInstant();
            Instant e = Instant.now();
            Instant dayEnd = LocalDate.parse(day).plusDays(1).atStartOfDay(z).toInstant().minusSeconds(1);
            if (e.isAfter(dayEnd)) e = dayEnd;
            if (!e.isAfter(s)) e = s.plusSeconds(60);
            android.health.connect.datatypes.Metadata md = new android.health.connect.datatypes.Metadata.Builder()
                    .setClientRecordId(id).setClientRecordVersion(System.currentTimeMillis()).build();
            android.health.connect.datatypes.HydrationRecord r = new android.health.connect.datatypes.HydrationRecord.Builder(
                    md, s, e, android.health.connect.datatypes.units.Volume.fromLiters(n * ml / 1000.0))
                    .setStartZoneOffset(z.getRules().getOffset(s)).setEndZoneOffset(z.getRules().getOffset(e)).build();
            List<android.health.connect.datatypes.Record> list = new ArrayList<>();
            list.add(r);
            m.insertRecords(list, hb.a.getMainExecutor(), new android.os.OutcomeReceiver<android.health.connect.InsertRecordsResponse, android.health.connect.HealthConnectException>() {
                public void onResult(android.health.connect.InsertRecordsResponse res) { }
                public void onError(android.health.connect.HealthConnectException ex) { }
            });
        }
    }
}
