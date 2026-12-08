package com.ludwig.pushup.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * Everything the app saves. The JSON shapes are exactly the ones the old HTML app used,
 * so backups, Google Drive sync and the Google backup copy keep working in both directions.
 */

/** One exercise on one day. r = reps, s = sets, t = active seconds, m = last change (ms),
 *  L/R = left/right arm reps, b = best set, w = heaviest lbs, v = volume (reps x lbs), f = feel (1 easy, 2 normal, 3 hard).
 *  A deleted day is kept as {r:0, s:0, m} so other phones learn about the delete. */
data class DayEntry(
    val r: Int = 0,
    val s: Int = 0,
    val t: Int? = null,
    val m: Long? = null,
    val L: Int? = null,
    val R: Int? = null,
    val b: Int? = null,
    val w: Double? = null,
    val v: Long? = null,
    val f: Int? = null,
) {
    val done: Boolean get() = r > 0

    fun toJson(): JsonObject = buildJsonObject {
        put("r", r); put("s", s)
        t?.let { put("t", it) }
        m?.let { put("m", it) }
        L?.let { put("L", it) }
        R?.let { put("R", it) }
        b?.let { put("b", it) }
        w?.let { putNum("w", it) }
        v?.let { put("v", it) }
        f?.let { put("f", it) }
    }

    /** Same as the old copyDay(): keeps only the known fields, t defaults to 0. */
    fun copyDay(): DayEntry = copy(t = t ?: 0)

    companion object {
        fun from(e: JsonElement?): DayEntry? {
            val o = e.obj ?: return null
            if (o["r"] == null) return null
            return DayEntry(
                r = o.int("r") ?: 0, s = o.int("s") ?: 0, t = o.int("t"), m = o.long("m"),
                L = o.int("L"), R = o.int("R"), b = o.int("b"), w = o.num("w"), v = o.long("v"), f = o.int("f"),
            )
        }

        fun tombstone(now: Long = System.currentTimeMillis()) = DayEntry(r = 0, s = 0, m = now)
    }
}

typealias DayLog = Map<String, DayEntry>

fun logFromJson(e: JsonElement?): DayLog {
    val o = e.obj ?: return emptyMap()
    val out = LinkedHashMap<String, DayEntry>()
    for ((k, v) in o) DayEntry.from(v)?.let { out[k] = it }
    return out
}

fun DayLog.toJson(): JsonObject = buildJsonObject { for ((k, v) in this@toJson) put(k, v.toJson()) }

/** Settings of one exercise. Only the keys the exercise uses are saved (see [ExDef.keys]). */
data class ExSettings(
    val level: Int = 1,
    val reps: Int = 10,
    val sets: Int = 3,
    val rest: Int = 60,
    val kg: Double = 0.0,
    val one: Int = 0,
) {
    fun toJson(keys: List<String>): JsonObject = buildJsonObject {
        for (k in keys) when (k) {
            "level" -> put(k, level)
            "reps" -> put(k, reps)
            "sets" -> put(k, sets)
            "rest" -> put(k, rest)
            "kg" -> putNum(k, kg)
            "one" -> put(k, one)
        }
    }

    companion object {
        fun from(e: JsonElement?, def: ExSettings): ExSettings {
            val o = e.obj ?: return def
            return ExSettings(
                level = o.int("level") ?: def.level,
                reps = o.int("reps") ?: def.reps,
                sets = o.int("sets") ?: def.sets,
                rest = o.int("rest") ?: def.rest,
                kg = o.num("kg") ?: def.kg,
                one = o.int("one") ?: def.one,
            )
        }
    }
}

