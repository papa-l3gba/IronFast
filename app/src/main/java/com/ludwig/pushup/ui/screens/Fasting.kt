package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fast
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.logic.FASTING_STAGES
import com.ludwig.pushup.logic.fastingStage
import com.ludwig.pushup.logic.fastsOn
import com.ludwig.pushup.ui.components.CardEdge
import com.ludwig.pushup.ui.components.CardFill
import com.ludwig.pushup.ui.components.ButtonRow
import com.ludwig.pushup.ui.components.CardHead
import com.ludwig.pushup.ui.components.DateField
import com.ludwig.pushup.ui.components.DayLook
import com.ludwig.pushup.ui.components.Field
import com.ludwig.pushup.ui.components.Glass
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Mini
import com.ludwig.pushup.ui.components.MonthGrid
import com.ludwig.pushup.ui.components.MonthHead
import com.ludwig.pushup.ui.components.Note
import com.ludwig.pushup.ui.components.ProgressRing
import com.ludwig.pushup.ui.components.Tiles
import com.ludwig.pushup.ui.components.TimeField
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Goal chips and the slider stops (1–24 h by the hour, then up to 7 days). */
val FGOALS = listOf(12.0, 16.0, 18.0, 20.0, 24.0, 36.0, 48.0, 72.0)
val FGV = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 30, 36, 42, 48, 60, 72, 84, 96, 120, 144, 168).map { it.toDouble() }
fun nearestIndex(list: List<Double>, v: Double): Int = list.indices.minByOrNull { abs(list[it] - v) } ?: 0

/** "How long ago" stops: every 15 minutes up to 12 hours, then every hour up to 3 days (minutes). */
private val FAGO: List<Int> = (0..48).map { it * 15 } + (13..72).map { it * 60 }

private fun agoText(ms: Long): String {
    val m = (ms / 60000.0).roundToInt()
    if (m < 1) return "Just now"
    val d = m / 1440; val h = (m / 60) % 24; val mm = m % 60
    return (if (d > 0) "${d}d " else "") + (if (d > 0 || h > 0) "${h}h " else "") + (if (mm > 0 && d == 0) "${mm}m" else "") + " ago"
}

/** Days back from today (0, 1 or 2) of a moment. */
private fun dayBack(ms: Long): Int {
    val d0 = Day.startMs(Day.today())
    return ceil((d0 - ms) / 86_400_000.0).toInt().coerceIn(0, 2)
}

private fun atDayTime(back: Int, h: Int, m: Int): Long = Day.millis(Day.today().minusDays(back.toLong()).atTime(h, m))

/** The sheet under the ring. */
private sealed class Sheet {
    data class Pick(val edit: Boolean, val ms: Long, val day: Int) : Sheet()
    data class End(val s: Long, val e: Long, val arm: Boolean = false, val err: String = "") : Sheet()
}

/** Fast being added / edited in the calendar. */
private data class FEdit(val id: String?, val s: Long, val e: Long, val g: Double, val err: String = "", val arm: Boolean = false)

