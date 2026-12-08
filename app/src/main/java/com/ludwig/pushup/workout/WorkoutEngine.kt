package com.ludwig.pushup.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.ludwig.pushup.data.AppData
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.DayEntry
import com.ludwig.pushup.data.ExDef
import com.ludwig.pushup.data.ExSettings
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.oneArm
import com.ludwig.pushup.data.repsFor
import com.ludwig.pushup.logic.Recs
import com.ludwig.pushup.logic.Stats
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class Phase { Idle, Ready, Work, Rest, Done }

/** What the workout needs from the rest of the app. */
interface WorkoutHost {
    val data: AppData
    val sounds: Sounds
    fun updateData(f: (AppData) -> AppData)
    fun askNotify()
    fun onFinished(ex: ExDef, startMs: Long, endMs: Long, reps: Int, sets: Int, lbs: Double)
    fun showCelebration()
    fun alertChanged(at: Long, title: String, text: String)
    fun mediaChanged(m: MediaState?)
}

/** What the lock-screen player shows. after = what comes when the countdown ends. */
data class MediaState(
    val ex: String, val color: Int, val big: String, val paused: Boolean,
    val title: String, val text: String, val skip: String, val pos: Long, val dur: Long,
    val afterTitle: String = "", val afterText: String = "", val afterSkip: String = "",
)

/**
 * The workout: get ready, sets, rest, done. Timers run off the wall clock (not frame counts),
 * so they stay right while the screen is off; [step] catches up whenever it is called.
 */
class WorkoutEngine(private val host: WorkoutHost) {
    var ph by mutableStateOf(Phase.Idle); private set
    var set by mutableIntStateOf(1); private set
    var paused by mutableStateOf(false); private set
    var got by mutableIntStateOf(0); private set
    var arm by mutableStateOf(""); private set
    var sum by mutableIntStateOf(0); private set
    var setT by mutableDoubleStateOf(0.0); private set
    var wt by mutableDoubleStateOf(0.0); private set
    var phaseText by mutableStateOf("READY"); private set
    var bigText by mutableStateOf(""); private set
    var subText by mutableStateOf(""); private set
    /** ring color while running (null = exercise color) */
    var color by mutableStateOf<Color?>(null); private set
    var prog by mutableFloatStateOf(0f); private set
    /** counters that tick up to start small animations */
    var pop by mutableIntStateOf(0); private set
    var kick by mutableIntStateOf(0); private set
    /** the exercise that was just finished, and the day it was logged on */
    var fx: String? = null; private set
    var dk: String? = null; private set

    private var gotL = 0
    private var ps = 0L
    private var ss = 0L
    private var ws = 0L
    private var pms = 0L
    private var pAt = 0L
    private var dur = 0.0
    private var rp: Recs? = null
    var rb = 0; private set

    val running: Boolean get() = ph != Phase.Idle && ph != Phase.Done

    private val ex: ExDef get() = host.data.currentEx
    private val s: ExSettings get() = host.data.settingsOf(ex)
    private fun reps() = s.repsFor(ex)
    private fun oneArm() = s.oneArm(ex)

    /** wall-clock ms minus all time spent paused */
    private fun clk(): Long {
        val n = System.currentTimeMillis()
        return n - pms - (if (paused) n - pAt else 0)
    }

    private fun applyPause(p: Boolean) {
        if (p == paused) return
        if (p) pAt = System.currentTimeMillis() else pms += System.currentTimeMillis() - pAt
        paused = p
    }

    private fun armTxt(a: String) = when (a) { "L" -> " · left arm"; "R" -> " · right arm"; else -> "" }
    private fun kgTxt() = if (!ex.weighted) "" else " · " + Fmt.kg(s.kg) + " lbs"
    fun repTxt() = reps().toString() + " reps" + (if (oneArm()) " per arm" else "") + kgTxt()

    // ---------- the phases ----------

    private fun begin(p: Phase, t: Double, at: Long? = null) {
        ph = p; dur = t; ps = at ?: clk()
    }

    private fun startGetReady() {
        phaseText = "GET IN POSITION"; subText = "starting in"; bigText = "3"; color = CYAN
        begin(Phase.Ready, 3.0)
        prog = 0f
    }

    private fun startWork(at: Long? = null) {
        ps = at ?: clk()
        if (arm != "R") { ss = ps; setT = 0.0 }
        ph = Phase.Work; color = null
        phaseText = "SET $set / ${s.sets}" + when (arm) { "L" -> " · LEFT"; "R" -> " · RIGHT"; else -> "" }
        kick++
        got = reps()
        subText = when (arm) { "L" -> "left arm · "; "R" -> "right arm · "; else -> "reps done · " } + "adjust with − / +"
        bigText = got.toString()
        prog = 1f
        host.sounds.beep(880.0, .25); host.sounds.vib(40)
        sync()
    }

