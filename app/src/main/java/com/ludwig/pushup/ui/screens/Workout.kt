package com.ludwig.pushup.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.Screen
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.oneArm
import com.ludwig.pushup.data.repsFor
import com.ludwig.pushup.logic.stepsOn
import com.ludwig.pushup.ui.components.CardEdge
import com.ludwig.pushup.ui.components.CardFill
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Mini
import com.ludwig.pushup.ui.components.ProgressRing
import com.ludwig.pushup.ui.components.StepBtn
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.theme.C
import com.ludwig.pushup.workout.Phase

@Composable
fun WorkoutScreen(ctl: AppCtl) {
    val e = ctl.ex
    val acc by animateColorAsState(e.acc, tween(450), label = "acc")
    ScreenColumn(goldGlow, gap = 10.dp) {
        ExerciseTabs(ctl)
        TodayLine(ctl)
        Stage(ctl)
        Slot(ctl)
        Dots(ctl, acc)
        Total(ctl)
        SettingsGrid(ctl, acc)
    }
}

/** Exercise tabs in a glass pill, with + to add your own. */
@Composable
private fun ExerciseTabs(ctl: AppCtl) {
    val d = ctl.data
    val run = ctl.engine.running
    val sc = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp)).background(Color.White.copy(alpha = .06f))
            .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(40.dp)).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).horizontalScroll(sc), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            d.exercises.forEach { x ->
                val on = x.id == d.current
                val bg by animateColorAsState(if (on) x.acc else Color.Transparent, tween(350), label = "tab")
                Box(
                    Modifier.height(38.dp).widthIn(min = if (d.exercises.size <= 3) 96.dp else 0.dp).alpha(if (run && !on) .3f else 1f)
                        .clip(RoundedCornerShape(30.dp)).background(bg)
                        .press({
                            if (run) return@press
                            if (on && x.custom) ctl.exDialog = x.id else ctl.setEx(x.id)
                        }, enabled = !run).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(x.name, color = if (on) Color.Black else Color(0xFFD6D6DA), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp, maxLines = 1) }
            }
        }
        Box(
            Modifier.size(42.dp).alpha(if (run) .3f else 1f).clip(CircleShape).background(Color.White.copy(alpha = .12f))
                .press({ ctl.exDialog = "" }, .9f, !run),
            contentAlignment = Alignment.Center,
        ) { Text("+", color = Color.White, fontSize = 22.sp) }
    }
    // keep the chosen tab in view
    LaunchedEffect(d.current) {
        val i = d.exercises.indexOfFirst { it.id == d.current }
        if (i >= 0 && sc.maxValue > 0) sc.animateScrollTo((sc.maxValue * i / maxOf(1, d.exercises.size - 1)))
    }
}

