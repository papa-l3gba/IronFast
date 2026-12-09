package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.long
import com.ludwig.pushup.logic.Weeks
import com.ludwig.pushup.logic.distOn
import com.ludwig.pushup.logic.stepsOn
import com.ludwig.pushup.ui.components.ButtonRow
import com.ludwig.pushup.ui.components.CardHead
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
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C
import kotlinx.coroutines.delay

private val WGOALS = listOf(3000, 5000, 6000, 7000, 8000, 10000, 12000, 15000)

/** A walk: from Samsung Health, or one saved by an older version of the app. */
private data class Walk(val s: Long, val e: Long, val steps: Long? = null, val hike: Boolean = false, val title: String? = null)

private fun walks(ctl: AppCtl): List<Walk> {
    val own = ctl.data.walk.list.mapNotNull { o -> val s = o.long("s") ?: return@mapNotNull null; Walk(s, o.long("e") ?: s, o.long("steps")) }
    val hc = (ctl.data.hc?.walks ?: emptyList()).filter { w -> own.none { kotlin.math.abs(it.s - w.s) < 120000 } }.map { Walk(it.s, it.e, null, it.hike, it.title) }
    return (own + hc).sortedByDescending { it.s }
}

@Composable
fun WalkingScreen(ctl: AppCtl) {
    val d = ctl.data
    val live = ctl.health.live
    val st = ctl.health.status
    val tk = Day.todayKey()
    val goal = d.walk.goal
    var goalDlg by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(Day.today().withDayOfMonth(1)) }
    var sel by remember { mutableStateOf(tk) }
    // First visit: ask for the Samsung Health step goal; and read fresh numbers.
    LaunchedEffect(Unit) {
        if (st.granted > 0) ctl.health.refresh()
        if (d.walk.gm == null) { delay(700); first = true; goalDlg = true }
    }
    fun steps(k: String) = stepsOn(d, k, live)
    ScreenColumn(topGlow(C.Amber, .2f)) {
        PageTitle("WALK", "ING", C.Amber)
        val s = steps(tk)
        val f = (s.toFloat() / goal).coerceIn(0f, 1f)
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = min(maxWidth, 470.dp)
            val k = (size.value / 340f).coerceIn(.8f, 1.3f)
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().padding(size * .07f).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF1A140A), Color(0xFF080605)))))
                ProgressRing(f, C.AmberDark, C.AmberLight, Modifier.fillMaxSize(), track = Color(0xFF3B2405).copy(alpha = .6f), radius = 90f, stroke = 12f, head = f > .01f && f < 1f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Today", color = C.AmberLight, fontSize = (14 * k).sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    val big = Fmt.n(s)
                    Text(big, color = C.Txt, fontSize = ((if (big.length > 7) 46 else 58) * k).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text("of " + Fmt.n(goal) + " steps · " + Fmt.miles(distOn(d, tk, live)) + " mi", color = C.Dim, fontSize = (14 * k).sp)
                    if (s >= goal) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(C.AmberLight); Spacer(Modifier.width(6.dp))
                        Text("Goal reached!", color = C.AmberLight, fontSize = (13 * k).sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF17120A), Color(0xFF08090A))))
                .border(1.dp, C.Amber.copy(alpha = .25f), RoundedCornerShape(22.dp)).press({ first = false; goalDlg = true; ctl.sounds.vib(6) }, .98f).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("DAILY STEP GOAL", color = C.Dim, fontSize = 11.sp, letterSpacing = 2.2.sp, fontWeight = FontWeight.Bold)
                Text(Fmt.n(goal) + " steps", color = C.Amber, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
            ChangeChip(C.Amber, C.AmberLight)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Amber.copy(alpha = .07f)).dashed(C.Amber.copy(alpha = .5f), 16.dp)
                .press({ if (!ctl.openSamsungHealth()) ctl.toast("Samsung Health is not installed") }, .97f).padding(12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.external, null, Modifier.size(16.dp), tint = C.AmberLight); Spacer(Modifier.width(8.dp))
            Text("Open Samsung Health", color = C.AmberLight, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Note("Synced from Samsung Health. Start your walks there and they show up here.", top = 0.dp)
        if (!(st.sup && st.walk)) Glass {
            Note(
                if (st.sup && st.granted > 0) "Allow the new walking permissions (distance and exercise) so your walks show up here."
                else if (!st.sup) "Samsung Health sync needs Android 14 or newer." else "Connect Samsung Health to see your steps, distance and walks here.", top = 0.dp,
            )
            if (st.sup) ButtonRow {
                Mini("Connect", { ctl.connectHealth() }, primary = true, acc = C.Amber)
                Mini("Open Health Connect", { ctl.openHealthSettings() })
            }
        }
        // ---- tiles ----
        val days = (59 downTo 0).map { Day.key(Day.today().minusDays(it.toLong())) }
        val ka = Day.key(Weeks.start(0))
        var week = 0L; var wkm = 0.0; var last7 = 0L; var best = 0L
        days.forEachIndexed { i, kk -> val v = steps(kk); if (kk >= ka) { week += v; wkm += distOn(d, kk, live) }; if (i >= 53) last7 += v; best = maxOf(best, v) }
        var streak = 0
        var dd = Day.today()
        if (steps(Day.key(dd)) < goal) dd = dd.minusDays(1)
        while (streak < 3650 && steps(Day.key(dd)) >= goal) { streak++; dd = dd.minusDays(1) }
        val all = walks(ctl)
        val wkS = Day.startMs(Weeks.start(0))
        val wka = all.filter { it.s >= wkS }.sumOf { it.e - it.s }
        Tiles(
            listOf(
                Fmt.kN(week) to "Steps this week", Fmt.kN(last7 / 7) to "Daily average", Fmt.kN(best) to "Best day", streak.toString() to "Goal streak",
                Fmt.dur(wka).removePrefix("0h ") to "Walk time this week", Fmt.miles(wkm) to "Miles this week",
            ),
            C.Amber,
        )
        // ---- calendar ----
        Glass {
            MonthHead(month, { month = month.minusMonths(1) }, { month = month.plusMonths(1) })
            MonthGrid(month, sel, { kk ->
                val v = steps(kk)
                when {
                    v >= goal -> DayLook(listOf(C.Amber), Color.Black, true, Fmt.kN(v))
                    v >= goal / 2 -> DayLook(listOf(Color(0xFF92400E)), Color.White, false, Fmt.kN(v))
                    v > 0 -> DayLook(listOf(Color(0xFF3B2405)), Color(0xFFFDE68A), false, Fmt.kN(v))
                    else -> DayLook()
                }
            }) { sel = it; ctl.sounds.vib(6) }
            val v = steps(sel)
            val a = Day.startMs(Day.parse(sel) ?: Day.today()); val b = a + 86_400_000
            val dayWalks = all.filter { it.s in a until b }
            val act = dayWalks.sumOf { it.e - it.s }
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.weekdayLongDayMonth(Day.parse(sel) ?: Day.today()), color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (v > 0) Fmt.n(v) + " steps · " + Fmt.miles(distOn(d, sel, live)) + " mi" + (if (act > 0) " · " + Fmt.dur(act).removePrefix("0h ") + " walking" else "") + (if (v >= goal) " ✓" else "")
                    else "No steps recorded",
                    Modifier.padding(top = 6.dp), color = C.Dim, fontSize = 14.sp, textAlign = TextAlign.Center,
                )
                dayWalks.forEach { w ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 4.dp).size(10.dp).clip(RoundedCornerShape(4.dp)).background(C.Amber)); Spacer(Modifier.width(8.dp))
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(color = C.Txt, fontWeight = FontWeight.Bold)) { append(w.title ?: if (w.hike) "Hike" else "Walk") }
                            append(" · " + Fmt.time(w.s) + " → " + Fmt.time(w.e) + " · " + Fmt.walkMin(w.e - w.s) + (w.steps?.let { " · " + Fmt.n(it) + " steps" } ?: ""))
                        }, color = C.Dim, fontSize = 13.sp)
                    }
                }
            }
        }
        // ---- last 14 days ----
        Glass {
            CardHead("Last 14 days") { Text("goal " + Fmt.kN(goal.toLong()), color = C.Dim, fontSize = 13.sp) }
            val l14 = (13 downTo 0).map { Day.today().minusDays(it.toLong()) }
            val vals = l14.map { steps(Day.key(it)).toFloat() }
            StepBars(l14, vals, maxOf(goal.toFloat(), vals.max()), C.Amber, goal.toFloat())
        }
        // ---- recent walks ----
        Glass {
            CardHead("Recent walks") { Mini("Refresh", { ctl.refreshHealth(); ctl.toast("Refreshing from Samsung Health…") }, small = true) }
            val ws = all.take(8)
            if (ws.isEmpty()) Note("Walks from Samsung Health and the ones you start here show up here.", top = 0.dp)
            ws.forEachIndexed { i, w ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(C.Amber.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                        Icon(Ic.walkBold, null, Modifier.size(18.dp), tint = C.AmberLight)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(w.title ?: if (w.hike) "Hike" else "Walk", color = C.Txt, fontSize = 14.sp)
                        Text(Fmt.dayName(w.s) + " · " + Fmt.time(w.s), color = C.Dim, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.walkMin(w.e - w.s), color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        w.steps?.let { Text(Fmt.n(it) + " steps", color = C.Dim, fontSize = 11.sp) }
                    }
                }
            }
        }
    }
    if (goalDlg) StepGoalDialog(ctl, first) { goalDlg = false }
}