/** An exercise you made yourself. A deleted one stays as del = true so other phones learn about it. */
data class CustomEx(
    val id: String,
    val name: String,
    val color: String,
    val weighted: Boolean,
    val m: Long? = null,
    val del: Boolean = false,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("id", id); put("name", name); put("color", color); put("w", if (weighted) 1 else 0)
        m?.let { put("m", it) }
        if (del) put("del", true)
    }

    companion object {
        fun from(e: JsonElement?): CustomEx? {
            val o = e.obj ?: return null
            val id = o.str("id") ?: return null
            return CustomEx(
                id = id, name = o.str("name") ?: "Workout", color = o.str("color") ?: "#22c55e",
                weighted = o.bool("w") ?: false, m = o.long("m"), del = o.bool("del") ?: false,
            )
        }
    }
}

/** Weekly plan, index 0 = Monday. days == null means no plan. */
data class Plan(val days: List<List<String>>? = null, val since: String = "", val m: Long? = null) {
    val on: Boolean get() = days != null

    fun toJson(): JsonObject = buildJsonObject {
        put("days", days?.let { d -> buildJsonArray { d.forEach { day -> add(buildJsonArray { day.forEach { add(JsonPrimitive(it)) } }) } } } ?: kotlinx.serialization.json.JsonNull)
        put("since", since)
        m?.let { put("m", it) }
    }

    companion object {
        fun from(e: JsonElement?): Plan {
            val o = e.obj ?: return Plan()
            val d = o["days"].arr?.map { day -> day.arr?.mapNotNull { it.asString } ?: emptyList() }
            return Plan(days = d?.takeIf { it.size == 7 }, since = o.str("since") ?: "", m = o.long("m"))
        }
    }
}

/** Body weight of one day, lbs. hc = came from Health Connect (a manual entry always wins). w = 0 means deleted. */
data class BwEntry(val w: Double, val m: Long, val hc: Boolean = false) {
    fun toJson(): JsonObject = buildJsonObject {
        putNum("w", w); put("m", m)
        if (hc) put("hc", 1)
    }

    companion object {
        fun from(e: JsonElement?): BwEntry? {
            val o = e.obj ?: return null
            return BwEntry(w = o.num("w") ?: return null, m = o.long("m") ?: 0, hc = o.bool("hc") ?: false)
        }
    }
}

data class Fast(val id: String, val s: Long, val e: Long, val g: Double, val m: Long? = null, val del: Boolean = false) {
    val length: Long get() = e - s
    val reachedGoal: Boolean get() = e - s >= g * 3_600_000

    fun toJson(): JsonObject = buildJsonObject {
        put("id", id); put("s", s); put("e", e); putNum("g", g)
        m?.let { put("m", it) }
        if (del) put("del", true)
    }

    companion object {
        fun from(el: JsonElement?): Fast? {
            val o = el.obj ?: return null
            val id = o.str("id") ?: return null
            return Fast(id, o.long("s") ?: return null, o.long("e") ?: return null, o.num("g") ?: 16.0, o.long("m"), o.bool("del") ?: false)
        }
    }
}

data class Water(val n: Int, val m: Long) {
    fun toJson(): JsonObject = buildJsonObject { put("n", n); put("m", m) }
}

/** Fasting: g = goal hours, cur = start of the running fast (0 = none), cm = when cur/g/nt changed,
 *  nt = notifications (null means on), wt = glasses of water per day. */
data class FastState(
    val g: Double = 16.0,
    val cur: Long = 0,
    val cm: Long = 0,
    val nt: Boolean? = null,
    val list: List<Fast> = emptyList(),
    val wt: Map<String, Water> = emptyMap(),
) {
    val notify: Boolean get() = nt != false
    val live: List<Fast> get() = list.filter { !it.del }

    fun toJson(): JsonObject = buildJsonObject {
        putNum("g", g); put("cur", cur); put("cm", cm)
        put("list", JsonArray(list.map { it.toJson() }))
        nt?.let { put("nt", it) }
        if (wt.isNotEmpty()) put("wt", buildJsonObject { wt.forEach { (k, v) -> put(k, v.toJson()) } })
    }

    companion object {
        fun from(e: JsonElement?): FastState? {
            val o = e.obj ?: return null
            if (o["list"] == null) return null
            val wt = LinkedHashMap<String, Water>()
            o["wt"].obj?.forEach { (k, v) -> v.obj?.let { w -> wt[k] = Water(w.int("n") ?: 0, w.long("m") ?: 0) } }
            return FastState(
                g = o.num("g") ?: 16.0, cur = o.long("cur") ?: 0, cm = o.long("cm") ?: 0, nt = o.bool("nt"),
                list = o["list"].arr?.mapNotNull { Fast.from(it) } ?: emptyList(), wt = wt,
            )
        }
    }
}