@Composable
fun FastingScreen(ctl: AppCtl) {
    val d = ctl.data
    val f = d.fast
    val now = rememberNow()
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var goalDlg by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(Day.today().withDayOfMonth(1)) }
    var sel by remember { mutableStateOf(Day.todayKey()) }
    var edit by remember { mutableStateOf<FEdit?>(null) }
    val on = f.cur > 0
    if (!on && (sheet is Sheet.End || (sheet as? Sheet.Pick)?.edit == true)) sheet = null

    ScreenColumn(topGlow(C.Green, .2f)) {
        PageTitle("FAST", "ING", C.Green)
        // ---- ring ----
        val el = if (on) (now - f.cur).coerceAtLeast(0L) else 0L
        val gms = (f.g * 3_600_000).toLong()
        val done = on && el >= gms
        val frac = if (on) (el.toFloat() / gms).coerceIn(0f, 1f) else 0f
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = min(maxWidth, 470.dp)
            val k = (size.value / 340f).coerceIn(.8f, 1.3f)
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().padding(size * .07f).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF0C1A11), Color(0xFF050806)))))
                ProgressRing(frac, C.GreenDark, C.GreenLight, Modifier.fillMaxSize(), track = Color(0xFF14532D).copy(alpha = .45f), radius = 90f, stroke = 12f, head = on)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (on) (if (done) "Goal reached!" else "Fasting") else "Not fasting", color = if (done) Color(0xFFFDE047) else C.GreenLight,
                        fontSize = (14 * k).sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    val big = if (on) Fmt.bigClock(el) else lastSince(d.fast.live, now)
                    Text(big, color = C.Txt, fontSize = ((if (big.length > 8) 44 else 58) * k).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    val sub = if (on) (if (done) "+" + Fmt.dur(el - gms) + " over your " + Fmt.goalText(f.g) + " goal" else Fmt.dur(gms - el) + " to go · " + (frac * 100).toInt() + "%")
                    else if (d.fast.live.isNotEmpty()) "since your last fast" else "Goal " + Fmt.goalText(f.g)
                    Text(sub, color = C.Dim, fontSize = (14 * k).sp)
                    if (on) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(C.Green); Spacer(Modifier.width(6.dp))
                        Text(fastingStage(Fmt.hours(el)), color = C.GreenLight, fontSize = (13 * k).sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        // ---- stages ----
        val hh = Fmt.hours(el)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FASTING_STAGES.filter { it.first <= maxOf(24.0, f.g) }.forEach { (h, _) ->
                val lit = on && hh >= h
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)).background(if (lit) C.Green else Color(0xFF1B1B20)))
                    Text("${h}h", Modifier.padding(top = 5.dp), color = if (lit) C.Txt else C.Dim, fontSize = 10.sp)
                }
            }
        }
        // ---- start / goal times ----
        if (on) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeBox("Started", Fmt.dayName(f.cur) + ", " + Fmt.time(f.cur), Modifier.weight(1f), true) { sheet = Sheet.Pick(true, f.cur / 60000 * 60000, dayBack(f.cur)) }
            TimeBox("Goal at", Fmt.dayName(f.cur + gms) + ", " + Fmt.time(f.cur + gms), Modifier.weight(1f), false) {}
        }
        // ---- the sheet ----
        when (val s = sheet) {
            is Sheet.Pick -> PickSheet(ctl, s, { sheet = it }) { sheet = null }
            is Sheet.End -> EndSheet(ctl, s, { sheet = it }) { sheet = null; sel = Day.keyOf(s.e); month = Day.ofMillis(s.e).withDayOfMonth(1) }
            null -> {}
        }
        // ---- goal ----
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF101712), Color(0xFF08090A))))
                .border(1.dp, C.Green.copy(alpha = .22f), RoundedCornerShape(22.dp)).press({ goalDlg = true; ctl.sounds.vib(6) }, .98f).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("FASTING GOAL", color = C.Dim, fontSize = 11.sp, letterSpacing = 2.2.sp, fontWeight = FontWeight.Bold)
                Text(Fmt.goalLong(f.g), color = C.Green, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
            ChangeChip(C.Green, C.GreenLight)
        }
        if (sheet == null) {
            BigButton(if (on) "END FAST" else "START FAST", on) {
                if (!on) ctl.fastStart(System.currentTimeMillis())
                else sheet = Sheet.End(f.cur, System.currentTimeMillis() / 60000 * 60000 + 59999)
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Green.copy(alpha = .08f)).dashedBorder(C.Green.copy(alpha = .55f))
                    .press({
                        sheet = if (on) Sheet.Pick(true, f.cur / 60000 * 60000, dayBack(f.cur))
                        else { val ms = (System.currentTimeMillis() - 2 * 3_600_000) / 900_000 * 900_000; Sheet.Pick(false, ms, dayBack(ms)) }
                    }, .97f).padding(12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.clock, null, Modifier.size(16.dp), tint = C.GreenLight); Spacer(Modifier.width(8.dp))
                Text(if (on) "Change start time" else "I started earlier · set my start time", color = C.GreenLight, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        // ---- notify toggle ----
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D0F0E)).border(1.dp, C.Line, RoundedCornerShape(16.dp))
                .press({ ctl.toggleFastNotify() }, .98f).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.bellSmall, null, Modifier.size(18.dp), tint = C.Green); Spacer(Modifier.width(8.dp))
            Text("Notify me when my fast starts and when I reach my goal", Modifier.weight(1f), color = C.Txt, fontSize = 13.sp)
            Spacer(Modifier.width(10.dp))
            Switch2(f.notify, C.Green)
        }

        WaterCard(ctl)
        WeightFastCard(ctl)
        FastTiles(ctl)
        // ---- calendar ----
        Glass {
            MonthHead(month, { month = month.minusMonths(1) }, { month = month.plusMonths(1) })
            MonthGrid(month, sel, { k ->
                val fs = fastsOn(d, k)
                if (fs.isEmpty()) DayLook() else {
                    val best = fs.maxOf { it.length.toDouble() / (it.g * 3_600_000) }
                    val endMs = fs.filter { Day.keyOf(it.e) == k }.maxOfOrNull { it.length } ?: 0L
                    DayLook(listOf(if (best >= 1) C.Green else Color(0xFF14532D)), if (best >= 1) Color.Black else Color.White, best >= 1, if (endMs > 0) Fmt.short(endMs) else null)
                }
            }) { sel = it; edit = null; ctl.sounds.vib(6) }
            FastDetail(ctl, sel, edit) { edit = it }
        }
        // ---- recent fasts ----
        Glass {
            CardHead("Recent fasts")
            val r = d.fast.live.sortedByDescending { it.e }.take(7)
            if (r.isEmpty()) Note("Your finished fasts show up here.", top = 0.dp)
            r.forEach { x ->
                val p = x.length.toDouble() / (x.g * 3_600_000)
                Row(
                    Modifier.fillMaxWidth().press({ sel = Day.keyOf(x.e); month = Day.ofMillis(x.e).withDayOfMonth(1); edit = null }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(Fmt.dayName(x.e), Modifier.width(96.dp), color = C.Dim, fontSize = 13.sp, maxLines = 1)
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x5514532D))) {
                        Box(Modifier.fillMaxWidth(p.toFloat().coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(9.dp)).background(Brush.horizontalGradient(listOf(C.GreenDark, C.Green))))
                    }
                    val txt = Fmt.dur(x.length).let { if (x.length >= 86_400_000) it.replace(Regex(" \\d+m$"), "") else it }
                    Text(txt, Modifier.width(70.dp), color = if (p >= 1) C.Green else C.Txt, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                }
            }
        }
    }
    if (goalDlg) GoalDialog(ctl) { goalDlg = false }
}

