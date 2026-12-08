package com.ludwig.pushup.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * Backup file and Google Drive sync. Same format as the old app ("app":"pumpitup", v 4),
 * so a phone still on the old version and this one can sync with each other.
 */
object Sync {
    private fun extras(d: AppData): JsonObject = buildJsonObject {
        put("custom", JsonArray(d.custom.map { it.toJson() }))
        put("plan", d.plan.toJson())
        put("bw", buildJsonObject { d.bw.forEach { (k, v) -> put(k, v.toJson()) } })
        put("fast", d.fast.toJson())
        put("badges", buildJsonObject { d.badges.forEach { (k, v) -> put(k, v) } })
        put("walk", d.walk.toJson())
    }

    private fun head(d: AppData) = buildJsonObject {
        put("app", "pumpitup"); put("v", 4); put("unit", "lb")
        put("saved", Instant.now().toString())
        put("total", d.allReps())
    }

    /** The backup file: 'log' is the push-up log (older versions read only that), 'logs' has the other exercises. */
    fun backupPayload(d: AppData): String = JsonObject(
        head(d) + mapOf(
            "log" to d.logOf("push").toJson(),
            "logs" to buildJsonObject { d.exercises.filter { it.id != "push" }.forEach { put(it.id, d.logOf(it.id).toJson()) } },
        ) + extras(d),
    ).toString()

    /** The Drive copy: every exercise under 'logs'. */
    fun syncPayload(d: AppData): String = JsonObject(
        head(d) + mapOf("logs" to buildJsonObject { d.exercises.forEach { put(it.id, d.logOf(it.id).toJson()) } }) + extras(d),
    ).toString()

    fun totalOf(json: String): Long = parseJson(json).obj?.long("total") ?: 0

    /** Own exercises, plan, body weight, fasting, badges, walking: the newest change wins. Returns (data, changes). */
    fun mergeExtras(d0: AppData, o: JsonObject): Pair<AppData, Int> {
        var d = d0
        var n = 0
        o["custom"].arr?.let { arr ->
            val list = d.custom.toMutableList()
            var c = 0
            arr.mapNotNull { CustomEx.from(it) }.forEach { x ->
                val i = list.indexOfFirst { it.id == x.id }
                if (i < 0 || (x.m ?: 0) > (list[i].m ?: 0)) {
                    if (i < 0) list += x else list[i] = x
                    c++
                }
            }
            if (c > 0) {
                n += c
                d = d.copy(custom = list)
                if (d.ex(d.current) == null) d = d.copy(current = "push")
            }
        }
        o["plan"].obj?.let { p ->
            val plan = Plan.from(p)
            if ((plan.m ?: 0) > (d.plan.m ?: 0)) { d = d.copy(plan = plan); n++ }
        }
        o["bw"].obj?.let { bwo ->
            val bw = d.bw.toMutableMap()
            for ((k, v) in bwo) {
                val b = BwEntry.from(v) ?: continue
                val c = bw[k]
                if (c == null || b.m > c.m) { bw[k] = b; n++ }
            }
            d = d.copy(bw = bw)
        }
        o["fast"]?.let { val (f, c) = mergeFast(d.fast, it); d = d.copy(fast = f); n += c }
        o["badges"].obj?.let { bo ->
            val b = d.badges.toMutableMap()
            for ((k, v) in bo) { val t = v.asLong ?: continue; if (b[k] == null && t != 0L) { b[k] = t; n++ } }
            d = d.copy(badges = b)
        }
        o["walk"]?.let { val (w, c) = mergeWalk(d.walk, it); d = d.copy(walk = w); n += c }
        return d to n
    }

    fun mergeFast(f0: FastState, e: JsonElement): Pair<FastState, Int> {
        val o = e.obj ?: return f0 to 0
        if (o["list"] == null) return f0 to 0
        val other = FastState.from(o) ?: return f0 to 0
        var n = 0
        val list = f0.list.toMutableList()
        other.list.forEach { x ->
            val i = list.indexOfFirst { it.id == x.id }
            if (i < 0 || (x.m ?: 0) > (list[i].m ?: 0)) { if (i < 0) list += x else list[i] = x; n++ }
        }
        var f = f0.copy(list = list)
        if (other.cm > f.cm) {
            f = f.copy(cur = other.cur, g = if (other.g > 0) other.g else f.g, cm = other.cm, nt = if (o["nt"] != null && o["nt"] !is JsonNull) other.nt else f.nt)
            n++
        }
        if (other.wt.isNotEmpty()) {
            val wt = f.wt.toMutableMap()
            other.wt.forEach { (k, a) -> val b = wt[k]; if (b == null || a.m > b.m) { wt[k] = a; n++ } }
            f = f.copy(wt = wt)
        }
        return f to n
    }

    fun mergeWalk(w0: WalkState, e: JsonElement): Pair<WalkState, Int> {
        val other = WalkState.from(e) ?: return w0 to 0
        var n = 0
        val list = w0.list.toMutableList()
        other.list.forEach { x -> val id = x.str("id") ?: return@forEach; if (list.none { it.str("id") == id }) { list += x; n++ } }
        var w = w0.copy(list = list)
        if ((other.gm ?: 0) > (w.gm ?: 0)) { w = w.copy(goal = other.goal, gm = other.gm); n++ }
        return w to n
    }

    /** Restore from a backup file: a day is taken when the file has more reps. Returns null when it is not an IronFast backup. */
    fun restore(d0: AppData, text: String): Pair<AppData, Int>? {
        val o = parseJson(text).obj ?: return null
        if (o.str("app") != "pumpitup" || o["log"] == null) return null
        var (d, n) = mergeExtras(d0, o)
        val src = LinkedHashMap<String, DayLog>()
        src["push"] = logFromJson(o["log"])
        o["logs"].obj?.forEach { (x, l) ->
            if (x != "push" && d.ex(x) != null) src[x] = logFromJson(l).let { if (o.str("unit") != "lb") AppData.toLb(it) else it }
        }
        val logs = d.logs.toMutableMap()
        for ((x, l) in src) {
            val cur = (logs[x] ?: emptyMap()).toMutableMap()
            for ((k, b) in l) {
                val c = cur[k]
                if (c == null || b.r > c.r) { cur[k] = b.copyDay(); n++ }
            }
            logs[x] = cur
        }
        d = d.copy(logs = logs)
        return d to n
    }

    /** Merge the Drive copy: per day the newest change wins (same time: more reps wins). */
    fun mergeDrive(d0: AppData, text: String): Pair<AppData, Int> {
        val o = parseJson(text).obj ?: return d0 to 0
        if (o.str("app") != "pumpitup") return d0 to 0
        var (d, n) = mergeExtras(d0, o)
        val logs = d.logs.toMutableMap()
        val src = o["logs"].obj
        for (e in d.exercises) {
            val l = logFromJson(src?.get(e.id))
            if (l.isEmpty()) continue
            val cur = (logs[e.id] ?: emptyMap()).toMutableMap()
            for ((k, b) in l) {
                val c = cur[k]
                val bm = b.m ?: 0
                val cm = c?.m ?: 0
                val take = c == null || (if (bm != cm) bm > cm else b.r > c.r)
                if (take && b != c) { cur[k] = b; n++ }
            }
            logs[e.id] = cur
        }
        d = d.copy(logs = logs)
        return d to n
    }
}
