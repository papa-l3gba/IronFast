package com.ludwig.pushup.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.data.AppData
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.logic.Feel
import com.ludwig.pushup.logic.Weeks
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.Medal
import com.ludwig.pushup.ui.theme.C
import kotlin.math.roundToInt

/** Big page title: "MY PROGRESS" with the second word in the section color. */
@Composable
fun PageTitle(a: String, b: String, color: Color) {
    Text(
        buildAnnotatedString { append(a); withStyle(SpanStyle(color = color)) { append(b) } },
        Modifier.padding(top = 4.dp, bottom = 2.dp), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.6.sp,
    )
}

/** Hard / Normal / Easy pill with its gauge icon. */
@Composable
fun FeelPill(f: Feel) {
    Row(
        Modifier.clip(RoundedCornerShape(99.dp)).background(f.color.copy(alpha = .14f)).border(1.dp, f.color.copy(alpha = .35f), RoundedCornerShape(99.dp))
            .padding(start = 5.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.gauge(f.v), null, Modifier.size(14.dp), tint = f.color)
        Spacer(Modifier.width(4.dp))
        Text(f.label, color = f.color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/** "+12% vs last week" / "new". */
@Composable
private fun Pct(a: Int, b: Int) {
    if (a == 0) return
    if (b == 0) { Text("new", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold); return }
    val p = ((a - b) * 100.0 / b).roundToInt()
    Text((if (p >= 0) "+" else "") + p + "% vs last week", color = if (p >= 0) C.Mint else C.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

/** The week summary: reps, workout days, fasts, weight, per exercise, badges. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekBody(d: AppData, off: Int = 0) {
    val o = Weeks.data(d, off)
    val p = Weeks.data(d, off - 1)
    val wd2 = if (o.w1 > 0 && o.w0 > 0) ((o.w1 - o.w0) * 10).roundToInt() / 10.0 else null
    @Composable
    fun box(m: Modifier, content: @Composable () -> Unit) {
        Column(m.clip(RoundedCornerShape(18.dp)).background(Color(0xFF101016)).border(1.dp, C.Line, RoundedCornerShape(18.dp)).padding(12.dp)) { content() }
    }
    @Composable
    fun lab(t: String) = Text(t.uppercase(), color = C.Dim, fontSize = 10.sp, letterSpacing = 1.4.sp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            box(Modifier.weight(1f)) { Text(Fmt.n(o.reps), color = C.Txt, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); lab("Reps"); Pct(o.reps, p.reps) }
            box(Modifier.weight(1f)) {
                Text(buildAnnotatedString { append(o.days.toString()); withStyle(SpanStyle(fontSize = 14.sp, color = C.Dim, fontWeight = FontWeight.Normal)) { append(" / 7") } },
                    color = C.Txt, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                lab("Workout days"); Pct(o.days, p.days)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            box(Modifier.weight(1f)) {
                Text(o.fasts.toString(), color = C.Green, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); lab("Fasts")
                Text(if (o.fasts > 0) "${(o.fastHours / o.fasts * 10).roundToInt() / 10.0}h average".replace(".0h", "h") else "none yet", color = C.Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            box(Modifier.weight(1f)) {
                Text(if (o.w1 > 0) Fmt.kg(o.w1) else "–", color = C.Txt, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); lab("Weight lbs")
                if (wd2 != null && wd2 != 0.0) Text((if (wd2 > 0) "+" else "") + Fmt.kg(wd2) + " this week", color = if (wd2 < 0) C.Mint else C.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                else Text(if (o.w1 > 0) "no change" else "not logged", color = C.Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        val ex = d.exercises.filter { (o.per[it.id] ?: 0) > 0 }
        if (ex.isNotEmpty()) Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ex.forEach { x ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(x.acc)); Spacer(Modifier.width(8.dp))
                    Text(x.name, Modifier.weight(1f), color = C.Txt, fontSize = 13.sp)
                    Text(Fmt.n(o.per[x.id] ?: 0), color = C.Txt, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (o.badges.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            o.badges.forEach { Medal(it, true, 42.dp) }
        }
    }
}

/** Bars with value on top and a label underneath (.chart). */
@Composable
fun BarChart(items: List<Triple<Float, String, String>>, color: Color, nowIndex: Int, height: Int = 150) {
    val mx = items.maxOfOrNull { it.first } ?: 0f
    Row(Modifier.fillMaxWidth().height(height.dp).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        items.forEachIndexed { i, (v, top, label) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                Text(top, color = C.Txt, fontSize = 10.sp, maxLines = 1, softWrap = false)
                val pc = if (mx > 0) maxOf(.02f, v / mx) else .02f
                Box(Modifier.fillMaxWidth().fillMaxHeight(pc * .78f).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(color.copy(alpha = if (i == nowIndex) 1f else .8f)))
                Text(label, color = C.Dim, fontSize = 9.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Simple line chart (body weight). */
@Composable
fun LineChart(pts: List<Pair<Long, Double>>, color: Color, modifier: Modifier = Modifier) {
    if (pts.isEmpty()) return
    var mn = pts.minOf { it.second }; var mx = pts.maxOf { it.second }
    if (mx - mn < 4) { mn -= 2; mx += 2 }
    val t0 = pts.first().first; val span = maxOf(1L, pts.last().first - t0)
    Box(modifier.fillMaxWidth().height(130.dp)) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val w = size.width; val h = size.height
            fun x(t: Long) = if (pts.size == 1) w / 2 else w * (12 + (t - t0).toFloat() / span * 276) / 300f
            fun y(v: Double) = h * (14 + ((mx - v) / (mx - mn)).toFloat() * 92) / 130f
            val path = Path()
            pts.forEachIndexed { i, (t, v) -> if (i == 0) path.moveTo(x(t), y(v)) else path.lineTo(x(t), y(v)) }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            pts.forEach { (t, v) -> drawCircle(color, 3.dp.toPx(), Offset(x(t), y(v))) }
        }
        Text(Fmt.kg(mx), Modifier.align(Alignment.TopStart), color = C.Dim, fontSize = 9.sp)
        Text(Fmt.kg(mn), Modifier.align(Alignment.BottomStart).padding(bottom = 8.dp), color = C.Dim, fontSize = 9.sp)
    }
}

