package com.ludwig.pushup.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.ui.theme.C
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Press feedback: shrink a little while touched (like the old :active styles). */
@Composable
fun Modifier.press(onClick: () -> Unit, scaleTo: Float = .95f, enabled: Boolean = true): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scaleTo else 1f, tween(120), label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** Modern card fill: a little lighter at the top. */
val CardFill: Brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = .085f), Color.White.copy(alpha = .04f)))

/** Card edge: bright top edge fading out, like light hitting glass. */
val CardEdge: Brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = .17f), Color.White.copy(alpha = .04f)))

/** Frosted see-through card (.cal). */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 24.dp, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(radius)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(radius)).padding(padding),
        content = content,
    )
}

/** Card title row (.calh): title on the left, anything on the right. */
@Composable
fun CardHead(title: String, icon: ImageVector? = null, right: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = C.Txt); Spacer(Modifier.width(10.dp)) }
            Text(title, color = C.Txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = right)
    }
}

/** Small pill button (.mini). primary = filled with the accent color. */
@Composable
fun Mini(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false,
    acc: Color = C.Txt, small: Boolean = false, enabled: Boolean = true, leading: ImageVector? = null,
) {
    val bg = if (primary) acc else C.MiniBg
    val fg = when { primary -> Color.Black; danger -> C.Danger; else -> C.Txt }
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, if (primary) acc else C.Line, RoundedCornerShape(12.dp))
            .press(onClick, enabled = enabled).padding(horizontal = if (small) 12.dp else 18.dp, vertical = if (small) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(16.dp), tint = fg); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, fontSize = if (small) 12.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A row of buttons, centered (.eb). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ButtonRow(modifier: Modifier = Modifier, top: Dp = 12.dp, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth().padding(top = top), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** Round − / + button (.step). */
@Composable
fun StepBtn(label: String, onClick: () -> Unit, size: Dp = 32.dp, enabled: Boolean = true) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = .08f)).press(onClick, .88f, enabled),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (enabled) C.Txt else C.Dim, fontSize = (size.value * .62f).sp, lineHeight = (size.value * .62f).sp) }
}

/** Dim centered note (.detail). */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, top: Dp = 10.dp, size: TextUnit = 14.sp, color: Color = C.Dim) {
    Text(text, modifier.fillMaxWidth().padding(top = top), color = color, fontSize = size, textAlign = TextAlign.Center)
}

/** Group label in Settings (.sgrp). */
@Composable
fun GroupLabel(text: String) {
    Text(text.uppercase(), Modifier.padding(start = 4.dp, top = 6.dp), color = C.Dim, fontSize = 11.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight.Bold)
}

/** Number that counts up from 0 when the screen opens (like the old tiles). */
@Composable
fun CountUp(text: String, delayIndex: Int = 0, style: TextStyle) {
    val m = remember(text) { Regex("^(\\d+)(.*)$").find(text) }
    val target = m?.groupValues?.get(1)?.toIntOrNull()
    if (target == null || target == 0) { Text(text, style = style); return }
    val a = remember { Animatable(0f) }
    LaunchedEffect(target) { a.animateTo(1f, tween(700 + delayIndex * 60, easing = CubicBezierEasing(.33f, 1f, .68f, 1f))) }
    Text(if (a.value >= 1f) text else (target * a.value).roundToInt().toString() + (m.groupValues[2]), style = style)
}

/** Number tiles in two columns (.tiles). hot = first tile in the accent color. */
@Composable
fun Tiles(items: List<Pair<String, String>>, hot: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(2).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { c, (v, l) ->
                    val i = r * 2 + c
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                            .background(if (i == 0) Brush.verticalGradient(listOf(hot.copy(alpha = .16f), Color.White.copy(alpha = .04f))) else CardFill)
                            .border(1.dp, if (i == 0) SolidColor(hot.copy(alpha = .4f)) else CardEdge, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 15.dp),
                    ) {
                        CountUp(v, i, TextStyle(color = if (i == 0) hot else C.Txt, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp))
                        Text(l.uppercase(), color = C.Dim, fontSize = 11.sp, letterSpacing = 1.7.sp, maxLines = 1)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Segmented choice of small buttons. */
@Composable
fun Seg(options: List<Pair<String, String>>, selected: String, acc: Color, onPick: (String) -> Unit, small: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) -> Mini(label, { onPick(id) }, primary = id == selected, acc = acc, small = small) }
    }
}

/** Dark text box for numbers / names. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", numeric: Boolean = false,
    decimal: Boolean = false, size: TextUnit = 18.sp, center: Boolean = false,
) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(C.InputBg).border(1.dp, C.Line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(placeholder, color = C.Dim, fontSize = size, modifier = if (center) Modifier.fillMaxWidth() else Modifier, textAlign = if (center) TextAlign.Center else TextAlign.Start)
        BasicTextField(
            value, onChange, singleLine = true, cursorBrush = SolidColor(C.Txt),
            textStyle = TextStyle(color = C.Txt, fontSize = size, textAlign = if (center) TextAlign.Center else TextAlign.Start),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else if (numeric) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The big progress circle: dark track, gradient arc from the top, glowing head dot.
 * f = 0..1, width = stroke width in viewBox units (200 = full size).
 */
@Composable
fun ProgressRing(
    f: Float, c1: Color, c2: Color, modifier: Modifier = Modifier, track: Color = Color(0xFF141418), trackAlpha: Float = 1f,
    stroke: Float = 10f, radius: Float = 92f, head: Boolean = true, headColor: Color = Color.White, glow: Boolean = true,
) {
    val anim by animateFloatAsState(f.coerceIn(0f, 1f), tween(250, easing = FastOutSlowInEasing), label = "ring")
    Canvas(modifier) {
        val k = size.minDimension / 200f
        val r = radius * k
        val sw = stroke * k
        val tl = Offset(center.x - r, center.y - r)
        val sz = Size(2 * r, 2 * r)
        drawCircle(track.copy(alpha = track.alpha * trackAlpha), r, center, style = Stroke(sw))
        if (anim > 0.001f) {
            val brush = Brush.linearGradient(listOf(c1, c2), Offset(0f, 0f), Offset(size.width, size.height))
            if (glow) rotate(-90f) { drawArc(c2.copy(alpha = .25f), 0f, 360f * anim, false, tl, sz, style = Stroke(sw * 2.2f, cap = StrokeCap.Round)) }
            rotate(-90f) { drawArc(brush, 0f, 360f * anim, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round)) }
            if (head && anim > 0.004f && anim < 0.996f) {
                val a = (anim * 2 * Math.PI - Math.PI / 2)
                val p = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
                drawCircle(c2.copy(alpha = .35f), sw * 1.1f, p)
                drawCircle(headColor, sw * .65f, p)
            }
        }
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

/** Thin progress bar (badges, fasts). */
@Composable
fun Bar(f: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, track: Color = Color.White.copy(alpha = .08f)) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(track)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(height)).background(color))
    }
}

/** Outline chip with a colored dot. */
@Composable
fun DotChip(text: String, color: Color, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(99.dp)).background(if (filled) color else Color(0xFF0D0D10)).border(BorderStroke(1.dp, color), RoundedCornerShape(99.dp))
            .press(onClick).padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (filled) Color.Black.copy(alpha = .5f) else color))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (filled) Color.Black else C.Txt, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