/** "What's your Samsung Health step goal?" chips + exact number. */
@Composable
private fun StepGoalDialog(ctl: AppCtl, first: Boolean, close: () -> Unit) {
    var g by remember { mutableIntStateOf(ctl.data.walk.goal) }
    var txt by remember { mutableStateOf(if (g in WGOALS) "" else g.toString()) }
    Dialog(close) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF141416)).border(1.dp, C.Amber.copy(alpha = .25f), RoundedCornerShape(28.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (first) "What's your Samsung Health step goal?" else "Daily step goal", color = C.Txt, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(if (first) "Pick the same goal you use in Samsung Health" else "Use the same goal as in Samsung Health", Modifier.padding(top = 4.dp), color = C.Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
            Text(Fmt.n(g) + " steps", Modifier.padding(vertical = 10.dp), color = C.Amber, fontSize = 32.sp, fontWeight = FontWeight.Black)
            WGOALS.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { x -> Mini(Fmt.kN(x.toLong()), { g = x; txt = ""; ctl.sounds.vib(8) }, Modifier.weight(1f), primary = g == x, acc = C.Amber) }
                }
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Exact number", color = C.Dim, fontSize = 13.sp); Spacer(Modifier.width(10.dp))
                Field(txt, { t -> txt = t; t.toIntOrNull()?.let { if (it in 500..100000) g = it } }, Modifier.width(120.dp), placeholder = "e.g. 6000", numeric = true, center = true)
            }
            Note("Samsung Health doesn't share its goal with other apps. Find yours in Samsung Health › Steps › ⋮ › Set target.", size = 12.sp)
            ButtonRow {
                Mini("Done", { ctl.setWalkGoal(g); close() }, primary = true, acc = C.Amber)
                Mini("Cancel", close)
            }
        }
    }
}
