package com.ludwig.pushup.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludwig.pushup.AppCtl
import com.ludwig.pushup.Screen
import com.ludwig.pushup.ui.components.ConfettiLayer
import com.ludwig.pushup.ui.components.Ic
import com.ludwig.pushup.ui.components.MiniToast
import com.ludwig.pushup.ui.components.press
import com.ludwig.pushup.ui.dialogs.Overlays
import com.ludwig.pushup.ui.theme.C
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.delay

/** Space taken by the top dock, so screens start below it. */
private var dockHeight by androidx.compose.runtime.mutableStateOf(150.dp)

/** Ticks once a second for clocks (fasting time, etc.). */
@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) { while (true) { delay(periodMs - System.currentTimeMillis() % periodMs); now = System.currentTimeMillis() } }
    return now
}

fun AppCtl.sectionColor(): Color = when (screen) {
    Screen.Fasting -> C.Green
    Screen.Walking -> C.Amber
    else -> ex.acc
}

@Composable
fun AppRoot(ctl: AppCtl, onExit: () -> Unit) {
    val haze = remember { HazeState() }
    // The workout clock: runs every frame while something is going on and the app is on screen.
    val running = ctl.engine.running
    LaunchedEffect(running) { while (running) { withFrameNanos { }; ctl.engine.step() } }
    // Back: other screens go Home; on Home leave the app (a running workout keeps going in the background).
    BackHandler { if (ctl.screen != Screen.Home) ctl.go(Screen.Home) else onExit() }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Box(Modifier.fillMaxSize().haze(haze)) {
            AnimatedContent(
                ctl.screen, label = "screen",
                transitionSpec = { (fadeIn(tween(250)) + slideInVertically(tween(350)) { it / 40 }) togetherWith fadeOut(tween(150)) },
            ) { s ->
                when (s) {
                    Screen.Home -> HomeScreen(ctl)
                    Screen.Workout -> WorkoutScreen(ctl)
                    Screen.Progress, Screen.History, Screen.Badges -> ProgressScreen(ctl, s)
                    Screen.Settings -> SettingsScreen(ctl)
                    Screen.Fasting -> FastingScreen(ctl)
                    Screen.Walking -> WalkingScreen(ctl)
                }
            }
        }
        Dock(ctl, haze, Modifier.align(Alignment.TopCenter))
        TabBar(ctl, haze, Modifier.align(Alignment.BottomCenter))
        Overlays(ctl)
        ConfettiLayer(ctl.confetti)
        MiniToast(ctl.toastText, ctl.toastKey) { ctl.toastText = null }
    }
}

private val glassStyle = HazeStyle(backgroundColor = C.Bg, tint = HazeTint(Color(0xA8141412)), blurRadius = 26.dp, noiseFactor = 0f)
private val pillStyle = HazeStyle(backgroundColor = C.Bg, tint = HazeTint(Color(0x9E2C2D30)), blurRadius = 24.dp, noiseFactor = 0f)

/** IRONFAST title, fasting + badges buttons, and the section icons. Stays at the top of every screen. */
@Composable
private fun Dock(ctl: AppCtl, haze: HazeState, modifier: Modifier) {
    val density = LocalDensity.current
    val tb by animateColorAsState(ctl.sectionColor(), tween(300), label = "tb")
    Column(
        modifier.fillMaxWidth().hazeChild(haze, glassStyle).drawBehind {
            drawLine(Color.White.copy(alpha = .07f), Offset(0f, size.height - 1), Offset(size.width, size.height - 1), 1f)
        }.onSizeChanged { dockHeight = with(density) { it.height.toDp() } }.statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 452.dp).fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString { append("IRON"); withStyle(SpanStyle(color = tb)) { append("FAST") } },
                Modifier.weight(1f), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp,
            )
            Row(Modifier.clip(RoundedCornerShape(30.dp)).background(Color(0xB31C1C1A)).padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                FastButton(ctl)
                IconBtn(Ic.trophy) { ctl.go(Screen.Badges) }
            }
        }
        val cur = when (ctl.screen) { Screen.History, Screen.Badges -> Screen.Progress; else -> ctl.screen }
        Row(
            Modifier.widthIn(max = 452.dp).fillMaxWidth().clip(RoundedCornerShape(40.dp)).background(Color.White.copy(alpha = .07f))
                .border(1.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(40.dp)).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                Triple(Screen.Home, Ic.gridHome, Color(0xFFFFD84F)), Triple(Screen.Workout, Ic.dumbbellBold, ctl.ex.acc),
                Triple(Screen.Walking, Ic.walkBold, C.AmberLight), Triple(Screen.Progress, Ic.barsBold, Color(0xFF5AB0FF)),
            ).forEach { (s, ic, col) ->
                val on = cur == s
                val bg by animateColorAsState(if (on) col.copy(alpha = .2f) else Color.Transparent, tween(250), label = "dockbg")
                val fg by animateColorAsState(if (on) col else Color(0xFFB4B6BC), tween(250), label = "dockfg")
                Box(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(32.dp)).background(bg)
                        .then(if (on) Modifier.border(1.dp, col.copy(alpha = .35f), RoundedCornerShape(32.dp)) else Modifier)
                        .press({ ctl.go(s) }, .94f),
                    contentAlignment = Alignment.Center,
                ) { Icon(ic, s.name, Modifier.size(28.dp), tint = fg) }
            }
        }
    }
}

