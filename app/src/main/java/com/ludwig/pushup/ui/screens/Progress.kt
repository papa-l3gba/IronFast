package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.Screen
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.DayEntry
import com.ludwig.pushup.data.ExDef
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.logic.Badges
import com.ludwig.pushup.logic.Feel
import com.ludwig.pushup.logic.Stats
import com.ludwig.pushup.logic.Weeks
import com.ludwig.pushup.ui.components.ButtonRow
import com.ludwig.pushup.ui.components.CardHead
import com.ludwig.pushup.ui.components.DateField
import com.ludwig.pushup.ui.components.DayLook
import com.ludwig.pushup.ui.components.Field
import com.ludwig.pushup.ui.components.Glass
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Medal
import com.ludwig.pushup.ui.components.Mini
import com.ludwig.pushup.ui.components.MonthGrid
import com.ludwig.pushup.ui.components.MonthHead
import com.ludwig.pushup.ui.components.Note
import com.ludwig.pushup.ui.components.Tiles
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Progress, History and Badges share one screen, like the old "stats" panel with its three modes. */
@Composable
fun ProgressScreen(ctl: AppCtl, mode: Screen) {
    val e = ctl.ex
    // calendar + day editor state (shared by the History list "Edit" button)
    var month by remember { mutableStateOf(Day.today().withDayOfMonth(1)) }
    var sel by rememberSaveable { mutableStateOf(Day.todayKey()) }
    var editing by remember { mutableStateOf(false) }
    ScreenColumn(topGlow(e.acc, .22f)) {
        when (mode) {
            Screen.History -> {
                PageTitle("HIS", "TORY", e.acc)
                CalendarCard(ctl, month, { month = it }, sel, { sel = it; editing = false }, editing) { editing = it }
                HistoryCard(ctl) { k, x ->
                    if (x != ctl.data.current) { if (ctl.engine.running) return@HistoryCard; ctl.setEx(x) }
                    sel = k; month = (Day.parse(k) ?: Day.today()).withDayOfMonth(1); editing = true
                }
            }
            Screen.Badges -> {
                PageTitle("BAD", "GES", e.acc)
                BadgesCard(ctl)
            }
            else -> {
                PageTitle("MY ", "PROGRESS", e.acc)
                ExTabs(ctl)
                ProgressTiles(ctl)
                Glass {
                    CardHead("This week") { Text(Weeks.range(0), color = C.Dim, fontSize = 13.sp) }
                    WeekBody(ctl.data)
                }
                FeelCard(ctl)
                HealthCard(ctl)
                ChartCard(ctl)
                WeightCard(ctl)
            }
        }
    }
}

