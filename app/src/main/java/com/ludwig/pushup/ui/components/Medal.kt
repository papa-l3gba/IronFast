package com.ludwig.pushup.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ludwig.pushup.logic.Badge
import com.ludwig.pushup.logic.BadgeIcon

fun BadgeIcon.vector(): ImageVector = when (this) {
    BadgeIcon.Star -> Ic.star
    BadgeIcon.Flame -> Ic.flame
    BadgeIcon.Bolt -> Ic.bolt
    BadgeIcon.Cal -> Ic.calCheck
    BadgeIcon.Crown -> Ic.crown
    BadgeIcon.Apple -> Ic.appleBadge
    BadgeIcon.Moon -> Ic.moon
    BadgeIcon.Heart -> Ic.heart
    BadgeIcon.Dumb -> Ic.dumbBadge
}

/** Round badge medal: shiny tier colors when earned, dashed outline when not. */
@Composable
fun Medal(b: Badge, on: Boolean, size: Dp = 56.dp) {
    val m = Modifier.size(size).clip(CircleShape)
    val box = if (on) m.background(Brush.radialGradient(listOf(b.tier.light, b.tier.dark), center = Offset.Unspecified))
        .drawBehind { }.border(1.5.dp, Color.White.copy(alpha = .35f), CircleShape)
    else m.background(Color(0xFF111116)).drawBehind {
        drawCircle(Color(0xFF2A2A33), this.size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
    }
    Box(box, contentAlignment = Alignment.Center) {
        Icon(b.icon.vector(), null, Modifier.size(size * .47f).padding(0.dp), tint = if (on) Color.White else Color(0xFF3D3D48))
    }
}
