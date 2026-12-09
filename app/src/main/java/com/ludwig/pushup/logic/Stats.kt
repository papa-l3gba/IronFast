package com.ludwig.pushup.logic

import androidx.compose.ui.graphics.Color
import com.ludwig.pushup.data.AppData
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.DayLog
import com.ludwig.pushup.data.ExDef
import com.ludwig.pushup.data.Fmt
import java.time.LocalDate
import kotlin.math.max

/** Personal records of one exercise. */
data class Recs(val set: Int = 0, val day: Int = 0, val kg: Double = 0.0, val week: Int = 0)

object Stats {
    fun recs(l: DayLog): Recs {
        var set = 0; var day = 0; var kg = 0.0
        val wk = HashMap<String, Int>()
        for ((k, d) in l) {
            set = max(set, d.b ?: 0); day = max(day, d.r); kg = max(kg, d.w ?: 0.0)
            Day.parse(k)?.let { val w = Day.weekKey(it); wk[w] = (wk[w] ?: 0) + d.r }
        }
        return Recs(set, day, kg, wk.values.maxOrNull() ?: 0)
    }

    /** Days in a row with reps for this exercise, counting back from today (or yesterday). */
    fun streak(l: DayLog): Int {
        var d = Day.today()
        if ((l[Day.key(d)]?.r ?: 0) <= 0) d = d.minusDays(1)
        var n = 0
        while ((l[Day.key(d)]?.r ?: 0) > 0) { n++; d = d.minusDays(1) }
        return n
    }

    /** Days in a row with any workout. */
    fun allStreak(data: AppData): Int {
        var d = Day.today()
        if (data.dayReps(Day.key(d)) <= 0) d = d.minusDays(1)
        var n = 0
        while (n < 3650 && data.dayReps(Day.key(d)) > 0) { n++; d = d.minusDays(1) }
        return n
    }

    fun activeDays(data: AppData): List<String> =
        data.exercises.flatMap { e -> data.logOf(e.id).filter { it.value.done }.keys }.toSortedSet().toList()

    /** Longest run of days in a row in a sorted list of day keys. */
    fun longestRun(keys: List<String>): Int {
        var best = 0; var c = 0
        var prev: LocalDate? = null
        for (k in keys) {
            val d = Day.parse(k) ?: continue
            c = if (prev != null && prev.plusDays(1) == d) c + 1 else 1
            if (c > best) best = c
            prev = d
        }
        return best
    }

    /** Numbers for the home screen widget and the daily reminder (saved for them in the app's settings). */
    fun widgetStats(data: AppData): String {
        val all = activeDays(data)
        val last = all.lastOrNull() ?: ""
        var streak = 0
        if (last.isNotEmpty()) {
            var d = Day.parse(last)
            val set = all.toHashSet()
            while (d != null && Day.key(d) in set) { streak++; d = d.minusDays(1) }
        }
        val sb = StringBuilder("{\"last\":\"").append(last).append("\",\"streak\":").append(streak).append(",\"day\":{")
        sb.append(data.exercises.joinToString(",") { "\"" + it.id + "\":" + (if (last.isEmpty()) 0 else data.entry(it.id, last)?.r ?: 0) })
        sb.append("},\"names\":{")
        sb.append(data.exercises.joinToString(",") { "\"" + it.id + "\":" + kotlinx.serialization.json.JsonPrimitive(it.name).toString() })
        sb.append("},\"total\":").append(data.allReps()).append(",\"plan\":")
        val p = data.plan.days
        if (p == null) sb.append("null") else sb.append(p.joinToString(",", "[", "]") { day -> day.joinToString(",", "[", "]") { "\"" + it + "\"" } })
        sb.append("}")
        return sb.toString()
    }
}

/** "How was it?" ratings. */
enum class Feel(val v: Int, val label: String, val color: Color) {
    Easy(1, "Easy", Color(0xFF2EE6A6)), Normal(2, "Normal", Color(0xFFFFC53D)), Hard(3, "Hard", Color(0xFFFF5A4E));