private fun lastSince(l: List<Fast>, now: Long): String {
    if (l.isEmpty()) return "0:00"
    val e = l.maxOf { it.e }
    val m = ((now - e) / 60000).coerceAtLeast(0)
    return "${m / 60}:" + Fmt.pad((m % 60).toInt())
}

@Composable
private fun TimeBox(label: String, v: String, m: Modifier, editable: Boolean, onClick: () -> Unit) {
    Column(
        m.clip(RoundedCornerShape(16.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(16.dp)).press(onClick, .97f, editable).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label.uppercase(), Modifier.weight(1f), color = C.Dim, fontSize = 10.sp, letterSpacing = 1.6.sp)
            if (editable) Icon(Ic.pencil, null, Modifier.size(13.dp), tint = C.GreenLight)
        }
        Text(v, Modifier.padding(top = 2.dp), color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ChangeChip(c: Color, light: Color, label: String = "Change") {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = .12f)).border(1.dp, c.copy(alpha = .4f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.pencil, null, Modifier.size(15.dp), tint = light); Spacer(Modifier.width(6.dp))
        Text(label, color = light, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun BigButton(t: String, outline: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(34.dp)).background(if (outline) Color(0xFF101014) else C.Green)
            .then(if (outline) Modifier.border(1.dp, C.Green, RoundedCornerShape(34.dp)) else Modifier).press(onClick, .96f),
        contentAlignment = Alignment.Center,
    ) { Text(t, color = if (outline) C.Green else Color.Black, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.5.sp) }
}

@Composable
fun Switch2(on: Boolean, c: Color) {
    val x by androidx.compose.animation.core.animateDpAsState(if (on) 18.dp else 0.dp, label = "sw")
    Box(Modifier.width(44.dp).height(26.dp).clip(RoundedCornerShape(26.dp)).background(if (on) c else Color(0xFF26262E)).padding(3.dp)) {
        Box(Modifier.padding(start = x).size(20.dp).clip(CircleShape).background(Color.White))
    }
}

fun Modifier.dashedBorder(c: Color): Modifier = this.dashed(c, 16.dp)

/** Pick when the fast started: slider (how long ago), exact time, day. */
@Composable
private fun PickSheet(ctl: AppCtl, p: Sheet.Pick, set: (Sheet?) -> Unit, close: () -> Unit) {
    val now = System.currentTimeMillis()
    val ok = p.ms <= now
    val ago = now - p.ms
    SheetBox {
        Text(if (p.edit) "Change start time" else "When did you start fasting?", color = C.Txt, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(agoText(ago), Modifier.padding(top = 10.dp), color = C.Green, fontSize = 26.sp, fontWeight = FontWeight.Black)
        val idx = FAGO.indices.minByOrNull { abs(FAGO[it] - ago / 60000.0) } ?: 0
        var last by remember { mutableIntStateOf(idx) }
        Slider(
            idx.toFloat(), { v ->
                val i = v.roundToInt().coerceIn(0, FAGO.lastIndex)
                if (i != last) { last = i; ctl.sounds.vib(3) }
                val ms = (System.currentTimeMillis() - FAGO[i] * 60000L) / 60000 * 60000
                set(p.copy(ms = ms, day = dayBack(ms)))
            },
            valueRange = 0f..FAGO.lastIndex.toFloat(), steps = FAGO.size - 2,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = C.Green, inactiveTrackColor = Color(0xFF1B1B20), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("Just now", Modifier.weight(1f), color = C.Dim, fontSize = 11.sp)
            Text("3 days ago", color = C.Dim, fontSize = 11.sp)
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("or exact time", color = C.Dim, fontSize = 13.sp); Spacer(Modifier.width(10.dp))
            val dt = Day.dateTime(p.ms)
            TimeField(dt.hour, dt.minute, { h, m ->
                var ms = atDayTime(p.day, h, m)
                var day = p.day
                if (day == 0 && ms > System.currentTimeMillis()) { day = 1; ms = atDayTime(1, h, m) }
                set(p.copy(ms = ms, day = day))
            })
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Today", "Yesterday", "2 days ago").forEachIndexed { i, l ->
                Mini(l, {
                    val dt = Day.dateTime(p.ms)
                    set(p.copy(day = i, ms = atDayTime(i, dt.hour, dt.minute)))
                }, Modifier.weight(1f), primary = p.day == i, acc = C.Green, small = true)
            }
        }
        Text(if (ok) "Started " + Fmt.dayName(p.ms) + " at " + Fmt.time(p.ms) else "That time is in the future",
            Modifier.padding(top = 10.dp), color = if (ok) C.GreenLight else C.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        ButtonRow {
            Mini(if (p.edit) "Save" else "Start fast", {
                if (p.ms > System.currentTimeMillis()) return@Mini
                if (p.edit) ctl.fastChangeStart(p.ms) else ctl.fastStart(p.ms)
                close()
            }, primary = true, acc = C.Green)
            Mini("Cancel", close)
        }
    }
}

/** Save the fast: duration, start / end you can fix, keep going or discard. */
@Composable
private fun EndSheet(ctl: AppCtl, p: Sheet.End, set: (Sheet?) -> Unit, saved: () -> Unit) {
    val keep = { set(null) }
    val g = ctl.data.fast.g
    val dur = p.e - p.s
    val ok = p.e > p.s
    SheetBox {
        Text("Save this fast?", color = C.Txt, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (ok) Fmt.dur(dur) else "–", Modifier.padding(top = 8.dp), color = C.Green, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (ok && dur >= g * 3_600_000) "goal of " + Fmt.goalText(g) + " reached" else "goal " + Fmt.goalText(g), color = C.Dim, fontSize = 13.sp)
        DateTimeRow("Started", p.s) { set(p.copy(s = it, err = "")) }
        DateTimeRow("Ended", p.e) { set(p.copy(e = it, err = "")) }
        val err = p.err.ifEmpty { if (ok) "" else "The end must be after the start" }
        if (err.isNotEmpty()) Text(err, Modifier.padding(top = 10.dp), color = C.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        ButtonRow {
            Mini("Save fast", {
                val now = System.currentTimeMillis()
                val e = if (p.e > now) minOf(now, p.e) else p.e
                when {
                    e <= p.s -> set(p.copy(err = "The end must be after the start"))
                    e > now + 60000 -> set(p.copy(err = "The end can't be in the future"))
                    else -> { ctl.fastSaveEnd(p.s, e); saved() }
                }
            }, primary = true, acc = C.Green)
            Mini("Keep fasting", keep)
            Mini(if (p.arm) "Tap again to discard" else "Discard", { if (!p.arm) set(p.copy(arm = true)) else ctl.fastDiscard() }, danger = true)
        }
    }
}

@Composable
private fun SheetBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0D0F0E)).border(1.dp, C.Green.copy(alpha = .35f), RoundedCornerShape(20.dp)).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** Date + time pickers for one moment. */
@Composable
fun DateTimeRow(label: String, ms: Long, onChange: (Long) -> Unit) {
    val dt = Day.dateTime(ms)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(label.uppercase(), color = C.Dim, fontSize = 11.sp, letterSpacing = 1.3.sp)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField(Day.key(dt.toLocalDate()), { k -> Day.parse(k)?.let { onChange(Day.millis(it.atTime(dt.hour, dt.minute))) } }, Modifier.weight(1f), 16.sp, Day.todayKey())
            TimeField(dt.hour, dt.minute, { h, m -> onChange(Day.millis(dt.toLocalDate().atTime(h, m))) }, Modifier.weight(1f), 16.sp)
        }
    }
}

