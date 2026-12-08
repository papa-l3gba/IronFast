package com.ludwig.pushup.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.Confetti
import com.ludwig.pushup.ui.theme.C
import kotlinx.coroutines.delay
import kotlin.random.Random

private class Piece(val x: Float, val dx: Float, val rot: Float, val dur: Float, val delay: Float, val color: Color, val w: Float, val h: Float)

/** Falling confetti over the whole screen. */
@Composable
fun ConfettiLayer(c: Confetti?) {
    if (c == null) return
    val pieces = remember(c.key) {
        List(c.count) { i ->
            Piece(Random.nextFloat(), Random.nextFloat() * 140 - 70, Random.nextFloat() * 900 - 450, 1.8f + Random.nextFloat() * 1.8f, Random.nextFloat() * .6f, c.colors[i % c.colors.size], 8f, 14f)
        }
    }
    val t = remember(c.key) { Animatable(0f) }
    LaunchedEffect(c.key) { t.snapTo(0f); t.animateTo(4.4f, tween(4400, easing = LinearEasing)) }
    if (t.value >= 4.4f) return
    Canvas(Modifier.fillMaxSize()) {
        val d = density
        for (p in pieces) {
            val k = ((t.value - p.delay) / p.dur).coerceIn(0f, 1f)
            if (k <= 0f || k >= 1f) continue
            val x = p.x * size.width + p.dx * d * k
            val y = -20 * d + (size.height + 40 * d) * k
            rotate(p.rot * k, Offset(x, y)) {
                drawRect(p.color.copy(alpha = 1f - k * .3f), Offset(x - p.w * d / 2, y - p.h * d / 2), Size(p.w * d, p.h * d))
            }
        }
    }
}

/** Small floating note at the bottom (toastMini). */
@Composable
fun MiniToast(text: String?, key: Int, onGone: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (text == null) return@LaunchedEffect
        shown = true
        delay(2600)
        shown = false
        delay(300)
        onGone()
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 92.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(shown && text != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            Text(
                text.orEmpty(),
                Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xF0202226))
                    .border(1.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(99.dp)).padding(horizontal = 18.dp, vertical = 11.dp),
                color = C.Txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
