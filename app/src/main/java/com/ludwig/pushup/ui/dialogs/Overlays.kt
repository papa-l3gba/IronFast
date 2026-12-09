package com.ludwig.pushup.ui.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.data.Exercises
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.data.hexColor
import com.ludwig.pushup.data.repsFor
import com.ludwig.pushup.logic.Feel
import com.ludwig.pushup.logic.Weeks
import com.ludwig.pushup.ui.components.ButtonRow
import com.ludwig.pushup.ui.components.Field
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Medal
import com.ludwig.pushup.ui.components.Mini
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.screens.UpdateBar
import com.ludwig.pushup.ui.screens.WeekBody
import com.ludwig.pushup.ui.theme.C

/** All pop-ups that sit above the screens. */
@Composable
fun Overlays(ctl: AppCtl) {
    Scrim(ctl.celebration != null, { ctl.closeCelebration(0) }) { CelebrationCard(ctl) }
    Scrim(ctl.badgeShown != null, { ctl.closeBadge() }, tapClose = true) { BadgeCard(ctl) }
    Scrim(ctl.levelUp != null, { ctl.levelUpAnswer(false) }) { LevelUpCard(ctl) }
    Scrim(ctl.weekShown, { ctl.weekShown = false }) { WeekCard(ctl) }
    Scrim(ctl.updatePopup, { ctl.updateLater() }) { UpdateCard(ctl) }
    Scrim(ctl.exDialog != null, { ctl.exDialog = null }) { ExerciseCard(ctl) }
    RecordsToast(ctl)
}

/** Dark backdrop; tapping outside (or Back) closes. */
@Composable
private fun Scrim(show: Boolean, onClose: () -> Unit, tapClose: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    AnimatedVisibility(show, enter = fadeIn(tween(300)), exit = fadeOut(tween(250))) {
        BackHandler(show) { onClose() }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .82f))
                .clickable(remember { MutableInteractionSource() }, null) { onClose() }.padding(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .then(if (tapClose) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) {}),
                contentAlignment = Alignment.Center, content = content,
            )
        }
    }
}

/** Pop-in scale used by the cards. */
@Composable
private fun popIn(key: Any?): Float {
    val a = remember(key) { Animatable(.6f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(500, easing = CubicBezierEasing(.2f, 1.6f, .35f, 1f))) }
    return a.value
}