/** Exercise tabs (choose whose numbers you see). */
@Composable
private fun ExTabs(ctl: AppCtl) {
    val d = ctl.data
    val run = ctl.engine.running
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        d.exercises.forEach { x ->
            val on = x.id == d.current
            Box(
                Modifier.height(40.dp).widthIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).background(if (on) x.acc else Color(0xFF0F0F14))
                    .border(1.dp, if (on) x.acc else Color.White.copy(alpha = .07f), RoundedCornerShape(16.dp))
                    .press({ if (!run) ctl.setEx(x.id) }, enabled = !run || on).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(x.name, color = if (on) Color.Black else if (run) C.Dim.copy(alpha = .4f) else C.Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ProgressTiles(ctl: AppCtl) {
    val d = ctl.data
    val e = ctl.ex
    val log = d.logOf(e.id)
    val tk = Day.todayKey()
    val days = log.filter { it.value.r > 0 }
    val mp = tk.substring(0, 7)
    val rc = Stats.recs(log)
    val x = if (!e.weighted) rc.week.toString() to "Best week" else (if (rc.kg > 0) Fmt.kg(rc.kg) + " lbs" else "0") to "Heaviest"
    Tiles(
        listOf(
            (log[tk]?.r ?: 0).toString() to "Today", days.values.sumOf { it.r }.toString() to "All time",
            days.filterKeys { it.startsWith(mp) }.values.sumOf { it.r }.toString() to "This month", Stats.streak(log).toString() to "Day streak",
            (days.values.maxOfOrNull { it.r } ?: 0).toString() to "Best day", days.size.toString() to "Active days",
            rc.set.toString() to "Best set", x,
        ),
        e.acc,
    )
}

/** Shared calendar: each day gets the colors of the exercises done; tap a day to see / edit it. */
@Composable
private fun CalendarCard(
    ctl: AppCtl, month: LocalDate, setMonth: (LocalDate) -> Unit, sel: String, pick: (String) -> Unit, editing: Boolean, setEditing: (Boolean) -> Unit,
) {
    val d = ctl.data
    val tk = Day.todayKey()
    Glass {
        MonthHead(month, { setMonth(month.minusMonths(1)) }, { setMonth(month.plusMonths(1)) })
        MonthGrid(month, sel, { k ->
            val done = d.doneOn(k)
            val fz = done.maxOfOrNull { d.entry(it.id, k)?.f ?: 0 } ?: 0
            DayLook(
                colors = done.map { it.acc }, text = if (done.isNotEmpty()) Color.Black else C.Dim, bold = done.isNotEmpty(),
                dot = Feel.of(fz)?.color, missed = k < tk && d.missed(k),
            )
        }) { pick(it); ctl.sounds.vib(6) }
        DayDetail(ctl, sel, editing, setEditing)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            d.exercises.forEachIndexed { i, x ->
                if (i > 0) Spacer(Modifier.width(10.dp))
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(5.dp)).background(x.acc)); Spacer(Modifier.width(5.dp))
                Text(x.shortName, color = C.Dim, fontSize = 11.sp)
            }
        }
    }
}