/** Today: plan chips, fasting clock, steps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayLine(ctl: AppCtl) {
    val d = ctl.data
    val tk = Day.todayKey()
    val now = rememberNow(15000)
    val live = ctl.health.live
    val steps = stepsOn(d, tk, live)
    val hasSteps = live >= 0 || (d.hc?.steps?.get(tk) ?: 0) > 0
    val plan = if (d.plan.on) d.planFor(tk) else null
    if (plan == null && !hasSteps && !ctl.health.status.sup && d.fast.cur == 0L) return
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (d.fast.cur > 0) {
            Row(Modifier.press({ ctl.go(Screen.Fasting) }), verticalAlignment = Alignment.CenterVertically) {
                LiveDot(C.Green); Spacer(Modifier.width(6.dp))
                val m = ((now - d.fast.cur) / 60000).coerceAtLeast(0)
                Text("Fasting ${m / 60}:" + Fmt.pad((m % 60).toInt()), color = C.Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (plan != null) {
            if (plan.isEmpty()) Text("Today: rest day 😌", color = C.Dim, fontSize = 13.sp)
            else {
                Text("Today:", color = C.Dim, fontSize = 13.sp)
                plan.forEach { id ->
                    val x = d.ex(id) ?: return@forEach
                    val ok = d.entry(id, tk)?.done == true
                    com.ludwig.pushup.ui.components.DotChip(x.name + if (ok) " ✓" else "", x.acc, ok) { ctl.setEx(id) }
                }
                if (plan.all { d.entry(it, tk)?.done == true }) Text("All done 🎉", color = C.Dim, fontSize = 13.sp)
            }
        }
        if (hasSteps) {
            Row(Modifier.press({ ctl.go(Screen.Walking) }), verticalAlignment = Alignment.CenterVertically) {
                if (ctl.health.status.act && ctl.health.status.sensor) { LiveDot(C.Mint); Spacer(Modifier.width(5.dp)) }
                Text("👟 " + Fmt.n(steps), color = C.Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        } else if (ctl.health.status.sup) {
            Text("👟 Steps", Modifier.press({ ctl.go(Screen.Walking) }), color = C.Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun LiveDot(c: Color) {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(1f, .36f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(7.dp).alpha(a).clip(CircleShape).background(c))
}

/** The big circle. Tap = START / GO / SET DONE / SKIP REST / AGAIN (or resume when paused). */
@Composable
private fun Stage(ctl: AppCtl) {
    val en = ctl.engine
    val e = ctl.ex
    val s = ctl.data.settingsOf(e)
    val idle = en.ph == Phase.Idle
    val c by animateColorAsState(en.color ?: e.acc, tween(450), label = "c")
    val phase = if (idle) "READY" else en.phaseText
    val big = if (idle) s.repsFor(e).toString() else en.bigText
    val sub = if (idle) (if (s.oneArm(e)) "reps per arm, each set" else "reps per set") else en.subText
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val ps by animateFloatAsState(if (pressed) .955f else 1f, tween(160), label = "ps")
    val inf = rememberInfiniteTransition(label = "breathe")
    val breathe by inf.animateFloat(.2f, .36f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    // the ripple when a set starts or ends
    val kick = remember { Animatable(1f) }
    LaunchedEffect(en.kick) { if (en.kick > 0) { kick.snapTo(0f); kick.animateTo(1f, tween(900, easing = LinearEasing)) } }
    val tap = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val pop = remember { Animatable(1f) }
    LaunchedEffect(en.pop) { if (en.pop > 0) { pop.snapTo(1.08f); pop.animateTo(1f, tween(120)) } }

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = min(maxWidth, 470.dp)
        val k = (size.value / 300f).coerceAtMost(1.15f)
        Box(
            Modifier.size(size).scale(ps).clickable(interactionSource = src, indication = null) {
                ctl.engine.tapCircle()
                scope.launch { tap.snapTo(0f); tap.animateTo(1f, tween(500)) }
            },
            contentAlignment = Alignment.Center,
        ) {
            // soft colored glow in the middle
            Box(Modifier.fillMaxSize().padding(size * .04f).alpha(if (kick.value < 1f) (breathe + .5f * (1 - kick.value)).coerceAtMost(.8f) else breathe).clip(CircleShape)
                .background(Brush.radialGradient(listOf(c, Color.Transparent))))
            ProgressRing(
                if (idle) 0f else en.prog, c.copy(alpha = .85f), c, Modifier.fillMaxSize(), track = c.copy(alpha = if (idle) .22f else .13f), stroke = 12f,
            )
            // ripple rings
            if (kick.value < 1f) Canvas(Modifier.fillMaxSize().padding(size * .04f)) {
                val r = size.toPx() * .46f
                drawCircle(c.copy(alpha = (1 - kick.value) * .9f), r * (1 + .12f * kick.value), style = Stroke(3.dp.toPx()))
            }
            if (tap.value < 1f) Canvas(Modifier.fillMaxSize().padding(size * .04f)) {
                drawCircle(e.acc.copy(alpha = (1 - tap.value) * .8f), this.size.minDimension / 2 * (1 + .08f * tap.value), style = Stroke(3.dp.toPx()))
            }
            Column(
                Modifier.graphicsLayer { translationY = -size.toPx() * .06f; scaleX = k; scaleY = k },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(phase.uppercase(), color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.7.sp, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val work = en.ph == Phase.Work
                    Adj("−", work) { ctl.engine.adjust(-1) }
                    Spacer(Modifier.width(14.dp))
                    Text(big, Modifier.scale(pop.value), color = C.Txt, fontSize = 104.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-4.6).sp, lineHeight = 108.sp, maxLines = 1)
                    Spacer(Modifier.width(14.dp))
                    Adj("+", work) { ctl.engine.adjust(1) }
                }
                Text(sub, color = C.Dim, fontSize = 16.sp, maxLines = 1, textAlign = TextAlign.Center)
            }
            if (en.paused && en.running) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = size * .11f).height((34 * k).dp).clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = .14f)).padding(horizontal = (16 * k).dp),
                    contentAlignment = Alignment.Center,
                ) { Text("PAUSED", color = Color.White, fontSize = (13 * k).sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp) }
            }
        }
    }
}

@Composable
private fun Adj(label: String, visible: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).alpha(if (visible) 1f else 0f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF101014))
            .border(1.dp, Color(0xFF23232A), RoundedCornerShape(16.dp)).press(onClick, .88f, visible),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = C.Txt, fontSize = 26.sp) }
}