/** After a workout: cheer, numbers, and "How was it?". */
@Composable
private fun CelebrationCard(ctl: AppCtl) {
    val c = ctl.celebration ?: return
    val s = popIn(c)
    val draw = remember(c) { Animatable(0f) }
    LaunchedEffect(c) { draw.animateTo(1f, tween(900, easing = LinearEasing)) }
    Column(Modifier.fillMaxWidth().scale(s), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(120.dp)) {
            val k = size.minDimension / 120f
            val sw = 6 * k
            drawCircle(c.ex.acc.copy(alpha = .18f), 52 * k, style = Stroke(sw))
            drawArc(c.ex.acc, -90f, 360f * (draw.value * 1.6f).coerceAtMost(1f), false, Offset(8 * k, 8 * k), androidx.compose.ui.geometry.Size(104 * k, 104 * k), style = Stroke(sw, cap = StrokeCap.Round))
            val p = Path().apply { moveTo(37 * k, 62 * k); lineTo(53 * k, 78 * k); lineTo(84 * k, 45 * k) }
            val pm = PathMeasure().apply { setPath(p, false) }
            val part = Path()
            val f = ((draw.value - .5f) * 2).coerceIn(0f, 1f)
            pm.getSegment(0f, pm.length * f, part, true)
            drawPath(part, Color.White, style = Stroke(8 * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Text(c.title, Modifier.padding(top = 14.dp), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, textAlign = TextAlign.Center)
        Text(c.msg, Modifier.padding(top = 6.dp), color = C.Soft, fontSize = 15.sp, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(c.sum.toString() to (if (c.ex.unit == "push-ups") "push-ups" else "reps"), c.sets.toString() to "sets", Fmt.clock(c.time) to "time").forEach { (v, l) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .06f)).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(18.dp)).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(v, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(l.uppercase(), color = C.Dim, fontSize = 10.sp, letterSpacing = 1.6.sp)
                }
            }
        }
        if (c.ask) {
            Text("HOW WAS IT?", Modifier.padding(top = 22.dp), color = C.Dim, fontSize = 12.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(Feel.Hard, Feel.Normal, Feel.Easy).forEach { f ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(f.color.copy(alpha = .12f)).border(1.dp, f.color.copy(alpha = .45f), RoundedCornerShape(20.dp))
                            .press({ ctl.sounds.vib(20); ctl.closeCelebration(f.v) }, .92f).padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Ic.gauge(f.v), null, Modifier.size(34.dp), tint = f.color)
                        Text(f.label, Modifier.padding(top = 4.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(if (c.ask) "Skip" else "Close", Modifier.padding(top = 18.dp).press({ ctl.closeCelebration(0) }).padding(10.dp), color = C.Dim, fontSize = 14.sp)
    }
}

/** "Badge unlocked" with a spinning medal and light rays. */
@Composable
private fun BadgeCard(ctl: AppCtl) {
    val b = ctl.badgeShown ?: return
    val s = popIn(b)
    val spin = remember(b) { Animatable(-200f) }
    LaunchedEffect(b) { spin.animateTo(0f, tween(1100, easing = CubicBezierEasing(.2f, .9f, .25f, 1f))) }
    val rays = rememberInfiniteTransition(label = "rays")
    val r by rays.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "r")
    Column(Modifier.fillMaxWidth().press({ ctl.closeBadge() }, 1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(220.dp).rotate(r).background(Brush.sweepGradient(List(12) { i -> if (i % 2 == 0) b.tier.light.copy(alpha = .22f) else Color.Transparent }), CircleShape))
            Box(Modifier.size(220.dp).background(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f))), CircleShape))
            Box(Modifier.scale(s).rotate(spin.value)) { Medal(b, true, 120.dp) }
        }
        Text("BADGE UNLOCKED", color = b.tier.light, fontSize = 12.sp, letterSpacing = 3.sp, fontWeight = FontWeight.ExtraBold)
        Text(b.name, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(b.how, Modifier.padding(top = 6.dp), color = C.Soft, fontSize = 15.sp, textAlign = TextAlign.Center)
        Text(if (ctl.badgesWaiting > 0) "Tap for next badge" else "Tap to close", Modifier.padding(top = 22.dp), color = C.Dim, fontSize = 13.sp)
    }
}

