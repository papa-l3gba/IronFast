package com.ludwig.pushup.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.health.connect.AggregateRecordsGroupedByPeriodResponse
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.InsertRecordsResponse
import android.health.connect.LocalTimeRangeFilter
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.ReadRecordsResponse
import android.health.connect.RecordIdFilter
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.DistanceRecord
import android.health.connect.datatypes.ExerciseSegment
import android.health.connect.datatypes.ExerciseSegmentType
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.ExerciseSessionType
import android.health.connect.datatypes.HeartRateRecord
import android.health.connect.datatypes.HydrationRecord
import android.health.connect.datatypes.Metadata
import android.health.connect.datatypes.Record
import android.health.connect.datatypes.StepsRecord
import android.health.connect.datatypes.WeightRecord
import android.health.connect.datatypes.units.Length
import android.health.connect.datatypes.units.Volume
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ludwig.pushup.Prefs
import com.ludwig.pushup.StepCounter
import com.ludwig.pushup.WidgetProvider
import com.ludwig.pushup.data.HcWalk
import com.ludwig.pushup.data.HeartRate
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicInteger

/** What can be used right now. */
data class HcStatus(
    val sup: Boolean = false, val granted: Int = 0, val all: Int = 0, val steps: Boolean = false, val write: Boolean = false,
    val water: Boolean = false, val walk: Boolean = false, val act: Boolean = false, val sensor: Boolean = false,
)

/** One read of Health Connect. Missing parts are null. */
data class HcRead(
    val steps: Map<String, Long>? = null, val dist: Map<String, Long>? = null, val walks: List<HcWalk>? = null,
    val weight: Map<String, Double>? = null, val hr: HeartRate? = null, val err: String? = null,
)

/** A finished workout for Samsung Health. */
data class HcWorkout(val ex: String, val name: String, val start: Long, val end: Long, val reps: Int, val sets: Int, val lbs: Double, val lbsTxt: String)

/**
 * Samsung Health through Health Connect (built into Android 14 and newer).
 * Reads steps, distance, walks, body weight and heart rate; writes finished workouts and water.
 * Live steps come from the phone's step counter while the app is open.
 */
class HealthBridge(private val ctx: Context, private val onRead: (HcRead) -> Unit, private val onWrote: (Boolean) -> Unit) : SensorEventListener {
    var status by mutableStateOf(HcStatus()); private set
    /** today's steps, live; -1 = unknown */
    var live by mutableLongStateOf(-1L); private set
    /** the permission screen was shown once (then we offer "Open Health Connect") */
    var tried by mutableStateOf(false)

    private var listening = false
    private var lastWidget = 0L

    init { refreshStatus() }

    private fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    val on: Boolean get() = Prefs.of(ctx).getBoolean("hc_on", false)

    fun refreshStatus() {
        val sup = supported()
        status = HcStatus(
            sup = sup, granted = if (sup) HEALTH.count { has(it) } else 0, all = HEALTH.size,
            steps = sup && has(P_STEPS), write = sup && has(P_EXERCISE), water = sup && has(P_WATER),
            walk = sup && has(P_DIST) && has(P_RDEX), act = StepCounter.hasPermission(ctx), sensor = StepCounter.sensor(ctx) != null,
        )
        val n = StepCounter.shownToday(ctx)
        if (n >= 0) live = n
    }

    /** After the permission screens: remember it is on, start live steps and read. */
    fun afterPermissions() {
        Prefs.of(ctx).edit().putBoolean("hc_on", true).apply()
        tried = true
        refreshStatus()
        start()
        refresh()
    }