/** "24 push-ups · 3 sets · best set 10 · 2:14 active" */
fun daySum(x: ExDef, s: DayEntry): String =
    "${s.r} ${x.unit} · ${s.s} set" + (if (s.s == 1) "" else "s") + (if (s.L != null && s.R != null) " · left ${s.L} / right ${s.R}" else "") +
        (if ((s.w ?: 0.0) > 0) " · up to " + Fmt.kg(s.w ?: 0.0) + " lbs" else "") + (if ((s.b ?: 0) > 0) " · best set ${s.b}" else "") +
        (if ((s.t ?: 0) > 0) " · " + Fmt.clock((s.t ?: 0).toDouble()) + " active" else "")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayDetail(ctl: AppCtl, k: String, editing: Boolean, setEditing: (Boolean) -> Unit) {
    val d = ctl.data
    val e = ctl.ex
    val s = d.entry(e.id, k)
    val has = (s?.r ?: 0) > 0
    val date = Day.parse(k) ?: Day.today()
    var delArm by remember(k, editing) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Fmt.weekdayLong(date), color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (editing) {
            var r by remember(k, e.id) { mutableStateOf((s?.r ?: 0).toString()) }
            var n by remember(k, e.id) { mutableStateOf((s?.s ?: 0).toString()) }
            var w by remember(k, e.id) { mutableStateOf(Fmt.kg(s?.w ?: d.settingsOf(e).kg)) }
            var f by remember(k, e.id) { mutableIntStateOf(s?.f ?: 0) }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EdBox(e.unit.replaceFirstChar { it.uppercase() }, r, { r = it }, Modifier.weight(1f))
                EdBox("Sets", n, { n = it }, Modifier.weight(1f))
                if (e.weighted) EdBox("Lbs", w, { w = it }, Modifier.weight(1f), true)
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..3).forEach { v ->
                    val fe = Feel.of(v)
                    Mini(fe?.label ?: "No rating", { f = v; ctl.sounds.vib(8) }, primary = f == v, acc = e.acc, small = true, leading = fe?.let { Ic.gauge(it.v) })
                }
            }
            ButtonRow {
                Mini("Save", {
                    val rr = (r.toIntOrNull() ?: 0).coerceAtLeast(0)
                    val nn = (n.toIntOrNull() ?: 0).coerceAtLeast(0)
                    val now = System.currentTimeMillis()
                    val ne = if (rr == 0) DayEntry.tombstone(now) else {
                        var o = s?.copyDay() ?: DayEntry(t = 0)
                        o = o.copy(r = rr, s = if (nn > 0) nn else 1)
                        if (s == null || s.r != rr) o = o.copy(L = null, R = null)
                        o.b?.let { o = o.copy(b = minOf(it, rr)) }
                        if (o.v != null && s != null && s.r != rr && s.r > 0) o = o.copy(v = (o.v!! * rr.toDouble() / s.r).roundToLong())
                        if (e.weighted) {
                            val wv = (w.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            if (wv != (o.w ?: 0.0)) o = o.copy(w = wv, v = (o.r * wv).roundToLong())
                        }
                        o.copy(f = if (f > 0) f else null, m = now)
                    }
                    ctl.repo.update { it.withLog(e.id, k, ne) }
                    ctl.sounds.vib(10)
                    setEditing(false)
                }, primary = true, acc = e.acc)
                Mini("Cancel", { setEditing(false) })
                if (has) Mini(if (delArm) "Tap again to delete" else "Delete", {
                    if (!delArm) delArm = true else { ctl.repo.update { it.withLog(e.id, k, DayEntry.tombstone()) }; setEditing(false) }
                }, danger = true)
            }
        } else {
            val dn = d.doneOn(k)
            if (dn.isEmpty()) Text("no workout this day", color = C.Dim, fontSize = 14.sp)
            dn.forEach { x ->
                val en = d.entry(x.id, k) ?: return@forEach
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 4.dp).size(10.dp).clip(RoundedCornerShape(4.dp)).background(x.acc)); Spacer(Modifier.width(8.dp))
                    FlowRow(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(color = C.Txt, fontWeight = FontWeight.Bold)) { append(x.name) }
                            append(" · " + daySum(x, en) + " ")
                        }, color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp)
                        Feel.of(en.f)?.let { FeelPill(it) }
                    }
                }
            }
            ButtonRow {
                Mini((if (has) "Edit " else "Add ") + e.name.lowercase(), { setEditing(true) })
                if (has) Mini(if (delArm) "Tap again to delete" else "Delete", {
                    if (!delArm) delArm = true else { ctl.repo.update { it.withLog(e.id, k, DayEntry.tombstone()) }; delArm = false }
                }, danger = true)
            }
        }
    }
}

@Composable
private fun EdBox(label: String, v: String, on: (String) -> Unit, m: Modifier, decimal: Boolean = false) {
    Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label.uppercase(), color = C.Dim, fontSize = 11.sp, letterSpacing = 1.3.sp, maxLines = 1)
        Field(v, on, numeric = true, decimal = decimal, size = 20.sp, center = true)
    }
}

/** History list: All or This exercise, 15 at a time, Edit opens the day in the calendar. */
@Composable
private fun HistoryCard(ctl: AppCtl, onEdit: (String, String) -> Unit) {
    val d = ctl.data
    var all by rememberSaveable { mutableStateOf(true) }
    var n by rememberSaveable { mutableIntStateOf(15) }
    val ids = if (all) d.order else listOf(d.current)
    val rows = ids.flatMap { x -> d.logOf(x).filter { it.value.r > 0 }.map { Triple(it.key, x, it.value) } }
        .sortedWith(compareByDescending<Triple<String, String, DayEntry>> { it.first }.thenBy { d.order.indexOf(it.second) })
    Glass {
        CardHead("History") {
            Mini("All", { all = true; n = 15 }, primary = all, acc = ctl.ex.acc, small = true)
            Spacer(Modifier.width(8.dp))
            Mini("This exercise", { all = false; n = 15 }, primary = !all, acc = ctl.ex.acc, small = true)
        }
        if (rows.isEmpty()) Note("No workouts yet", top = 0.dp)
        rows.take(n).forEach { (k, x, en) ->
            val ex = d.ex(x) ?: return@forEach
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(ex.acc)); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(ex.name, color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Fmt.weekdayShort(Day.parse(k) ?: Day.today()) + " · ${en.r} ${ex.unit} · ${en.s} set" + (if (en.s == 1) "" else "s") +
                                (if ((en.w ?: 0.0) > 0) " · " + Fmt.kg(en.w ?: 0.0) + " lbs" else "") + " ",
                            Modifier.weight(1f, fill = false), color = C.Dim, fontSize = 13.sp, lineHeight = 17.sp,
                        )
                        Feel.of(en.f)?.let { FeelPill(it) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Mini("Edit", { onEdit(k, x) }, small = true)
            }
        }
        if (rows.size > n) ButtonRow { Mini("Show more", { n += 15 }) }
    }
}