/** Water today: tap a glass, or − / + 1 glass. */
@Composable
private fun WaterCard(ctl: AppCtl) {
    val n = ctl.data.waterToday()
    Glass {
        CardHead("Water today", Ic.drop) {
            Text(buildAnnotatedString { withStyle(SpanStyle(color = C.Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)) { append(n.toString()) }; append(" / ${AppCtl.WATER_GOAL} glasses") },
                color = C.Dim, fontSize = 13.sp)
        }
        val total = maxOf(AppCtl.WATER_GOAL, n)
        total.let { t ->
            (0 until t).chunked(8).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { i -> Glass(i < n, Modifier.weight(1f)) { ctl.sounds.vib(10); ctl.setWater(if (i + 1 == n) i else i + 1) } }
                    repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        ButtonRow {
            Mini("−", { ctl.sounds.vib(6); ctl.setWater(n - 1) })
            Mini("+ 1 glass", { ctl.sounds.vib(10); ctl.setWater(n + 1) }, primary = true, acc = C.Water)
        }
    }
}

@Composable
private fun Glass(full: Boolean, m: Modifier, onClick: () -> Unit) {
    val fill by androidx.compose.animation.core.animateFloatAsState(if (full) 1f else 0f, androidx.compose.animation.core.spring(.5f, 300f), label = "glass")
    Box(m.aspectRatio(.75f).press(onClick, .9f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize(.84f).aspectRatio(.75f)) {
            val sx = size.width / 30f; val sy = size.height / 40f
            val path = Path().apply {
                moveTo(4 * sx, 3 * sy); lineTo(26 * sx, 3 * sy); lineTo(23.4f * sx, 36 * sy); lineTo(21.4f * sx, 37.8f * sy)
                lineTo(8.6f * sx, 37.8f * sy); lineTo(6.6f * sx, 36 * sy); close()
            }
            if (fill > 0.01f) {
                clipPath(path) {
                    val top = 12 * sy + (28 * sy) * (1 - fill)
                    drawRect(C.Water, Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, size.height - top))
                }
            }
            drawPath(path, Color(0xFF2A3B47), style = Stroke(1.6f * sx, join = StrokeJoin.Round))
        }
    }
}