    /** Health Connect's page for this app (when the permission popup no longer shows). */
    fun openSettings(): Intent = try {
        Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, ctx.packageName)
    } catch (_: Exception) {
        Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
    }

    fun refresh() {
        if (!supported()) return
        try { Api.read(this) } catch (_: Throwable) { onRead(HcRead(err = "read failed")) }
    }

    fun writeWorkout(w: HcWorkout) {
        if (!supported() || !has(P_EXERCISE)) return
        try { Api.write(this, w) } catch (_: Throwable) {}
    }

    /** Today's water: one Health Connect record per day, replaced each time the number of glasses changes. */
    fun writeWater(day: String, n: Int, ml: Double = 250.0) {
        if (!supported() || !has(P_WATER)) return
        try { Api.water(this, day, n, ml) } catch (_: Throwable) {}
    }

    // ---------- live steps ----------

    fun start() {
        if (listening || !StepCounter.hasPermission(ctx) || !on) return
        val s = StepCounter.sensor(ctx) ?: return
        listening = ctx.getSystemService(SensorManager::class.java)?.registerListener(this, s, SensorManager.SENSOR_DELAY_UI) == true
    }

    fun stop() {
        if (!listening) return
        ctx.getSystemService(SensorManager::class.java)?.unregisterListener(this)
        listening = false
    }

    override fun onSensorChanged(e: SensorEvent) {
        live = StepCounter.counted(ctx, e.values[0])
        val now = System.currentTimeMillis()
        if (now - lastWidget > 60000) { lastWidget = now; WidgetProvider.updateAll(ctx) }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    internal fun anchor(today: Long) {
        StepCounter.anchor(ctx, today)
        live = StepCounter.shownToday(ctx)
    }

    companion object {
        const val P_STEPS = "android.permission.health.READ_STEPS"
        const val P_WEIGHT = "android.permission.health.READ_WEIGHT"
        const val P_HR = "android.permission.health.READ_HEART_RATE"
        const val P_EXERCISE = "android.permission.health.WRITE_EXERCISE"
        const val P_DIST = "android.permission.health.READ_DISTANCE"
        const val P_RDEX = "android.permission.health.READ_EXERCISE"
        const val P_WATER = "android.permission.health.WRITE_HYDRATION"
        val HEALTH = arrayOf(P_STEPS, P_WEIGHT, P_HR, P_EXERCISE, P_DIST, P_RDEX, P_WATER)
        const val P_ACT = Manifest.permission.ACTIVITY_RECOGNITION

        fun supported(): Boolean = Build.VERSION.SDK_INT >= 34
    }

    // ---------- Android 14 platform calls, kept apart so older phones never load them ----------

    @RequiresApi(34)
    @SuppressLint("MissingPermission")
    private object Api {
        fun <R> cb(ok: (R) -> Unit, fail: (HealthConnectException) -> Unit) = object : OutcomeReceiver<R, HealthConnectException> {
            override fun onResult(r: R) = ok(r)
            override fun onError(e: HealthConnectException) = fail(e)
        }

        fun read(hb: HealthBridge) {
            val c = hb.ctx
            val m = c.getSystemService(HealthConnectManager::class.java) ?: run { hb.onRead(HcRead(err = "Health Connect not found")); return }
            val ex = c.mainExecutor
            val z = ZoneId.systemDefault()
            val today = LocalDate.now()
            var steps: Map<String, Long>? = null
            var dist: Map<String, Long>? = null
            var walks: List<HcWalk>? = null
            var weight: Map<String, Double>? = null
            var hr: HeartRate? = null
            val errs = ArrayList<String>()
            val left = AtomicInteger(6)
            val done = {
                if (left.decrementAndGet() == 0) hb.onRead(HcRead(steps, dist, walks, weight, hr, errs.firstOrNull()))
            }
            val days = LocalTimeRangeFilter.Builder().setStartTime(today.minusDays(59).atStartOfDay()).setEndTime(today.plusDays(1).atStartOfDay()).build()

            // Steps per day, last 60 days
            if (hb.has(P_STEPS)) {
                val rq = AggregateRecordsRequest.Builder<Long>(days).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build()
                m.aggregateGroupByPeriod(rq, Period.ofDays(1), ex, cb<List<AggregateRecordsGroupedByPeriodResponse<Long>>>({ r ->
                    val d = LinkedHashMap<String, Long>()
                    var t = 0L
                    for (g in r) {
                        val n = g.get(StepsRecord.STEPS_COUNT_TOTAL)
                        val k = g.startTime.toLocalDate().toString()
                        d[k] = n ?: 0
                        if (k == today.toString() && n != null) t = n
                    }
                    steps = d
                    hb.anchor(t)
                    done()
                }, { e -> errs += "steps: " + e.message; done() }))
            } else done()

            // Walking distance per day (meters), last 60 days
            if (hb.has(P_DIST)) {
                val rq = AggregateRecordsRequest.Builder<Length>(days).addAggregationType(DistanceRecord.DISTANCE_TOTAL).build()
                m.aggregateGroupByPeriod(rq, Period.ofDays(1), ex, cb<List<AggregateRecordsGroupedByPeriodResponse<Length>>>({ r ->
                    val d = LinkedHashMap<String, Long>()
                    for (g in r) g.get(DistanceRecord.DISTANCE_TOTAL)?.let { d[g.startTime.toLocalDate().toString()] = Math.round(it.inMeters) }
                    dist = d
                    done()
                }, { e -> errs += "distance: " + e.message; done() }))
            } else done()

            // Walks (walking and hiking sessions from Samsung Health), last 60 days
            if (hb.has(P_RDEX)) {
                val f = TimeInstantRangeFilter.Builder().setStartTime(today.minusDays(59).atStartOfDay(z).toInstant()).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build()
                val rq = ReadRecordsRequestUsingFilters.Builder(ExerciseSessionRecord::class.java).setTimeRangeFilter(f).setPageSize(1000).build()
                m.readRecords(rq, ex, cb<ReadRecordsResponse<ExerciseSessionRecord>>({ r ->
                    walks = r.records.filter {
                        it.exerciseType == ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING || it.exerciseType == ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING
                    }.map { HcWalk(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), it.exerciseType == ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING, it.title?.toString()) }
                    done()
                }, { e -> errs += "walks: " + e.message; done() }))
            } else done()

            // Body weight, last 90 days (latest reading of each day, in lbs)
            if (hb.has(P_WEIGHT)) {
                val f = TimeInstantRangeFilter.Builder().setStartTime(Instant.now().minus(90, ChronoUnit.DAYS)).setEndTime(Instant.now().plus(1, ChronoUnit.HOURS)).build()
                val rq = ReadRecordsRequestUsingFilters.Builder(WeightRecord::class.java).setTimeRangeFilter(f).setPageSize(500).build()
                m.readRecords(rq, ex, cb<ReadRecordsResponse<WeightRecord>>({ r ->
                    val w = LinkedHashMap<String, Double>()
                    val at = HashMap<String, Long>()
                    for (x in r.records) {
                        val k = x.time.atZone(z).toLocalDate().toString()
                        val t = x.time.toEpochMilli()
                        if ((at[k] ?: 0) > t) continue
                        at[k] = t
                        w[k] = Math.round(x.weight.inGrams / 453.59237 * 10) / 10.0
                    }
                    weight = w
                    done()
                }, { e -> errs += "weight: " + e.message; done() }))
            } else done()

            // Heart rate: today's average/min/max and the latest reading
            if (hb.has(P_HR)) {
                val f = TimeInstantRangeFilter.Builder().setStartTime(today.atStartOfDay(z).toInstant()).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build()
                val rq = AggregateRecordsRequest.Builder<Long>(f)
                    .addAggregationType(HeartRateRecord.BPM_AVG).addAggregationType(HeartRateRecord.BPM_MIN).addAggregationType(HeartRateRecord.BPM_MAX).build()
                m.aggregate(rq, ex, cb<AggregateRecordsResponse<Long>>({ r ->
                    hr = (hr ?: HeartRate()).copy(avg = r.get(HeartRateRecord.BPM_AVG), min = r.get(HeartRateRecord.BPM_MIN), max = r.get(HeartRateRecord.BPM_MAX))
                    done()
                }, { e -> errs += "heart: " + e.message; done() }))
                val f2 = TimeInstantRangeFilter.Builder().setStartTime(Instant.now().minus(2, ChronoUnit.DAYS)).setEndTime(Instant.now().plus(1, ChronoUnit.MINUTES)).build()
                val rq2 = ReadRecordsRequestUsingFilters.Builder(HeartRateRecord::class.java).setTimeRangeFilter(f2).setAscending(false).setPageSize(5).build()
                m.readRecords(rq2, ex, cb<ReadRecordsResponse<HeartRateRecord>>({ r ->
                    var bestT = 0L; var bpm = 0L
                    for (x in r.records) for (s in x.samples) { val t = s.time.toEpochMilli(); if (t > bestT) { bestT = t; bpm = s.beatsPerMinute } }
                    if (bestT > 0) hr = (hr ?: HeartRate()).copy(last = bpm, at = bestT)
                    done()
                }, { done() }))
            } else { done(); done() }
        }

        fun write(hb: HealthBridge, w: HcWorkout) {
            val m = hb.ctx.getSystemService(HealthConnectManager::class.java) ?: return
            var start = w.start
            val end = w.end
            if (end - start < 60000) start = end - 60000
            val weighted = w.lbs > 0
            val type = when {
                w.ex == "walk" -> ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING
                w.ex == "push" -> ExerciseSessionType.EXERCISE_SESSION_TYPE_CALISTHENICS
                weighted -> ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING
                else -> ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING
            }
            val notes = "${w.reps} reps in ${w.sets}" + (if (w.sets == 1) " set" else " sets") + (if (weighted) " · ${w.lbsTxt} lbs" else "") + " · IronFast"
            val md = Metadata.Builder().setClientRecordId("pumpitup-${w.ex}-$start").setClientRecordVersion(1).build()
            val z = ZoneId.systemDefault()
            val s0 = Instant.ofEpochMilli(start); val e0 = Instant.ofEpochMilli(end)
            fun builder() = ExerciseSessionRecord.Builder(md, s0, e0, type)
                .setStartZoneOffset(z.rules.getOffset(s0)).setEndZoneOffset(z.rules.getOffset(e0)).setTitle(w.name).setNotes(notes)
            val plain = builder().build()
            val withReps = if (w.reps > 0 && w.ex != "walk") runCatching {
                val seg = if (w.ex == "bench") ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_BENCH_PRESS else ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
                builder().setSegments(listOf(ExerciseSegment.Builder(s0, e0, seg).setRepetitionsCount(w.reps).build())).build()
            }.getOrNull() else null
            insert(hb, m, withReps ?: plain, if (withReps != null) plain else null)
        }

        /** Insert a record; if Health Connect refuses it and there is a simpler version, try that one. */
        fun insert(hb: HealthBridge, m: HealthConnectManager, r: Record, plain: Record?) {
            m.insertRecords(listOf(r), hb.ctx.mainExecutor, cb<InsertRecordsResponse>({ hb.onWrote(true) }, {
                if (plain != null) insert(hb, m, plain, null) else hb.onWrote(false)
            }))
        }

        fun water(hb: HealthBridge, day: String, n: Int, ml: Double) {
            val m = hb.ctx.getSystemService(HealthConnectManager::class.java) ?: return
            val id = "pumpitup-water-$day"
            val z = ZoneId.systemDefault()
            if (n <= 0) {
                m.deleteRecords(listOf(RecordIdFilter.fromClientRecordId(HydrationRecord::class.java, id)), hb.ctx.mainExecutor, cb<Void>({}, {}))
                return
            }
            val d = LocalDate.parse(day)
            val s = d.atStartOfDay(z).toInstant()
            var e = Instant.now()
            val dayEnd = d.plusDays(1).atStartOfDay(z).toInstant().minusSeconds(1)
            if (e.isAfter(dayEnd)) e = dayEnd
            if (!e.isAfter(s)) e = s.plusSeconds(60)
            val md = Metadata.Builder().setClientRecordId(id).setClientRecordVersion(System.currentTimeMillis()).build()
            val r = HydrationRecord.Builder(md, s, e, Volume.fromLiters(n * ml / 1000.0)).setStartZoneOffset(z.rules.getOffset(s)).setEndZoneOffset(z.rules.getOffset(e)).build()
            m.insertRecords(listOf(r), hb.ctx.mainExecutor, cb<InsertRecordsResponse>({}, {}))
        }
    }
}
