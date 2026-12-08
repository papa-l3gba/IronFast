package com.ludwig.pushup.data

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

/** Turns "#3b9bff" into a Compose color (falls back to blue). */
fun hexColor(h: String): Color = runCatching {
    val n = h.removePrefix("#").toLong(16)
    Color(0xFF000000 or n)
}.getOrDefault(Color(0xFF3B9BFF))

/** Darker/lighter version of a "#rrggbb" color, like the old hexMix(). */
fun hexMix(h: String, f: Double): String {
    val n = runCatching { h.removePrefix("#").toInt(16) }.getOrDefault(0x3b9bff)
    fun c(v: Int) = (v * f).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0')
    return "#" + c(n shr 16 and 255) + c(n shr 8 and 255) + c(n and 255)
}

/** One exercise: built in (push-ups, bench press, dumbbell) or your own. */
data class ExDef(
    val id: String,
    val name: String,
    /** "push-ups" or "reps" */
    val unit: String,
    val made: String,
    val color: String,
    val l1: String,
    val l2: String,
    val weighted: Boolean,
    val custom: Boolean,
    /** lbs per tap of the weight stepper */
    val kgStep: Double,
    /** storage key of the settings ("pu", "pu_bench", ...) */
    val sk: String,
    /** storage key of the day log ("pulog", "pulog_bench", ...) */
    val lk: String,
    val def: ExSettings,
    val keys: List<String>,
) {
    val acc: Color get() = hexColor(color)
    val dark: Color get() = hexColor(l1)
    val mid: Color get() = hexColor(l2)
    val isPush: Boolean get() = id == "push"
    val shortName: String get() = when (id) { "push" -> "Push"; "bench" -> "Bench"; "db" -> "DB"; else -> name }
    /** "push-ups" / "bench press reps" without the word "made" */
    val madeShort: String get() = made.removeSuffix(" made")
}

object Exercises {
    val push = ExDef(
        "push", "Push-ups", "push-ups", "push-ups made", "#3b9bff", "#21558c", "#2f7ccc", weighted = false, custom = false,
        kgStep = 1.0, sk = "pu", lk = "pulog", def = ExSettings(level = 1, sets = 4, rest = 45), keys = listOf("level", "sets", "rest"),
    )
    val bench = ExDef(
        "bench", "Bench press", "reps", "bench press reps", "#ff3b4f", "#8c202b", "#cc2f3f", weighted = true, custom = false,
        kgStep = 5.0, sk = "pu_bench", lk = "pulog_bench", def = ExSettings(reps = 8, sets = 4, rest = 90, kg = 45.0),
        keys = listOf("reps", "sets", "rest", "kg"),
    )
    val db = ExDef(
        "db", "Dumbbell", "reps", "dumbbell reps", "#a855f7", "#5c2f88", "#8644c6", weighted = true, custom = false,
        kgStep = 2.5, sk = "pu_db", lk = "pulog_db", def = ExSettings(reps = 10, sets = 3, rest = 60, one = 0, kg = 20.0),
        keys = listOf("reps", "sets", "rest", "one", "kg"),
    )
    val builtIn = listOf(push, bench, db)

    val PALETTE = listOf("#22c55e", "#f97316", "#eab308", "#14b8a6", "#ec4899", "#06b6d4", "#84cc16", "#f43f5e", "#3b9bff", "#a855f7")

    fun custom(c: CustomEx) = ExDef(
        c.id, c.name, "reps", c.name.lowercase() + " reps", c.color, hexMix(c.color, .55), hexMix(c.color, .8),
        weighted = c.weighted, custom = true, kgStep = 5.0, sk = "pu_" + c.id, lk = "pulog_" + c.id,
        def = ExSettings(reps = 10, sets = 3, rest = 60, kg = if (c.weighted) 20.0 else 0.0), keys = listOf("reps", "sets", "rest", "kg"),
    )

    /** All exercises in tab order: the three built-in ones, then your own (deleted ones left out). */
    fun all(custom: List<CustomEx>): List<ExDef> = builtIn + custom.filter { !it.del }.map(::custom)
}

/** Limits of the steppers: [min, max]. */
object Lim {
    val level = 1..30
    val reps = 1..50
    val sets = 1..10
    val rest = 10..300
    const val KG_MAX = 700.0
}

/** Reps per set: push-ups go by level (level 1 = 5 reps), the others have their own number. */
fun ExSettings.repsFor(ex: ExDef): Int = if (ex.isPush) 3 + level * 2 else reps
fun ExSettings.oneArm(ex: ExDef): Boolean = ex.id == "db" && one == 1