/** Pause / stop beside the timers, or the dumbbell choice before starting. */
@Composable
private fun Slot(ctl: AppCtl) {
    val en = ctl.engine
    val e = ctl.ex
    val run = en.running
    val dbOpt = e.id == "db" && (en.ph == Phase.Idle || en.ph == Phase.Done)
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        if (dbOpt) {
            val one = ctl.data.settingsOf(e).one
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("DUMBBELLS", color = C.Dim, fontSize = 11.sp, letterSpacing = 2.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mini("2 · both arms", { ctl.setOneArm(0) }, primary = one == 0, acc = e.acc, small = true)
                    Mini("1 · each arm", { ctl.setOneArm(1) }, primary = one == 1, acc = e.acc, small = true)
                }
            }
        } else if (en.ph != Phase.Idle) {
            Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                TimerBox(Fmt.clock(en.setT), if (en.ph == Phase.Work) "Set ${en.set}" else "Last set")
                TimerBox(Fmt.clock(en.wt), "Workout")
            }
        }
        if (run) {
            RoundBtn(Modifier.align(Alignment.CenterStart).padding(start = 4.dp), if (en.paused) Ic.play else Ic.pause, en.paused, e.acc) { ctl.sounds.vib(10); en.togglePause() }
            RoundBtn(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), Ic.stop, false, e.acc) { ctl.sounds.vib(20); en.stop() }
        }
    }
}

@Composable
private fun TimerBox(v: String, l: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, color = C.Txt, fontSize = 24.sp)
        Text(l.uppercase(), color = C.Dim, fontSize = 10.sp, letterSpacing = 1.6.sp)
    }
}

@Composable
private fun RoundBtn(m: Modifier, ic: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, acc: Color, onClick: () -> Unit) {
    Box(
        m.size(50.dp).clip(CircleShape).background(if (on) acc else Color.White.copy(alpha = .07f))
            .border(1.dp, if (on) acc else Color.White.copy(alpha = .1f), CircleShape).press(onClick, .9f),
        contentAlignment = Alignment.Center,
    ) { Icon(ic, null, Modifier.size(22.dp), tint = if (on) Color.Black else Color.White) }
}

/** One bar per set, filling as sets are done (half for the left arm). */
@Composable
private fun Dots(ctl: AppCtl, acc: Color) {
    val en = ctl.engine
    val sets = ctl.data.settingsOf(ctl.ex).sets
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        for (i in 1..sets) {
            val f = if (en.ph == Phase.Idle) 0f else if (i < en.set || en.ph == Phase.Done) 1f else if (i == en.set && en.ph != Phase.Rest && en.arm == "R") .5f else 0f
            val a by animateFloatAsState(f, tween(300), label = "dot")
            Box(Modifier.width(38.dp).height(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF17171B))) {
                Box(Modifier.fillMaxWidth(a).height(6.dp).background(acc))
            }
        }
    }
}

/** "24 push-ups today" / "24 push-ups this workout". */
@Composable
private fun Total(ctl: AppCtl) {
    val en = ctl.engine
    val e = ctl.ex
    val w = en.running || (en.ph == Phase.Done && en.fx == e.id)
    val n = if (w) en.sum else ctl.data.entry(e.id, Day.todayKey())?.r ?: 0
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Text(Fmt.n(n), color = C.Txt, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(" " + e.madeShort + if (w) " this workout" else " today", Modifier.padding(bottom = 2.dp), color = C.Dim, fontSize = 14.sp)
    }
}

/** Level/Reps, Sets, Rest (and Lbs for weights). */
@Composable
private fun SettingsGrid(ctl: AppCtl, acc: Color) {
    val e = ctl.ex
    val s = ctl.data.settingsOf(e)
    val run = ctl.engine.running
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SetCard(if (e.isPush) "Level" else "Reps", (if (e.isPush) s.level else s.reps).toString(), "", run, acc, e.weighted) { ctl.step("first", it) }
        SetCard("Sets", s.sets.toString(), "", run, acc, e.weighted) { ctl.step("sets", it) }
        SetCard("Rest", s.rest.toString(), "s", false, acc, e.weighted) { ctl.step("rest", it) }
        if (e.weighted) SetCard("Lbs", Fmt.kg(s.kg), "", false, acc, true) { ctl.step("kg", it) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SetCard(label: String, v: String, unit: String, lock: Boolean, acc: Color, four: Boolean, onStep: (Int) -> Unit) {
    val bump = remember { Animatable(1f) }
    LaunchedEffect(v) { bump.snapTo(1.12f); bump.animateTo(1f, tween(220)) }
    Column(
        Modifier.weight(1f).alpha(if (lock) .35f else 1f).clip(RoundedCornerShape(20.dp)).background(C.Glass)
            .background(Brush.verticalGradient(listOf(acc.copy(alpha = .14f), Color.Transparent), endY = 160f))
            .border(1.dp, C.GlassLine, RoundedCornerShape(20.dp)).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label.uppercase(), color = C.Dim, fontSize = 9.5.sp, letterSpacing = 2.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v, Modifier.scale(bump.value), color = C.Txt, fontSize = if (four) 20.sp else 22.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
            if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 1.dp, bottom = 3.dp), color = C.Dim, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            StepBtn("−", { onStep(-1) }, if (four) 28.dp else 32.dp, !lock)
            StepBtn("+", { onStep(1) }, if (four) 28.dp else 32.dp, !lock)
        }
    }
}