/** How the last 14 rated workouts felt. */
@Composable
private fun FeelCard(ctl: AppCtl) {
    val log = ctl.data.logOf(ctl.ex.id)
    val rows = log.filter { it.value.r > 0 && Feel.of(it.value.f) != null }.toSortedMap().map { it.key to Feel.of(it.value.f)!! }
    val last = rows.takeLast(14)
    val l3 = last.takeLast(3)
    val hint = when {
        l3.size == 3 && l3.all { it.second == Feel.Easy } -> "Ready to level up"
        l3.size == 3 && l3.all { it.second == Feel.Hard } -> "Maybe ease off a bit"
        else -> ""
    }
    Glass {
        CardHead("How it felt", Ic.pulse) { Text(hint, color = C.Dim, fontSize = 13.sp) }
        if (last.isEmpty()) { Note("After each workout, tap Hard, Normal or Easy. Your answers show up here and on the calendar.", top = 0.dp); return@Glass }
        FeelStrip(last.map { it.second })
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
            listOf(Feel.Easy to "easy", Feel.Normal to "normal", Feel.Hard to "hard").forEach { (f, l) ->
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = C.Txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)) { append(last.count { it.second == f }.toString() + " ") }
                    append(l)
                }, color = C.Dim, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeelStrip(list: List<Feel>) {
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { f ->
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(f.color.copy(alpha = .18f)).border(1.dp, f.color.copy(alpha = .45f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.gauge(f.v), null, Modifier.size(20.dp), tint = f.color) }
        }
    }
}