/** Weight line over 30 days with hours fasted as bars. */
@Composable
private fun WeightFastCard(ctl: AppCtl) {
    val d = ctl.data
    var v by remember { mutableStateOf("") }
    val days = (29 downTo 0).map { Day.key(Day.today().minusDays(it.toLong())) }
    val hrs = HashMap<String, Double>()
    d.fast.live.forEach { x -> val k = Day.keyOf(x.e); hrs[k] = maxOf(hrs[k] ?: 0.0, Fmt.hours(x.length)) }
    val ws = days.filter { (d.bw[it]?.w ?: 0.0) > 0 }
    val all = d.bwKeys()
    val lastW = all.lastOrNull()?.let { d.bw[it]?.w } ?: 0.0
    Glass {
        CardHead("Weight & fasting") {
            if (lastW > 0) Text(buildAnnotatedString {
                withStyle(SpanStyle(color = C.Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)) { append(Fmt.kg(lastW)) }
                append(" lbs")
                if (ws.size > 1) {
                    val df = ((d.bw[ws.last()]!!.w - d.bw[ws.first()]!!.w) * 10).roundToInt() / 10.0
                    append(" · ")
                    withStyle(SpanStyle(color = if (df <= 0) C.Mint else C.Danger)) { append((if (df > 0) "+" else "") + Fmt.kg(df)) }
                    append(" in 30 days")
                }
            }, color = C.Dim, fontSize = 13.sp)
        }
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            val mh = maxOf(24.0, days.maxOf { hrs[it] ?: 0.0 })
            var mn = 0.0; var mx = 0.0
            if (ws.isNotEmpty()) { mn = ws.minOf { d.bw[it]!!.w }; mx = ws.maxOf { d.bw[it]!!.w }; if (mx - mn < 4) { mn -= 2; mx += 2 } }
            Canvas(Modifier.fillMaxSize()) {
                val sx = size.width / 300f; val sy = size.height / 150f
                fun x(i: Int) = (10 + i * (280f / 29)) * sx
                days.forEachIndexed { i, k ->
                    val h = hrs[k] ?: 0.0
                    if (h > 0) {
                        val bh = (h / mh * 60).toFloat() * sy
                        drawRoundRect(C.Green.copy(alpha = .55f), Offset(x(i) - 3.5f * sx, 140 * sy - bh), androidx.compose.ui.geometry.Size(7 * sx, bh), androidx.compose.ui.geometry.CornerRadius(2 * sx))
                    }
                }
                if (ws.isNotEmpty()) {
                    fun y(w: Double) = (14 + ((mx - w) / (mx - mn)).toFloat() * 70) * sy
                    val path = Path()
                    ws.forEachIndexed { j, k -> val px = x(days.indexOf(k)); val py = y(d.bw[k]!!.w); if (j == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                    drawPath(path, Color(0xFFE5FBE9), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    ws.forEach { k -> drawCircle(Color(0xFFE5FBE9), 3.dp.toPx(), Offset(x(days.indexOf(k)), y(d.bw[k]!!.w))) }
                }
                drawLine(Color(0xFF1B1B20), Offset(6 * sx, 140.5f * sy), Offset(294 * sx, 140.5f * sy), 1f)
            }
            if (ws.isNotEmpty()) {
                Text(Fmt.kg(mx), Modifier.align(Alignment.TopStart), color = C.Dim, fontSize = 9.sp)
                Text(Fmt.kg(mn), Modifier.align(Alignment.TopStart).padding(top = 80.dp), color = C.Dim, fontSize = 9.sp)
            } else Text("Add your weight below to see it here", Modifier.align(Alignment.Center).padding(bottom = 30.dp), color = C.Dim, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
            Legend(Color(0xFFE5FBE9), "Weight"); Legend(C.Green.copy(alpha = .6f), "Hours fasted")
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Field(v, { v = it }, Modifier.width(110.dp), placeholder = "lbs", decimal = true)
            Mini("Save weight", {
                val x = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                if (x > 0 && x < 1500) { ctl.saveWeight(Day.todayKey(), x); v = ""; ctl.toast("Weight saved"); ctl.checkBadgesSoon() }
            }, primary = true, acc = C.Green)
        }
    }
}

@Composable
fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Spacer(Modifier.width(5.dp))
        Text(t, color = C.Dim, fontSize = 12.sp)
    }
}

@Composable
private fun FastTiles(ctl: AppCtl) {
    val l = ctl.data.fast.live
    val tk = Day.todayKey()
    val okDay = l.filter { it.reachedGoal }.map { Day.keyOf(it.e) }.toSet()
    var dd = Day.today()
    if (tk !in okDay) dd = dd.minusDays(1)
    var s = 0
    while (Day.key(dd) in okDay) { s++; dd = dd.minusDays(1) }
    val lg = l.maxOfOrNull { it.length } ?: 0L
    val cut = System.currentTimeMillis() - 7 * 86_400_000L
    val wk = l.filter { it.e >= cut }.map { it.length }
    val av = if (wk.isEmpty()) 0.0 else wk.average()
    Tiles(
        listOf(s.toString() to "Day streak", l.size.toString() to "Fasts done", Fmt.short(lg) to "Longest", ((Fmt.hours(av.toLong()) * 10).roundToInt() / 10.0).toString().removeSuffix(".0") + "h" to "7-day average"),
        C.Green,
    )
}

/** The chosen day's fasts, with Edit / Add a fast. */
@Composable
private fun FastDetail(ctl: AppCtl, k: String, edit: FEdit?, setEdit: (FEdit?) -> Unit) {
    val d = ctl.data
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (edit != null) {
            Text(if (edit.id != null) "Edit fast" else "Add a fast", color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            DateTimeRow("Started", edit.s) { setEdit(edit.copy(s = it, err = "")) }
            DateTimeRow("Ended", edit.e) { setEdit(edit.copy(e = it, err = "")) }
            GoalChips(edit.g, Modifier.padding(top = 10.dp)) { setEdit(edit.copy(g = it)) }
            if (edit.err.isNotEmpty()) Note(edit.err, color = C.Danger)
            ButtonRow {
                Mini("Save", {
                    when {
                        edit.e <= edit.s -> setEdit(edit.copy(err = "The end must be after the start"))
                        edit.e > System.currentTimeMillis() + 60000 -> setEdit(edit.copy(err = "The end can't be in the future"))
                        else -> { ctl.saveFast(edit.id, edit.s, edit.e, edit.g); setEdit(null) }
                    }
                }, primary = true, acc = C.Green)
                Mini("Cancel", { setEdit(null) })
                if (edit.id != null) Mini(if (edit.arm) "Tap again to delete" else "Delete", {
                    if (!edit.arm) setEdit(edit.copy(arm = true)) else { ctl.deleteFast(edit.id); setEdit(null) }
                }, danger = true)
            }
            return@Column
        }
        Text(Fmt.weekdayLongDayMonth(Day.parse(k) ?: Day.today()), color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        val fs = fastsOn(d, k)
        if (fs.isEmpty()) Text("No fast this day", Modifier.padding(top = 6.dp), color = C.Dim, fontSize = 14.sp)
        fs.forEach { x ->
            val ok = x.reachedGoal
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 4.dp).size(10.dp).clip(RoundedCornerShape(4.dp)).background(if (ok) C.Green else Color(0xFF14532D))); Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = C.Txt, fontWeight = FontWeight.Bold)) { append(Fmt.dur(x.length)) }
                        append(" of " + Fmt.goalText(x.g) + " goal" + if (ok) " ✓" else "")
                    }, color = C.Dim, fontSize = 13.sp)
                    Text(Fmt.dayName(x.s) + " " + Fmt.time(x.s) + " → " + Fmt.dayName(x.e) + " " + Fmt.time(x.e), color = C.Dim, fontSize = 13.sp)
                }
                Mini("Edit", { setEdit(FEdit(x.id, x.s, x.e, x.g)) }, small = true)
            }
        }
        ButtonRow {
            Mini("Add a fast", {
                var e = Day.millis((Day.parse(k) ?: Day.today()).atTime(12, 0))
                if (e > System.currentTimeMillis()) e = System.currentTimeMillis() / 60000 * 60000
                setEdit(FEdit(null, e - (d.fast.g * 3_600_000).toLong(), e, d.fast.g))
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalChips(g: Double, m: Modifier = Modifier, onPick: (Double) -> Unit) {
    FlowRow(m.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FGOALS.forEach { x -> Mini("${x.toInt()}h", { onPick(x) }, primary = x == g, acc = C.Green, small = true) }
        if (g !in FGOALS) Mini(Fmt.goalShort(g), {}, primary = true, acc = C.Green, small = true)
    }
}

/** Fasting goal picker: chips and a slider from 1 hour to 7 days. */
@Composable
private fun GoalDialog(ctl: AppCtl, close: () -> Unit) {
    val f = ctl.data.fast
    var g by remember { mutableDoubleStateOf(f.g) }
    Dialog(close) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF141416)).border(1.dp, C.Green.copy(alpha = .25f), RoundedCornerShape(28.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Fasting goal", color = C.Txt, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            val gm = (g * 3_600_000).toLong()
            Text(if (f.cur > 0) "Your goal ends " + Fmt.dayName(f.cur + gm) + " at " + Fmt.time(f.cur + gm) else "Pick how long you want to fast",
                Modifier.padding(top = 4.dp), color = C.Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
            Text(Fmt.goalLong(g), Modifier.padding(top = 8.dp, bottom = 10.dp), color = C.Green, fontSize = 34.sp, fontWeight = FontWeight.Black)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FGOALS.take(4).forEach { x -> Mini("${x.toInt()}h", { g = x; ctl.sounds.vib(8) }, Modifier.weight(1f), primary = g == x, acc = C.Green) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FGOALS.drop(4).forEach { x -> Mini("${x.toInt()}h", { g = x; ctl.sounds.vib(8) }, Modifier.weight(1f), primary = g == x, acc = C.Green) }
            }
            Text("OR SLIDE FOR ANY LENGTH", Modifier.padding(top = 14.dp, bottom = 2.dp), color = C.Dim, fontSize = 11.sp, letterSpacing = 2.2.sp, fontWeight = FontWeight.Bold)
            Slider(
                nearestIndex(FGV, g).toFloat(), { v -> val i = v.roundToInt().coerceIn(0, FGV.lastIndex); if (FGV[i] != g) { g = FGV[i]; ctl.sounds.vib(4) } },
                valueRange = 0f..FGV.lastIndex.toFloat(), steps = FGV.size - 2,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = C.Green, inactiveTrackColor = Color(0xFF1B1B20), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("1 hour", Modifier.weight(1f), color = C.Dim, fontSize = 11.sp)
                Text("7 days", color = C.Dim, fontSize = 11.sp)
            }
            ButtonRow {
                Mini("Done", { ctl.setFastGoal(g); close() }, primary = true, acc = C.Green)
                Mini("Cancel", close)
            }
        }
    }
}