    companion object {
        fun of(v: Int?): Feel? = entries.firstOrNull { it.v == v }
    }
}

/** One week, Monday to Sunday (off = 0 this week, -1 last week). */
data class WeekData(
    val from: LocalDate, val to: LocalDate, val reps: Int, val days: Int, val per: Map<String, Int>,
    val fasts: Int, val fastHours: Double, val badges: List<Badge>, val w0: Double, val w1: Double,
)

object Weeks {
    fun start(off: Int): LocalDate = Day.weekStart(Day.today()).plusWeeks(off.toLong())

    fun data(d: AppData, off: Int): WeekData {
        val a = start(off)
        val b = a.plusDays(7)
        val ka = Day.key(a); val kb = Day.key(b)
        var reps = 0
        val per = LinkedHashMap<String, Int>()
        val days = HashSet<String>()
        for (e in d.exercises) for ((k, x) in d.logOf(e.id)) {
            if (k >= ka && k < kb && x.done) { reps += x.r; per[e.id] = (per[e.id] ?: 0) + x.r; days += k }
        }
        val am = Day.startMs(a); val bm = Day.startMs(b)
        var fasts = 0; var fh = 0.0
        d.fast.live.forEach { f -> if (f.e in am until bm) { fasts++; fh += Fmt.hours(f.length) } }
        val badges = Badges.all.filter { x -> val t = d.badges[x.id]; t != null && t >= am && t < bm }
        val bk = d.bwKeys()
        val inW = bk.filter { it >= ka && it < kb }
        val before = bk.filter { it < ka }
        var w0 = 0.0; var w1 = 0.0
        if (inW.isNotEmpty()) {
            w1 = d.bw[inW.last()]?.w ?: 0.0
            w0 = if (before.isNotEmpty()) d.bw[before.last()]?.w ?: 0.0 else d.bw[inW.first()]?.w ?: 0.0
        }
        return WeekData(a, b.minusDays(1), reps, days.size, per, fasts, fh, badges, w0, w1)
    }

    fun range(off: Int): String {
        val o = start(off)
        return Fmt.monthDay(o) + " – " + Fmt.monthDay(o.plusDays(6))
    }
}

/** Fasting stages shown under the ring. */
val FASTING_STAGES = listOf(
    0 to "Blood sugar rising", 4 to "Blood sugar falling", 8 to "Blood sugar normal", 12 to "Fat burning",
    18 to "Ketosis", 24 to "Deep ketosis", 48 to "Long fast",
)

/** Never throws: a fast started a moment "in the future" (clock tick lag) is in the first stage. */
fun fastingStage(h: Double): String = (FASTING_STAGES.lastOrNull { h >= it.first } ?: FASTING_STAGES.first()).second

/** Days of the fasts: a fast shows on the day it ended; fasts of a day or more also on every day they cover. */
fun fastsOn(d: AppData, day: String) = run {
    val date = Day.parse(day) ?: return@run emptyList()
    val a = Day.startMs(date); val b = a + 86_400_000
    d.fast.live.filter { f -> Day.keyOf(f.e) == day || (f.length >= 86_400_000 && f.s < b && f.e >= a) }.sortedBy { it.e }
}

/** Steps of a day: Health Connect total, or today's live count if higher. */
fun stepsOn(d: AppData, day: String, live: Long): Long {
    var s = d.hc?.steps?.get(day) ?: 0
    if (day == Day.todayKey() && live > s) s = live
    return s
}

fun distOn(d: AppData, day: String, live: Long): Double {
    val m = d.hc?.dist?.get(day) ?: 0
    return if (m > 0) m.toDouble() else stepsOn(d, day, live) * 0.762
}

fun ExDef.unitWord(): String = if (unit == "push-ups") "push-ups" else "reps"