/** Samsung Health: steps today, heart rate, 14-day steps, and the connect buttons. */
@Composable
private fun HealthCard(ctl: AppCtl) {
    val st = ctl.health.status
    val d = ctl.data
    Glass {
        CardHead("Samsung Health")
        if (!st.sup && !st.sensor) { Note("Samsung Health sync needs Android 14 or newer.", top = 0.dp); return@Glass }
        if (st.sup && st.granted == 0) {
            Note("See your steps, heart rate and weight here, and send your workouts to Samsung Health.", top = 0.dp)
            if (ctl.health.tried) Note("The permission was not given. Tap Open Health Connect and allow IronFast.")
            ButtonRow {
                Mini("Connect", { ctl.connectHealth() }, primary = true, acc = ctl.ex.acc)
                if (ctl.health.tried) Mini("Open Health Connect", { ctl.openHealthSettings() })
            }
            return@Glass
        }
        val tk = Day.todayKey()
        val live = ctl.health.live
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (st.act && st.sensor) { LiveDot(C.Mint); Spacer(Modifier.width(8.dp)) }
            val steps = com.ludwig.pushup.logic.stepsOn(d, tk, live)
            Text(if (live >= 0 || steps > 0) Fmt.n(steps) else "–", color = C.Mint, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(8.dp))
            Text("steps today", color = C.Dim, fontSize = 14.sp)
        }
        val hr = d.hc?.hr
        if (hr != null && (hr.last != null || hr.avg != null)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                if (hr.last != null) Text(buildAnnotatedString {
                    append("❤️ "); withStyle(SpanStyle(color = C.Txt)) { append(hr.last.toString()) }
                    append(" bpm " + if (System.currentTimeMillis() - (hr.at ?: 0) < 3_600_000) "now" else "at " + Fmt.time(hr.at ?: 0))
                }, color = C.Dim, fontSize = 14.sp)
                if (hr.avg != null) Text(buildAnnotatedString {
                    append("avg "); withStyle(SpanStyle(color = C.Txt)) { append(hr.avg.toString()) }
                    if (hr.min != null) append(" · ${hr.min}–${hr.max}")
                }, color = C.Dim, fontSize = 14.sp)
            }
        }
        if (d.hc != null) {
            val days = (13 downTo 0).map { Day.today().minusDays(it.toLong()) }
            val vals = days.map { com.ludwig.pushup.logic.stepsOn(d, Day.key(it), live).toFloat() }
            val mx = maxOf(1000f, vals.max())
            StepBars(days, vals, mx, C.Mint, 0f)
        }
        val notes = buildList {
            if (st.write) add("Workouts are sent to Samsung Health")
            if (st.granted < st.all) add("Some permissions are off")
            if (!st.act && st.sensor) add("Live steps are off")
            if (!d.hc?.err.isNullOrEmpty()) add("Could not read everything")
        }
        Note(notes.joinToString(" · "))
        ButtonRow {
            Mini("Refresh", { ctl.refreshHealth() })
            Mini("Permissions", { ctl.openHealthSettings() })
            if (!st.act && st.sensor) Mini("Turn on live steps", { ctl.connectHealth() }, primary = true, acc = ctl.ex.acc)
        }
    }
}