/** Walking: the daily step goal (gm = when it was set; unset means "ask on first open") and walks timed in the app. */
data class WalkState(
    val goal: Int = 10000,
    val gm: Long? = null,
    val cur: JsonElement? = null,
    val list: List<JsonObject> = emptyList(),
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("goal", goal)
        put("cur", cur ?: kotlinx.serialization.json.JsonNull)
        put("list", JsonArray(list))
        gm?.let { put("gm", it) }
    }

    companion object {
        fun from(e: JsonElement?): WalkState? {
            val o = e.obj ?: return null
            if (o["list"] == null) return null
            return WalkState(
                goal = o.int("goal") ?: 10000, gm = o.long("gm"),
                cur = o["cur"]?.takeIf { it is JsonObject }, list = o["list"].arr?.mapNotNull { it.obj } ?: emptyList(),
            )
        }
    }
}

data class HcWalk(val s: Long, val e: Long, val hike: Boolean = false, val title: String? = null) {
    fun toJson(): JsonObject = buildJsonObject {
        put("s", s); put("e", e); put("hike", hike)
        title?.let { put("title", it) }
    }
}

data class HeartRate(val last: Long? = null, val at: Long? = null, val avg: Long? = null, val min: Long? = null, val max: Long? = null) {
    fun toJson(): JsonObject = buildJsonObject {
        last?.let { put("last", it) }; at?.let { put("at", it) }; avg?.let { put("avg", it) }
        min?.let { put("min", it) }; max?.let { put("max", it) }
    }
}

/** The last numbers read from Health Connect, so the screens have something to show right away. */
data class HcCache(
    val steps: Map<String, Long> = emptyMap(),
    val dist: Map<String, Long> = emptyMap(),
    val walks: List<HcWalk> = emptyList(),
    val day: String = "",
    val hr: HeartRate? = null,
    val t: Long = 0,
    val err: String = "",
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("steps", buildJsonObject { steps.forEach { (k, v) -> put(k, v) } })
        put("dist", buildJsonObject { dist.forEach { (k, v) -> put(k, v) } })
        put("walks", JsonArray(walks.map { it.toJson() }))
        put("day", day)
        hr?.let { put("hr", it.toJson()) }
        put("t", t)
        if (err.isNotEmpty()) put("err", err)
    }

    companion object {
        fun numMap(e: JsonElement?): Map<String, Long> {
            val out = LinkedHashMap<String, Long>()
            e.obj?.forEach { (k, v) -> v.asLong?.let { out[k] = it } }
            return out
        }

        fun hr(e: JsonElement?): HeartRate? = e.obj?.let { HeartRate(it.long("last"), it.long("at"), it.long("avg"), it.long("min"), it.long("max")) }

        fun walks(e: JsonElement?): List<HcWalk> = e.arr?.mapNotNull { el ->
            val o = el.obj ?: return@mapNotNull null
            HcWalk(o.long("s") ?: return@mapNotNull null, o.long("e") ?: return@mapNotNull null, o.bool("hike") ?: false, o.str("title"))
        } ?: emptyList()

        fun from(e: JsonElement?): HcCache? {
            val o = e.obj ?: return null
            return HcCache(numMap(o["steps"]), numMap(o["dist"]), walks(o["walks"]), o.str("day") ?: "", hr(o["hr"]), o.long("t") ?: 0, o.str("err") ?: "")
        }
    }
}