    private fun startSwitch() {
        phaseText = "SWITCH ARM"; subText = "right arm in"; bigText = "5"; color = CYAN
        host.sounds.beep(700.0, .2); host.sounds.vib(40)
        begin(Phase.Ready, 5.0)
        prog = 0f
    }

    private fun startRest() {
        arm = if (oneArm()) "L" else ""
        phaseText = "REST"; subText = "next: set $set · " + repTxt(); bigText = s.rest.toString(); color = MAGENTA
        kick++
        host.sounds.beep(520.0, .3); host.sounds.vib(60, 40, 60)
        begin(Phase.Rest, s.rest.toDouble())
        prog = 1f
    }

    private fun finish() {
        val end = System.currentTimeMillis()
        host.onFinished(ex, (end - wt * 1000).roundToLong(), end, sum, s.sets, if (ex.weighted) s.kg else 0.0)
        ph = Phase.Done; fx = ex.id
        color = null; phaseText = "WORKOUT DONE"; bigText = "✓"; kick++
        subText = "${s.sets}" + (if (s.sets == 1) " set · " else " sets · ") + "$sum ${ex.unit}"
        prog = 1f
        host.sounds.beep(660.0, .2); host.sounds.beep(880.0, .2, delayMs = 180); host.sounds.beep(1100.0, .4, delayMs = 360)
        host.sounds.vib(100, 60, 100, 60, 200)
        sync()
        host.showCelebration()
    }

    /** Moves the workout forward from the clock. Called every frame while the app is visible, and on lock-screen buttons. */
    fun step() {
        if (!running) return
        val c = clk()
        val t = (c - ps) / 1000.0
        wt = (c - ws) / 1000.0
        if (ph == Phase.Work) setT = (c - ss) / 1000.0
        when (ph) {
            Phase.Ready -> {
                val left = ceil(dur - t).toInt()
                prog = (t / dur).toFloat().coerceIn(0f, 1f)
                if (left.toString() != bigText && left > 0) { bigText = left.toString(); pop++; if (fresh(t, dur)) host.sounds.beep(600.0, .12) }
                if (t >= dur) startWork(ps + (dur * 1000).toLong())
            }
            Phase.Work -> prog = 1f
            Phase.Rest -> {
                val r = s.rest.toDouble()
                prog = (1 - t / r).toFloat().coerceIn(0f, 1f)
                val l = max(0, ceil(r - t).toInt())
                if (l.toString() != bigText) { bigText = l.toString(); if (l in 1..3 && fresh(t, r)) host.sounds.beep(988.0, .18, .4) }
                if (t >= r) {
                    // A late catch-up (app was hidden) already got its alert from the system; don't chime twice.
                    if (t - r < 2) host.sounds.chime()
                    startWork(ps + (r * 1000).toLong())
                }
            }
            else -> {}
        }
    }

    /** true while the countdown is live (not a catch-up long after it ended) */
    private fun fresh(t: Double, d: Double) = t - d < 2

    // ---------- buttons ----------

    /** The big circle: START / GO / SET DONE / SKIP REST / AGAIN, or resume when paused. */
    fun tapCircle() {
        host.sounds.vib(14)
        if (paused && running) { applyPause(false); sync(); return }
        main()
    }

    fun main() {
        when (ph) {
            Phase.Idle, Phase.Done -> {
                host.askNotify()
                set = 1; sum = 0; rp = Stats.recs(host.data.logOf(ex.id)); rb = 0
                wt = 0.0; setT = 0.0; paused = false; pms = 0; arm = if (oneArm()) "L" else ""; ws = clk()
                startGetReady()
            }
            Phase.Ready -> startWork()
            Phase.Work -> {
                applyPause(false)
                if (arm == "L") { gotL = got; arm = "R"; startSwitch(); sync(); return }
                setT = (clk() - ss) / 1000.0
                val right = arm == "R"
                val n = if (right) gotL + got else got
                if (n > 0) logSet(n, setT, if (right) gotL else null, if (right) got else null)
                sum += n
                if (set >= s.sets) { finish(); return }
                set++
                startRest()
            }
            Phase.Rest -> { applyPause(false); startWork() }
        }
        sync()
    }