/** 14 day step bars with weekday letters (today bright), optional dashed goal line. */
@Composable
fun StepBars(days: List<LocalDate>, vals: List<Float>, mx: Float, color: Color, goal: Float) {
    val tk = Day.today()
    Box(Modifier.fillMaxWidth().height(120.dp).padding(top = 6.dp)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(100.dp)) {
            val bw = size.width / days.size
            vals.forEachIndexed { i, v ->
                val hh = (v / mx * size.height * .92f).coerceAtLeast(1.5f)
                drawRoundRect(
                    color.copy(alpha = if (days[i] == tk) 1f else .45f), androidx.compose.ui.geometry.Offset(i * bw + 3.dp.toPx(), size.height - hh),
                    androidx.compose.ui.geometry.Size(bw - 6.dp.toPx(), hh), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                )
            }
            if (goal > 0 && goal <= mx) {
                val y = size.height - goal / mx * size.height * .92f
                drawLine(
                    Color.White.copy(alpha = .5f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }
        }
        Row(Modifier.fillMaxWidth().align(Alignment.BottomStart)) {
            days.forEachIndexed { i, dd ->
                Text(if (i % 2 == 0 || dd == tk) Fmt.narrowWeekday(dd) else "", Modifier.weight(1f), color = C.Dim, fontSize = 9.sp, textAlign = TextAlign.Center)
            }
        }
        Text(Fmt.n(mx.roundToInt()), Modifier.align(Alignment.TopEnd), color = C.Dim, fontSize = 9.sp)
    }
}

/** Weekly progress: 8 weeks of reps (or heaviest lbs). */
@Composable
private fun ChartCard(ctl: AppCtl) {
    val e = ctl.ex
    var kgMode by remember(e.id) { mutableStateOf(false) }
    val log = ctl.data.logOf(e.id)
    val cur = Day.weekStart(Day.today())
    val items = (7 downTo 0).map { w ->
        val s = cur.minusWeeks(w.toLong())
        var v = 0.0
        for (j in 0 until 7) {
            val en = log[Day.key(s.plusDays(j.toLong()))] ?: continue
            v = if (kgMode) maxOf(v, en.w ?: 0.0) else v + en.r
        }
        Triple(v.toFloat(), if (v > 0) (if (kgMode) Fmt.kg(v) else Fmt.n(v.toLong())) else "", if (w == 0) "This wk" else Fmt.numericMonthDay(s))
    }
    Glass {
        CardHead("Weekly progress") {
            if (e.weighted) {
                Mini("Reps", { kgMode = false }, primary = !kgMode, acc = e.acc, small = true)
                Spacer(Modifier.width(8.dp))
                Mini("Lbs", { kgMode = true }, primary = kgMode, acc = e.acc, small = true)
            }
        }
        BarChart(items, e.acc, 7)
    }
}

/** Body weight: enter a value for a day, see the chart and the last 5. */
@Composable
private fun WeightCard(ctl: AppCtl) {
    val d = ctl.data
    val ks = d.bwKeys()
    var v by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(Day.todayKey()) }
    var delK by remember { mutableStateOf("") }
    Glass {
        CardHead("Body weight") {
            if (ks.isNotEmpty()) {
                val last = d.bw[ks.last()]!!.w
                val first = d.bw[ks.first()]!!.w
                val df = ((last - first) * 10).roundToInt() / 10.0
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = C.Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)) { append(Fmt.kg(last)) }
                    append(" lbs")
                    if (ks.size > 1) append(" · " + (if (df > 0) "+" else "") + Fmt.kg(df) + " since " + Fmt.monthDay(Day.parse(ks.first())!!))
                }, color = C.Dim, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Field(v, { v = it }, Modifier.width(110.dp), placeholder = "lbs", decimal = true)
            DateField(day, { day = it }, max = Day.todayKey())
            Mini("Save", {
                val x = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                if (x > 0 && x < 1500) { ctl.saveWeight(day, x); v = ""; delK = "" }
            }, primary = true, acc = ctl.ex.acc)
        }
        if (ks.isEmpty()) { Note("Enter your weight to start the chart"); return@Glass }
        val pts = ks.takeLast(30).map { Day.startMs(Day.parse(it)!!) to d.bw[it]!!.w }
        Spacer(Modifier.height(8.dp))
        LineChart(pts, C.Cyan)
        ks.takeLast(5).reversed().forEach { k ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.weekdayShort(Day.parse(k)!!), Modifier.weight(1f), color = C.Dim, fontSize = 13.sp)
                Text(Fmt.kg(d.bw[k]!!.w) + " lbs", color = C.Txt, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Text(if (delK == k) "Tap again" else "✕", Modifier.press({ if (delK != k) delK = k else { ctl.deleteWeight(k); delK = "" } }),
                    color = C.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** All badges; earned ones shine and replay their pop-up, others show progress. */
@Composable
private fun BadgesCard(ctl: AppCtl) {
    val d = ctl.data
    val n = Badges.all.count { d.badges[it.id] != null }
    Glass {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.End) { Text("$n of ${Badges.all.size}", color = C.Dim, fontSize = 13.sp) }
        Badges.all.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { b ->
                    val at = d.badges[b.id]
                    val on = at != null
                    val p = if (on) 1L to 1L else runCatching { b.progress(d) }.getOrDefault(0L to 1L)
                    Column(
                        Modifier.weight(1f).press({
                            if (on) ctl.replayBadge(b) else ctl.toast(b.how + " · " + Fmt.n(minOf(p.first, p.second)) + " / " + Fmt.n(p.second))
                        }),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Medal(b, on)
                        Text(b.name, color = if (on) C.Txt else C.Dim, fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (on) Text(Fmt.monthDay(Day.ofMillis(at!!)), color = C.Dim, fontSize = 9.5.sp)
                        else Box(Modifier.fillMaxWidth(.7f).height(4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1B1B20))) {
                            Box(Modifier.fillMaxWidth((p.first.toFloat() / p.second).coerceIn(0f, 1f)).height(4.dp).background(Color(0xFF5B5B66)))
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

