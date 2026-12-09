package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.Screen
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.oneArm
import com.ludwig.pushup.data.repsFor
import com.ludwig.pushup.logic.Stats
import com.ludwig.pushup.logic.stepsOn
import com.ludwig.pushup.ui.components.CardEdge
import com.ludwig.pushup.ui.components.CardFill
import com.ludwig.pushup.ui.components.ExerciseArt
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.artFor
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** "Level 3 · 4 × 9" or "4 × 8 · 45 lbs" (the small line under the exercise name). */
fun AppCtl.settingsLine(): String {
    val e = ex
    val s = data.settingsOf(e)
    val r = s.repsFor(e)
    return if (e.isPush) "Level ${s.level} · ${s.sets} × $r" else "${s.sets} × $r" + (if (s.oneArm(e)) " per arm" else "") + (if (e.weighted) " · " + Fmt.kg(s.kg) + " lbs" else "")
}


/** A home tile (.ht): rounded glass box with a title; tapping opens its section. */
@Composable
private fun Tile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, dot: Color? = null, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(24.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(24.dp)).press(onClick, .98f)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
    ) {
        Column {
            Text(title, color = Color(0xFFECECEF), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
        if (dot != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp).size(9.dp).clip(CircleShape).background(dot))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(ctl: AppCtl) {
    val d = ctl.data
    val now = rememberNow(30000)
    val tk = Day.todayKey()
    val e = ctl.ex
    val today = d.dayReps(tk)
    val plan = if (d.plan.on) d.planFor(tk) else null

    ScreenColumn(goldGlow, gap = 14.dp) {
        // ---- Today's workout ----
        val art = artFor(e.id, e.weighted)
        var t: String
        var sub = ""
        var btn = "START WORKOUT"
        when {
            ctl.engine.running -> { t = "Workout in progress"; sub = e.name + " · set " + ctl.engine.set + " of " + d.settingsOf(e).sets; btn = "GO BACK" }
            plan != null && plan.isEmpty() -> { t = "Rest day today"; sub = "Recover well. You can still train if you feel like it."; btn = "OPEN WORKOUT" }
            plan != null -> {
                val left = plan.filter { d.entry(it, tk)?.done != true }
                t = if (left.isNotEmpty()) "Today: " + plan.mapNotNull { d.ex(it)?.name }.joinToString(", ") else "All done for today 🎉"
                sub = if (left.isNotEmpty()) "${plan.size - left.size} of ${plan.size} done · next up " + (d.ex(left[0])?.name ?: "") else Fmt.n(today) + " reps today. Great job!"
                if (left.isEmpty()) btn = "GO AGAIN"
            }
            today > 0 -> { t = "Done today: " + Fmt.n(today) + " reps"; sub = "Great job! " + e.name + " is ready when you are."; btn = "GO AGAIN" }
            else -> { t = e.name; sub = ctl.settingsLine() }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(e.acc.copy(alpha = .30f), e.dark.copy(alpha = .12f), Color.White.copy(alpha = .03f)), Offset.Zero, Offset(900f, 900f)))
                .border(1.dp, Brush.verticalGradient(listOf(e.acc.copy(alpha = .55f), Color.White.copy(alpha = .05f))), RoundedCornerShape(30.dp))
                .press({ ctl.go(Screen.Workout) }, .98f).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
        ) {
            Text("TODAY'S WORKOUT", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t, color = Color(0xFFE8E8EA), fontSize = 16.sp, lineHeight = 24.sp)
                    if (sub.isNotEmpty()) Text(sub, Modifier.padding(top = 4.dp), color = C.Soft, fontSize = 14.sp, lineHeight = 20.sp)
                }
                Spacer(Modifier.width(14.dp))
                Box(
                    Modifier.size(112.dp).shadow(20.dp, RoundedCornerShape(20.dp), ambientColor = e.acc, spotColor = e.acc).clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(e.acc, e.dark)))
                        .background(Brush.radialGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), Offset(90f, 60f), 260f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color.White.copy(alpha = .10f), size.minDimension * .62f, Offset(size.width * .95f, size.height * .05f))
                        drawCircle(Color.White.copy(alpha = .07f), size.minDimension * .34f, Offset(size.width * .05f, size.height * .98f))
                    }
                    ExerciseArt(art, e.dark, Modifier.size(92.dp))
                }
            }
            Row(
                Modifier.padding(top = 16.dp).height(46.dp).clip(RoundedCornerShape(30.dp)).background(Color.White).press({ ctl.go(Screen.Workout) }, .96f).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(btn, color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp)
                Spacer(Modifier.width(8.dp))
                Icon(Ic.play, null, Modifier.size(16.dp), tint = Color.Black)
            }
        }

        // ---- My workouts ----
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(24.dp)).padding(18.dp)) {
            Text("My workouts", color = Color(0xFFECECEF), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                d.exercises.forEach { x ->
                    val on = x.id == d.current
                    Row(
                        Modifier.height(40.dp).clip(RoundedCornerShape(22.dp)).background(if (on) x.acc else Color(0xFF22252A))
                            .border(1.dp, if (on) x.acc else Color.White.copy(alpha = .08f), RoundedCornerShape(22.dp))
                            .press({
                                if (ctl.engine.running && x.id != d.current) ctl.toast("Finish your workout first")
                                else { ctl.setEx(x.id); ctl.go(Screen.Workout) }
                            }).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (on) Color.Black.copy(alpha = .5f) else x.acc))
                        Spacer(Modifier.width(8.dp))
                        Text(x.name, color = if (on) Color.Black else Color(0xFFECECEF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    Modifier.height(40.dp).clip(RoundedCornerShape(22.dp)).dashed(Color.White.copy(alpha = .3f), 22.dp)
                        .press({ if (ctl.engine.running) ctl.toast("Finish your workout first") else ctl.exDialog = "" }).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("+ New workout", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }

        // ---- Workouts this week ----
        val days = (6 downTo 0).map { i -> val dd = Day.today().minusDays(i.toLong()); Triple(dd.dayOfMonth, d.dayReps(Day.key(dd)), i == 0) }
        val mx = maxOf(1, days.maxOf { it.second })
        val wk = days.sumOf { it.second }
        val stt = when { today > 0 -> "Done today" to C.GreenLight; plan != null && plan.isEmpty() -> "Rest day" to C.Soft; else -> "Not yet today" to C.AmberLight }
        Tile("Workouts", { ctl.go(Screen.Progress) }, Modifier.fillMaxWidth(), if (today > 0) C.GreenLight else null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(buildAnnotatedString {
                        append(Fmt.n(today))
                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = C.Soft)) { append(" reps") }
                    }, color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 58.sp, maxLines = 1)
                    Text(stt.first, Modifier.padding(top = 10.dp), color = stt.second, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(Fmt.n(wk) + " reps this week", Modifier.padding(top = 4.dp), color = C.Soft, fontSize = 13.sp, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { (n, r, isToday) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.width(15.dp).height(84.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF3A3D42))) {
                                val y = if (r > 0) (r.toFloat() / mx * 66).dp else 2.dp
                                Box(
                                    Modifier.align(Alignment.BottomCenter).offset(y = -y).size(15.dp).clip(CircleShape)
                                        .background(if (r > 0) C.GreenLight else Color(0xFF5B6068)),
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(n.toString(), color = if (isToday) Color(0xFFFF6B5A) else C.Soft, fontSize = 13.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }

        // ---- Fasting, daily activity, water, streak ----
        val f = d.fast
        val on = f.cur > 0
        val h = if (on) (now - f.cur).coerceAtLeast(0L) / 3_600_000.0 else 0.0
        val g = f.g
        val steps = stepsOn(d, tk, ctl.health.live)
        val wn = d.waterToday()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile("Fasting", { ctl.go(Screen.Fasting) }, Modifier.weight(1f).fillMaxHeight(), if (on) C.GreenLight else null) {
                GaugeBox {
                    Canvas(Modifier.fillMaxSize()) { gauge(if (on) (h / g).toFloat().coerceIn(0f, 1f) else 0f, if (on) Color(0xFFFDE047) else null) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 6.dp)) {
                        val hs = if (!on) "0" else if (h < 10) (floor(h * 10) / 10).toString().removeSuffix(".0") else floor(h).toInt().toString()
                        Text(buildAnnotatedString { append(hs); withStyle(SpanStyle(fontSize = 16.sp, color = C.Soft, fontWeight = FontWeight.SemiBold)) { append("h") } },
                            color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 40.sp)
                        val (lab, col) = when { !on -> "Tap to start" to C.Soft; h >= g -> "Goal reached!" to Color(0xFFFDE047); else -> "Fasting" to C.GreenLight }
                        Text(lab, Modifier.padding(top = 4.dp), color = col, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Goal " + Fmt.goalLong(g), Modifier.fillMaxWidth().padding(top = 6.dp), color = C.Soft, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Tile("Daily activity", { ctl.go(Screen.Walking) }, Modifier.weight(1f).fillMaxHeight()) {
                val s = d.settingsOf(e)
                val tg = maxOf(1, s.sets * s.repsFor(e))
                val sg = maxOf(1, d.walk.goal)
                val rings = listOf(today.toFloat() / tg to Color(0xFFC084FC), steps.toFloat() / sg to Color(0xFFFB923C), wn.toFloat() / AppCtl.WATER_GOAL to C.Water)
                GaugeBox { Canvas(Modifier.fillMaxSize()) { activityRings(rings) } }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                    listOf(today.toString() to Color(0xFFC084FC), Fmt.kN(steps) to Color(0xFFFB923C), wn.toString() to C.Water).forEach { (v, c) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(4.dp))
                            Text(v, color = C.Soft, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Tile("Water", { ctl.go(Screen.Fasting) }, Modifier.fillMaxSize()) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                        Text(wn.toString(), color = C.WaterLight, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 38.sp)
                        Spacer(Modifier.width(6.dp))
                        Text("/ ${AppCtl.WATER_GOAL} glasses", Modifier.padding(bottom = 5.dp), color = C.Soft, fontSize = 14.sp)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (j in 0 until AppCtl.WATER_GOAL) Box(
                            Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp))
                                .background(if (j < wn) Brush.verticalGradient(listOf(C.WaterLight, Color(0xFF0EA5E9))) else Brush.verticalGradient(listOf(Color(0xFF2A2D32), Color(0xFF2A2D32)))),
                        )
                    }
                }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 14.dp).size(38.dp).clip(CircleShape).background(C.Water.copy(alpha = .16f))
                        .press({ ctl.sounds.vib(10); ctl.setWater(wn + 1) }, .88f),
                    contentAlignment = Alignment.Center,
                ) { Text("+", color = C.WaterLight, fontSize = 24.sp, lineHeight = 24.sp) }
            }
            val sk = Stats.allStreak(d)
            val nb = d.badges.size
            Tile("Streak", { ctl.go(Screen.Progress) }, Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                    Text(sk.toString(), color = Color(0xFFFB923C), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 38.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("day" + (if (sk == 1) "" else "s") + " 🔥", Modifier.padding(bottom = 5.dp), color = C.Soft, fontSize = 14.sp)
                }
                Text("🏅 $nb badge" + (if (nb == 1) "" else "s") + " earned", Modifier.padding(top = 10.dp), color = C.Soft, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun GaugeBox(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 150.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center, content = content)
    }
}

/** 270° gauge (Samsung Health style) with an optional knob at the end. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.gauge(f: Float, knob: Color?) {
    val k = size.minDimension / 120f
    val r = 48 * k
    val sw = 9 * k
    val tl = Offset(center.x - r, center.y - r)
    val sz = Size(2 * r, 2 * r)
    drawArc(Color(0xFF33363B), 135f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    if (f > 0) drawArc(C.Green, 135f, 270f * f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    if (knob != null) {
        val a = Math.toRadians(135.0 + 270 * f)
        val p = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
        drawCircle(Color(0xFF17191C), 9.5f * k, p)
        drawCircle(knob, 8f * k - 1.5f * k, p)
    }
}

/** Three nested rings: workout, steps, water. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.activityRings(a: List<Pair<Float, Color>>) {
    val k = size.minDimension / 120f
    a.forEachIndexed { i, (f0, c) ->
        val r = (50 - i * 13) * k
        val sw = 10 * k
        val tl = Offset(center.x - r, center.y - r)
        val sz = Size(2 * r, 2 * r)
        drawCircle(c.copy(alpha = .22f), r, center, style = Stroke(sw))
        val f = f0.coerceIn(0f, 1f)
        if (f > 0) drawArc(c, -90f, 360f * f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

/** Dashed rounded outline (for "+ New workout"). */
fun Modifier.dashed(c: Color, radius: Dp): Modifier = this.drawBehind {
    val sw = 1.5.dp.toPx()
    drawRoundRect(
        c, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = Stroke(sw, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}