@Composable
private fun IconBtn(ic: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).press(onClick, .9f), contentAlignment = Alignment.Center) {
        Icon(ic, null, Modifier.size(24.dp), tint = Color(0xFFF3F3F3))
    }
}

/** Green apple: opens Fasting; shows h:mm while a fast runs. */
@Composable
private fun FastButton(ctl: AppCtl) {
    val cur = ctl.data.fast.cur
    val now = rememberNow(15000)
    val here = ctl.screen == Screen.Fasting
    val bg = when { here -> C.Green; cur > 0 -> C.Green.copy(alpha = .18f); else -> Color.Transparent }
    val fg = if (here) Color(0xFF04150A) else C.GreenLight
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(bg).press({ ctl.go(Screen.Fasting) }, .9f).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.appleBold, "Fasting", Modifier.size(24.dp), tint = fg)
        if (cur > 0) {
            val m = ((now - cur) / 60000).coerceAtLeast(0)
            Text(" ${m / 60}:" + (m % 60).toString().padStart(2, '0'), color = fg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** Floating glass pill at the bottom: Home, History, Progress, Settings, and the round + (workout). */
@Composable
private fun TabBar(ctl: AppCtl, haze: HazeState, modifier: Modifier) {
    val tb by animateColorAsState(ctl.sectionColor(), tween(300), label = "tb2")
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f, fill = false).widthIn(max = 400.dp).height(68.dp).clip(RoundedCornerShape(40.dp)).hazeChild(haze, pillStyle)
                .border(1.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(40.dp)).padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Triple(Screen.Home, Ic.tabHome, "Home"), Triple(Screen.History, Ic.tabHistory, "History"), Triple(Screen.Progress, Ic.tabProgress, "Progress"), Triple(Screen.Settings, Ic.gear, "Settings"))
                .forEach { (s, ic, label) ->
                    val on = ctl.screen == s
                    Column(
                        Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(32.dp)).background(if (on) Color.White.copy(alpha = .15f) else Color.Transparent).press({ ctl.go(s) }, .94f),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(ic, label, Modifier.size(25.dp), tint = if (on) tb else Color(0xFFD4D5D9))
                        Text(label, color = if (on) Color.White else Color(0xFFD4D5D9), fontSize = 12.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                    }
                }
        }
        val on = ctl.screen == Screen.Workout
        Box(
            Modifier.size(68.dp).clip(CircleShape).hazeChild(haze, pillStyle).border(1.dp, Color.White.copy(alpha = .1f), CircleShape).press({ ctl.go(Screen.Workout) }, .9f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(tb).then(if (on) Modifier.border(3.dp, Color.White.copy(alpha = .85f), CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.plus, "Workout", Modifier.size(30.dp), tint = Color.Black) }
        }
    }
}

/** A scrolling screen below the dock, with the section's colored glow at the top. */
@Composable
fun ScreenColumn(glow: Brush? = null, scroll: ScrollState = rememberScrollState(), gap: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
        if (glow != null) Box(Modifier.fillMaxWidth().height(560.dp).background(glow))
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 480.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = dockHeight + 16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            content()
            Spacer(Modifier.height(104.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Colored glow at the top of a section (120% wide ellipse, 340 tall). */
fun topGlow(c: Color, a: Float): Brush = Brush.verticalGradient(0f to c.copy(alpha = a), .6f to c.copy(alpha = a * .25f), 1f to Color.Transparent, endY = 900f)

/** The gold/olive glow of the home and workout screens. */
val goldGlow: Brush = Brush.verticalGradient(
    0f to Color(0xFF3A3218), .2f to Color(0xFF2B2A17), .4f to Color(0xFF1A211D), .7f to Color(0xFF121616), 1f to C.Bg,
)