/** "Too easy?" after 3 Easy ratings in a row. */
@Composable
private fun LevelUpCard(ctl: AppCtl) {
    val x = ctl.levelUp ?: return
    val e = ctl.data.ex(x) ?: return
    val o = ctl.data.settingsOf(e)
    val cur = o.repsFor(e)
    val nx = if (e.isPush) cur + 2 else cur + 1
    val s = popIn(x)
    DialogCard(Modifier.scale(s)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(e.acc.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(Ic.up, null, Modifier.size(32.dp), tint = e.acc)
        }
        Text("Too easy?", Modifier.padding(top = 12.dp), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Your last 3 ${e.name} workouts felt easy.", Modifier.padding(top = 6.dp), color = C.Soft, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text("Go up to", Modifier.padding(top = 8.dp), color = C.Soft, fontSize = 14.sp)
        Text("$nx reps", color = e.acc, fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text("per set (now $cur)", color = C.Dim, fontSize = 13.sp)
        ButtonRow {
            Mini("Yes, go up", { ctl.levelUpAnswer(true) }, primary = true, acc = e.acc)
            Mini("Not now", { ctl.levelUpAnswer(false) })
        }
    }
}

/** "New version available" — download and install straight from GitHub. */
@Composable
private fun UpdateCard(ctl: AppCtl) {
    val u = ctl.update ?: return
    val acc = C.Green
    val s = popIn(u.version)
    DialogCard(Modifier.scale(s)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(acc.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(Ic.down, null, Modifier.size(32.dp), tint = acc)
        }
        Text("Update available", Modifier.padding(top = 12.dp), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("IronFast ${u.version}", color = acc, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text("You have ${ctl.updater.current}", color = C.Dim, fontSize = 13.sp)
        if (u.notes.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(max = 140.dp).verticalScroll(rememberScrollState())) {
                Text(u.notes, color = C.Soft, fontSize = 13.sp)
            }
        }
        ctl.updateProgress?.let { UpdateBar(it, acc) }
        if (ctl.updateMsg.isNotEmpty() && ctl.updateBusy.not() && ctl.updateMsg.startsWith("Version").not()) Text(ctl.updateMsg, Modifier.padding(top = 8.dp), color = C.Soft, fontSize = 13.sp, textAlign = TextAlign.Center)
        ButtonRow {
            Mini(if (ctl.updateBusy) "Downloading…" else "Update now", { ctl.downloadUpdate() }, primary = true, acc = acc)
            Mini("Later", { ctl.updateLater() })
        }
        Text("Your workouts stay on the phone", Modifier.padding(top = 10.dp), color = C.Dim, fontSize = 12.sp)
    }
}

/** Sunday summary of the week. */
@Composable
private fun WeekCard(ctl: AppCtl) {
    val o = Weeks.data(ctl.data, 0)
    val s = popIn(ctl.weekShown)
    DialogCard(Modifier.scale(s)) {
        Text("Your week", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(Weeks.range(0), Modifier.padding(top = 2.dp, bottom = 14.dp), color = C.Dim, fontSize = 13.sp)
        WeekBody(ctl.data)
        ButtonRow { Mini(if (o.days >= 3) "Great week! 💪" else "Keep going!", { ctl.weekShown = false }, primary = true, acc = ctl.ex.acc) }
    }
}

/** New / edit your own exercise: name, color, with or without weight. */
@Composable
private fun ExerciseCard(ctl: AppCtl) {
    val id = ctl.exDialog ?: return
    val c = ctl.data.custom.firstOrNull { it.id == id && !it.del }
    val used = ctl.data.exercises.map { it.color.lowercase() }
    var name by remember(id) { mutableStateOf(c?.name ?: "") }
    var col by remember(id) { mutableStateOf(c?.color ?: (Exercises.PALETTE.firstOrNull { it !in used } ?: Exercises.PALETTE[0])) }
    var w by remember(id) { mutableStateOf(c?.weighted ?: false) }
    var del by remember(id) { mutableStateOf(false) }
    val acc = hexColor(col)
    DialogCard {
        Text(if (c != null) "EDIT EXERCISE" else "NEW EXERCISE", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
        Spacer(Modifier.height(14.dp))
        Field(name, { if (it.length <= 22) name = it }, Modifier.fillMaxWidth(), placeholder = "Name, e.g. Squats")
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Exercises.PALETTE.forEach { p ->
                val on = p == col
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(hexColor(p)).then(if (on) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                        .press({ col = p }, .85f),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Mini("No weight", { w = false }, primary = !w, acc = acc, small = true)
            Mini("With weight (lbs)", { w = true }, primary = w, acc = acc, small = true)
        }
        ButtonRow(top = 16.dp) {
            Mini("Save", { val n = name.trim(); if (n.isNotEmpty()) ctl.saveExercise(c?.id, n, col, w) }, primary = true, acc = acc)
            Mini("Cancel", { ctl.exDialog = null })
            if (c != null) Mini(if (del) "Tap again to delete" else "Delete", { if (!del) del = true else ctl.deleteExercise(c.id) }, danger = true)
        }
    }
}

@Composable
private fun DialogCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF141416)).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(28.dp)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** "NEW RECORD" card at the top, closes by itself after 5 seconds. */
@Composable
private fun RecordsToast(ctl: AppCtl) {
    val r = ctl.records
    AnimatedVisibility(r != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        val (name, list) = r ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize().padding(top = 120.dp, start = 22.dp, end = 22.dp), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 380.dp).fillMaxWidth().scale(popIn(r)).clip(RoundedCornerShape(26.dp)).background(Color(0xF0141416))
                    .border(1.dp, C.Gold.copy(alpha = .4f), RoundedCornerShape(26.dp)).press({ ctl.records = null }, 1f).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Ic.trophyBig, null, Modifier.size(64.dp), tint = C.Gold)
                Text("NEW RECORD", Modifier.padding(top = 6.dp), color = C.Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                list.forEach { (l, v, u) ->
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                        Text(l, Modifier.weight(1f), color = C.Soft, fontSize = 14.sp)
                        Text(v, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        if (u.isNotEmpty()) Text(" $u", Modifier.padding(bottom = 3.dp), color = C.Dim, fontSize = 12.sp)
                    }
                }
                Text("$name · tap to close", Modifier.padding(top = 14.dp), color = C.Dim, fontSize = 12.sp)
            }
        }
    }
}

