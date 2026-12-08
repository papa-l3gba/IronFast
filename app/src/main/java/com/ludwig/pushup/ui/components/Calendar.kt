package com.ludwig.pushup.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.data.Day
import com.ludwig.pushup.data.Fmt
import com.ludwig.pushup.ui.theme.C
import java.time.LocalDate

/** How one calendar day looks. colors: 1 = filled, several = diagonal stripes. */
data class DayLook(
    val colors: List<Color> = emptyList(), val text: Color = C.Dim, val bold: Boolean = false, val small: String? = null,
    val dot: Color? = null, val missed: Boolean = false,
)

/** Month header with ‹ › and the month name. */
@Composable
fun MonthHead(month: LocalDate, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        StepBtn("‹", onPrev, 38.dp)
        Text(Fmt.monthYear(month), color = C.Txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        StepBtn("›", onNext, 38.dp)
    }
}

/** A month grid starting on Monday. Days animate in when the month changes. */
@Composable
fun MonthGrid(month: LocalDate, selected: String, look: (String) -> DayLook, onPick: (String) -> Unit) {
    val first = month.withDayOfMonth(1)
    val lead = Day.wd(first)
    val dim = first.lengthOfMonth()
    val today = Day.todayKey()
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), color = C.Dim, fontSize = 10.sp, textAlign = TextAlign.Center, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.padding(top = 6.dp))
        val cells = lead + dim
        val rows = (cells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 0 until rows) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 7) {
                    val i = r * 7 + c
                    val n = i - lead + 1
                    if (n < 1 || n > dim) { Spacer(Modifier.weight(1f).aspectRatio(1f)); continue }
                    val k = Day.key(first.withDayOfMonth(n))
                    DayCell(Modifier.weight(1f), n, k == today, k == selected, look(k), month.toString() + n) { onPick(k) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(modifier: Modifier, n: Int, today: Boolean, sel: Boolean, l: DayLook, animKey: String, onClick: () -> Unit) {
    val a = remember(animKey) { Animatable(0f) }
    LaunchedEffect(animKey) { kotlinx.coroutines.delay(n * 11L); a.animateTo(1f, tween(380, easing = CubicBezierEasing(.2f, .9f, .25f, 1f))) }
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        l.colors.size == 1 -> Modifier.background(l.colors[0], shape)
        l.colors.size > 1 -> Modifier.background(Brush.linearGradient(l.colors.flatMap { listOf(it, it) }), shape)
        else -> Modifier.background(Color(0xFF0F0F13), shape)
    }
    Box(
        modifier.aspectRatio(1f).graphicsLayer { alpha = a.value; scaleX = .7f + .3f * a.value; scaleY = .7f + .3f * a.value }
            .then(if (today) Modifier.border(2.dp, Color.White, RoundedCornerShape(14.dp)).padding(3.dp) else Modifier)
            .clip(shape).then(bg)
            .then(if (sel) Modifier.border(2.dp, Color.White, shape) else if (l.missed) Modifier.border(1.5.dp, Color(0xFF6A6A75), shape) else Modifier)
            .press(onClick, .9f),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n.toString(), color = l.text, fontSize = 13.sp, fontWeight = if (l.bold) FontWeight.ExtraBold else FontWeight.Normal, lineHeight = 14.sp)
            if (l.small != null) Text(l.small, color = l.text.copy(alpha = .9f), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 10.sp)
        }
        if (l.dot != null) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).clip(RoundedCornerShape(50)).background(l.dot).padding(3.dp))
    }
}
