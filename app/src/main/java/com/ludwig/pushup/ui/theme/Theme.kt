package com.ludwig.pushup.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** IronFast colors (from the HTML version). */
object C {
    val Bg = Color(0xFF0D0F10)
    val Txt = Color(0xFFF4F4F6)
    val Dim = Color(0xFF7D7D88)
    val Soft = Color(0xFFA6A8AD)
    val Line = Color(0xFF24262B)
    val Glass = Color.White.copy(alpha = .055f)
    val GlassLine = Color.White.copy(alpha = .08f)
    val MiniBg = Color(0xFF15151B)
    val InputBg = Color(0xFF0F0F13)
    val Danger = Color(0xFFFF6B7A)
    val Cyan = Color(0xFF31E6FF)
    val Magenta = Color(0xFFFF4FD8)
    val Mint = Color(0xFF2EE6A6)
    val Gold = Color(0xFFFFD84F)
    val Green = Color(0xFF22C55E)
    val GreenLight = Color(0xFF4ADE80)
    val GreenDark = Color(0xFF15803D)
    val Amber = Color(0xFFF59E0B)
    val AmberLight = Color(0xFFFBBF24)
    val AmberDark = Color(0xFFB45309)
    val Water = Color(0xFF38BDF8)
    val WaterLight = Color(0xFF7DD3FC)
    val Up = Color(0xFF4ADE80)
    val Down = Color(0xFFFF6B7A)
}

@Composable
fun IronTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF3B9BFF), onPrimary = Color.Black, background = C.Bg, surface = Color(0xFF17191C),
            onSurface = C.Txt, onBackground = C.Txt, surfaceVariant = Color(0xFF22252A), onSurfaceVariant = C.Soft,
            surfaceContainerHigh = Color(0xFF1C1E22), surfaceContainerHighest = Color(0xFF26292E),
        ),
        content = content,
    )
}