    fun adjust(d: Int) {
        if (ph != Phase.Work) return
        got = (got + d).coerceIn(0, 999)
        bigText = got.toString(); pop++
        host.sounds.vib(8)
    }

    fun togglePause() { applyPause(!paused); sync() }

    fun stop() {
        ph = Phase.Idle; set = 1; wt = 0.0; setT = 0.0; paused = false; pms = 0; arm = ""; color = null; prog = 0f
        sync()
    }

    /** Leaving "done" (e.g. another exercise was picked): back to ready. */
    fun reset() {
        if (ph == Phase.Done) { ph = Phase.Idle; prog = 0f; color = null; sync() }
    }

    /** Lock screen / notification buttons: "play", "pause", "toggle", "skip". */
    fun media(a: String) {
        if (!running) return
        step()
        if (!running) return
        when (a) {
            "pause" -> applyPause(true)
            "play" -> applyPause(false)
            "toggle" -> applyPause(!paused)
            "skip" -> { main(); return }
        }
        sync()
    }

    /** Rest or weight changed while running: tell the alarm and the lock screen. */
    fun settingsChanged() {
        if (ph == Phase.Rest) subText = "next: set $set · " + repTxt()
        sync()
    }

    private fun logSet(n: Int, t: Double, l: Int?, r: Int?) {
        val k = Day.todayKey()
        dk = k
        val e = ex; val st = s
        host.updateData { d ->
            val o = d.entry(e.id, k) ?: DayEntry(0, 0)
            var x = o.copy(m = System.currentTimeMillis(), r = o.r + n, s = o.s + 1, t = (o.t ?: 0) + t.roundToInt(), b = max(o.b ?: 0, n))
            if (l != null && r != null) x = x.copy(L = (o.L ?: 0) + l, R = (o.R ?: 0) + r)
            if (e.weighted) x = x.copy(w = max(o.w ?: 0.0, st.kg), v = (o.v ?: 0) + (n * st.kg).roundToLong())
            d.withLog(e.id, k, x)
        }
        rb = max(rb, n)
    }

    /** New records of the workout that just ended: (label, value, unit). Asked once, at the end. */
    fun takeRecords(): List<Triple<String, String, String>> {
        val p = rp ?: return emptyList()
        rp = null
        val out = ArrayList<Triple<String, String, String>>()
        if (p.set > 0 && rb > p.set) out += Triple("Best set", rb.toString(), ex.unit)
        if (ex.weighted && p.kg > 0 && s.kg > p.kg && rb > 0) out += Triple("Heaviest", Fmt.kg(s.kg), "lbs")
        return out
    }

    // ---------- background alert + lock-screen player ----------

    private fun sync() {
        var at = 0L; var ti = ""; var tx = ""
        if (!paused && (ph == Phase.Rest || ph == Phase.Ready)) {
            val d = if (ph == Phase.Rest) s.rest.toDouble() else dur
            at = System.currentTimeMillis() + max(0L, (d * 1000).toLong() - (clk() - ps))
            ti = if (ph == Phase.Rest) "Rest over" else if (arm == "R") "Right arm" else "Go!"
            tx = ex.name + " · set " + set + " / " + s.sets + " · " + repTxt() + armTxt(arm)
        }
        host.alertChanged(at, ti, tx)
        host.mediaChanged(media())
    }

    private fun media(): MediaState? {
        if (!running) return null
        val e = ex
        val c = clk()
        val ssTxt = "Set $set of ${s.sets}"
        val col = android.graphics.Color.parseColor(e.color)
        fun wtTitle(a: String) = ssTxt + armTxt(a)
        fun sk(a: String) = if (a == "L") "Left done" else "Set done"
        val base = MediaState(e.name, col, "$set/${s.sets}", paused, "", "", "", 0, 0)
        return if (ph == Phase.Work) base.copy(title = wtTitle(arm), text = e.name + " · " + repTxt(), skip = sk(arm), pos = c - ss, dur = 0)
        else {
            val after = base.copy(afterTitle = wtTitle(arm), afterText = e.name + " · " + repTxt(), afterSkip = sk(arm), pos = c - ps)
            if (ph == Phase.Rest) after.copy(title = "Rest", text = "Next: set $set of ${s.sets} · " + repTxt(), skip = "Skip rest", dur = s.rest * 1000L)
            else after.copy(title = if (arm == "R") "Switch to right arm" else "Get in position", text = e.name + " · set " + set + " of " + s.sets, skip = "Go", dur = (dur * 1000).toLong())
        }
    }

    companion object {
        val CYAN = Color(0xFF31E6FF)
        val MAGENTA = Color(0xFFFF4FD8)
    }
}
