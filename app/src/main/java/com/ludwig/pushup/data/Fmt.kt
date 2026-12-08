package com.ludwig.pushup.data

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Dates are saved as "yyyy-MM-dd" day keys, like the old app. */
object Day {
    fun today(): LocalDate = LocalDate.now()
    fun key(d: LocalDate): String = d.toString()
    fun todayKey(): String = today().toString()
    fun parse(k: String): LocalDate? = runCatching { LocalDate.parse(k) }.getOrNull()
    fun ofMillis(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    fun keyOf(ms: Long): String = key(ofMillis(ms))
    fun startMs(d: LocalDate): Long = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun dateTime(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    fun millis(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Monday of the week. */
    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun weekKey(d: LocalDate): String = key(weekStart(d))
    /** 0 = Monday ... 6 = Sunday */
    fun wd(d: LocalDate): Int = d.dayOfWeek.value - 1
}

object Fmt {
    private val loc: Locale get() = Locale.getDefault()

    fun pad(n: Int): String = n.toString().padStart(2, '0')

    /** 75 -> "1:15" */
    fun clock(sec: Double): String {
        val x = sec.coerceAtLeast(0.0).roundToInt()
        return "${x / 60}:${pad(x % 60)}"
    }

    /** 22.5 -> "22.5", 20.0 -> "20" */
    fun kg(k: Double): String {
        val r = (k * 10).roundToLong() / 10.0
        return if (r == floor(r)) r.toLong().toString() else r.toString()
    }

    /** 12345 -> "12 345" (the old app's own thousands style) */
    fun nSpace(n: Long): String = n.toString().replace(Regex("\\B(?=(\\d{3})+(?!\\d))"), " ")

    /** 12345 -> "12,345" in the phone's language */
    fun n(n: Long): String = NumberFormat.getIntegerInstance(loc).format(n)
    fun n(n: Int): String = n(n.toLong())

    /** 12345 -> "12.3k" */
    fun kN(n: Long): String = if (n >= 1000) "${(n / 100.0).roundToLong() / 10.0}".removeSuffix(".0") + "k" else n.toString()

    fun hours(ms: Long): Double = ms / 3_600_000.0

    /** "1d 4h 05m" / "16h 05m" */
    fun dur(ms: Long): String {
        val m = (ms / 60000).coerceAtLeast(0)
        val d = m / 1440
        val h = (m / 60) % 24
        return (if (d > 0) "${d}d " else "") + (if (d > 0) h else m / 60) + "h " + pad((m % 60).toInt()) + "m"
    }

    /** "16:05:09" or "1d 04:05:09" */
    fun bigClock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val d = s / 86400
        val h = (s / 3600) % 24
        return (if (d > 0) "${d}d " + pad(h.toInt()) else (s / 3600).toString()) + ":" + pad(((s / 60) % 60).toInt()) + ":" + pad((s % 60).toInt())
    }

    private fun trim1(v: Double): String {
        val r = (v * 10).roundToInt() / 10.0
        return if (r == floor(r)) r.toLong().toString() else r.toString()
    }

    /** goal text: "16h", "1 day 12h" */
    fun goalText(g: Double): String {
        val d = floor(g / 24).toInt()
        val h = (g - d * 24)
        return if (d > 0) "$d" + (if (d == 1) " day" else " days") + (if (h > 0.001) " " + trim1(h) + "h" else "") else trim1(h) + "h"
    }

    /** goal short: "16h", "1d 12h" */
    fun goalShort(g: Double): String {
        val d = floor(g / 24).toInt()
        val h = g - d * 24
        return if (d > 0) "${d}d" + (if (h > 0.001) " " + trim1(h) + "h" else "") else trim1(h) + "h"
    }

    /** goal long: "16 hours", "2 days 12h" */
    fun goalLong(g: Double): String {
        val d = floor(g / 24).toInt()
        val h = g - d * 24
        return if (d > 0) "$d" + (if (d == 1) " day" else " days") + (if (h > 0.001) " " + trim1(h) + "h" else "")
        else trim1(g) + (if (abs(g - 1) < 0.001) " hour" else " hours")
    }

    /** "16h", "2d", "9.5h" */
    fun short(ms: Long): String {
        val h = hours(ms)
        return when {
            h >= 48 -> "${floor(h / 24).toInt()}d"
            h >= 10 -> "${floor(h).toInt()}h"
            else -> trim1(floor(h * 10) / 10) + "h"
        }
    }

    fun time(ms: Long): String = Day.dateTime(ms).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(loc))

    /** "Today", "Yesterday" or "Mon, Dec 1" */
    fun dayName(ms: Long): String {
        val d = Day.ofMillis(ms)
        val t = Day.today()
        return when (d) {
            t -> "Today"
            t.minusDays(1) -> "Yesterday"
            else -> pattern(d, "EEE, MMM d")
        }
    }

    fun pattern(d: LocalDate, p: String): String = d.format(DateTimeFormatter.ofPattern(p, loc))

    fun monthYear(d: LocalDate): String = pattern(d, "LLLL yyyy")
    fun weekdayLong(d: LocalDate): String = pattern(d, "EEEE, MMM d")
    fun weekdayLongDayMonth(d: LocalDate): String = pattern(d, "EEEE, d MMMM")
    fun weekdayShort(d: LocalDate): String = pattern(d, "EEE, MMM d")
    fun monthDay(d: LocalDate): String = pattern(d, "MMM d")
    fun numericMonthDay(d: LocalDate): String = "${d.monthValue}/${d.dayOfMonth}"
    fun narrowWeekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.NARROW, loc)

    /** meters -> miles, 2 decimals under 10 miles */
    fun miles(m: Double): String {
        val v = (m / 1609.344 * 100).roundToLong() / 100.0
        return if (m < 16093) String.format(Locale.US, "%.2f", v) else String.format(Locale.US, "%.1f", v)
    }

    fun walkMin(ms: Long): String {
        val m = (ms / 60000.0).roundToInt()
        return if (m < 60) "$m min" else "${m / 60}h ${pad(m % 60)}m"
    }
}
