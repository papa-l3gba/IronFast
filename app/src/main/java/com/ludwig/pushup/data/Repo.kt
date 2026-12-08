package com.ludwig.pushup.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Everything the app knows, as one immutable snapshot. Screens read it; changes go through [Repo.update]. */
data class AppData(
    val settings: Map<String, ExSettings> = emptyMap(),
    val logs: Map<String, DayLog> = emptyMap(),
    val custom: List<CustomEx> = emptyList(),
    val current: String = "push",
    val plan: Plan = Plan(),
    val bw: Map<String, BwEntry> = emptyMap(),
    val fast: FastState = FastState(),
    val badges: Map<String, Long> = emptyMap(),
    /** false until badges were checked once (the first check gives earned badges quietly) */
    val badgesKnown: Boolean = false,
    val walk: WalkState = WalkState(),
    val hc: HcCache? = null,
    val autoBackup: Boolean = false,
    val weekSeen: String = "",
    val levelSeen: Map<String, String> = emptyMap(),
    /** keys we don't use but must keep (e.g. data of a deleted exercise) */
    val keep: Map<String, String> = emptyMap(),
) {
    val exercises: List<ExDef> by lazy { Exercises.all(custom) }
    val order: List<String> by lazy { exercises.map { it.id } }

    fun ex(id: String?): ExDef? = exercises.firstOrNull { it.id == id }
    val currentEx: ExDef get() = ex(current) ?: Exercises.push
    fun settingsOf(e: ExDef): ExSettings = settings[e.id] ?: e.def
    fun logOf(id: String): DayLog = logs[id] ?: emptyMap()
    fun entry(id: String, day: String): DayEntry? = logs[id]?.get(day)

    fun withLog(id: String, day: String, e: DayEntry): AppData = copy(logs = logs + (id to (logOf(id) + (day to e))))
    fun withSettings(id: String, s: ExSettings): AppData = copy(settings = settings + (id to s))

    /** Exercises done on a day, in tab order. */
    fun doneOn(day: String): List<ExDef> = exercises.filter { entry(it.id, day)?.done == true }

    fun dayReps(day: String): Int = exercises.sumOf { entry(it.id, day)?.r ?: 0 }
    fun totalReps(id: String): Long = logOf(id).values.sumOf { it.r.toLong() }
    fun allReps(): Long = exercises.sumOf { totalReps(it.id) }

    /** Today's planned exercises (empty on a rest day or without a plan). */
    fun planFor(day: String): List<String> {
        val d = plan.days ?: return emptyList()
        val date = Day.parse(day) ?: return emptyList()
        return d[Day.wd(date)].filter { ex(it) != null }
    }

    /** A planned exercise was skipped that day (shown on the calendar). */
    fun missed(day: String): Boolean {
        if (!plan.on || plan.since.isEmpty() || day < plan.since) return false
        return planFor(day).any { entry(it, day)?.done != true }
    }

    fun waterToday(): Int = fast.wt[Day.todayKey()]?.n ?: 0
    fun bwKeys(): List<String> = bw.keys.filter { (bw[it]?.w ?: 0.0) > 0 }.sorted()

    // ---------- saving: back to the same storage keys the old app used ----------

    fun toStore(): Map<String, String> {
        val out = LinkedHashMap<String, String>(keep)
        for (e in exercises) {
            settings[e.id]?.let { out[e.sk] = it.toJson(e.keys).toString() }
            logs[e.id]?.let { out[e.lk] = it.toJson().toString() }
        }
        out["pucustom"] = JsonArray(custom.map { it.toJson() }).toString()
        out["puex"] = current
        out["puunit"] = "lb"
        out["puplan"] = plan.toJson().toString()
        out["pubw"] = buildJsonObject { bw.forEach { (k, v) -> put(k, v.toJson()) } }.toString()
        out["pufast"] = fast.toJson().toString()
        if (badgesKnown || badges.isNotEmpty()) out["pubadge"] = buildJsonObject { badges.forEach { (k, v) -> put(k, v) } }.toString()
        out["puwalk"] = walk.toJson().toString()
        hc?.let { out["puhc"] = it.toJson().toString() }
        out["pubk"] = if (autoBackup) "workout" else "off"
        if (weekSeen.isNotEmpty()) out["puwkseen"] = weekSeen
        if (levelSeen.isNotEmpty()) out["puup"] = buildJsonObject { levelSeen.forEach { (k, v) -> put(k, v) } }.toString()
        return out
    }

    companion object {
        private val KNOWN = setOf("pucustom", "puex", "puunit", "puplan", "pubw", "pufast", "pubadge", "puwalk", "puhc", "pubk", "puwkseen", "puup")

        fun fromStore(m: Map<String, String>): AppData {
            val custom = parseJson(m["pucustom"]).arr?.mapNotNull { CustomEx.from(it) } ?: emptyList()
            val exs = Exercises.all(custom)
            val settings = HashMap<String, ExSettings>()
            val logs = HashMap<String, DayLog>()
            val used = HashSet(KNOWN)
            for (e in exs) {
                used += e.sk; used += e.lk
                m[e.sk]?.let { settings[e.id] = ExSettings.from(parseJson(it), e.def) }
                m[e.lk]?.let { logs[e.id] = logFromJson(parseJson(it)) }
            }
            // Weights were saved in kg before v9: convert once to lb.
            if (m["puunit"] != "lb") {
                for (e in listOf(Exercises.bench, Exercises.db)) {
                    if (m[e.sk] != null) settings[e.id]?.let { s -> settings[e.id] = s.copy(kg = (s.kg * 2.20462 / e.kgStep).roundToLong() * e.kgStep) }
                    logs[e.id]?.let { logs[e.id] = toLb(it) }
                }
            }
            val badgesObj = parseJson(m["pubadge"]).obj
            val badges = LinkedHashMap<String, Long>()
            badgesObj?.forEach { (k, v) -> v.asLong?.let { badges[k] = it } }
            val bw = LinkedHashMap<String, BwEntry>()
            parseJson(m["pubw"]).obj?.forEach { (k, v) -> BwEntry.from(v)?.let { bw[k] = it } }
            val up = LinkedHashMap<String, String>()
            parseJson(m["puup"]).obj?.forEach { (k, v) -> v.asString?.let { up[k] = it } }
            val cur = m["puex"]?.takeIf { id -> exs.any { it.id == id } } ?: "push"
            return AppData(
                settings = settings, logs = logs, custom = custom, current = cur,
                plan = Plan.from(parseJson(m["puplan"])),
                bw = bw,
                fast = FastState.from(parseJson(m["pufast"])) ?: FastState(),
                badges = badges, badgesKnown = m["pubadge"] != null,
                walk = WalkState.from(parseJson(m["puwalk"])) ?: WalkState(),
                hc = HcCache.from(parseJson(m["puhc"])),
                autoBackup = m["pubk"] == "workout",
                weekSeen = m["puwkseen"] ?: "",
                levelSeen = up,
                keep = m.filterKeys { it !in used },
            )
        }

        fun toLb(l: DayLog): DayLog = l.mapValues { (_, d) ->
            d.copy(w = d.w?.let { (it * 2.20462 * 2).roundToInt() / 2.0 }, v = d.v?.let { (it * 2.20462).roundToLong() })
        }
    }
}

/**
 * Holds the current [AppData] as Compose state and saves every change (shortly after it happens) to the data file.
 * [onChange] lets the app react: widget numbers, Drive sync, badges.
 */
class Repo(ctx: Context) {
    private val store = Store(ctx)
    private val main = Handler(Looper.getMainLooper())
    private val saveNow = Runnable { store.save(data.toStore()) }

    var data: AppData by mutableStateOf(AppData.fromStore(store.load()))
        private set

    /** (before, after, sync) */
    var onChange: ((AppData, AppData, Boolean) -> Unit)? = null

    /** Change the data. sync = false for things other phones don't need (Health Connect cache, seen flags). */
    fun update(sync: Boolean = true, f: (AppData) -> AppData) {
        val before = data
        val after = f(before)
        if (after == before) return
        data = after
        main.removeCallbacks(saveNow)
        main.postDelayed(saveNow, 300)
        onChange?.invoke(before, after, sync)
    }

    fun flush() {
        main.removeCallbacks(saveNow)
        store.save(data.toStore())
        store.flush()
    }

    /** Read the file again (after moving the old app's data in). */
    fun reload() {
        data = AppData.fromStore(store.load())
    }
}
