package com.ludwig.pushup.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The same line icons as the HTML version, drawn from their SVG paths (24 x 24). */
object Ic {
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"
    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

    /** Outline icon (stroke = width), drawn in white; tint it where it is used. */
    fun line(w: Float, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (p in paths) b.addPath(
            pathData = addPathNodes(p), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = w,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }

    /** Filled icon. */
    fun fill(vararg paths: String): ImageVector {
        val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (p in paths) b.addPath(pathData = addPathNodes(p), fill = SolidColor(Color.White))
        return b.build()
    }

    /** Bold icon: thick stroked lines plus filled shapes. */
    fun bold(w: Float, strokes: List<String>, fills: List<String>): ImageVector {
        val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (p in strokes) b.addPath(
            pathData = addPathNodes(p), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = w,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        for (p in fills) b.addPath(pathData = addPathNodes(p), fill = SolidColor(Color.White))
        return b.build()
    }

    // ---- Bold set (v6.2 refresh) ----
    val walkBold by lazy {
        bold(3f, listOf("M12.6 8.5L11 14M12.4 9.2L9 11.2L7.6 14M12.4 9.2L15 12L17.8 12.6M11 14L8.6 17.6L6 20.6M11 14L14 16.8L14.8 21"), listOf(circle(13.6f, 4f, 2.4f)))
    }
    val dumbbellBold by lazy {
        fill(rect(7f, 10.6f, 10f, 2.8f, 1.4f), rect(4.2f, 6f, 3.6f, 12f, 1.6f), rect(16.2f, 6f, 3.6f, 12f, 1.6f), rect(1.5f, 8.8f, 2.4f, 6.4f, 1.2f), rect(20.1f, 8.8f, 2.4f, 6.4f, 1.2f))
    }
    val barsBold by lazy { fill(rect(3f, 12f, 4.6f, 9f, 2.3f), rect(9.7f, 7f, 4.6f, 14f, 2.3f), rect(16.4f, 3f, 4.6f, 18f, 2.3f)) }
    val appleBold by lazy { bold(2f, listOf("M12 7.6V4.6"), listOf(APPLE1, "M12 5.2c.6-1.8 2.2-2.8 4-2.6-.3 1.8-1.9 2.9-4 2.6z")) }

    private const val APPLE1 = "M12 7.6c-1.4-1.1-3-1.5-4.6-1C4.9 7.4 3.8 10.4 4.4 13.5c.6 3.4 2.9 7.1 5.3 7.1.9 0 1.4-.5 2.3-.5s1.4.5 2.3.5c2.4 0 4.7-3.7 5.3-7.1.6-3.1-.5-6.1-3-6.9-1.6-.5-3.2-.1-4.6 1z"
    val apple by lazy { line(2f, APPLE1, "M12 7.6V4.6", "M12 5.2c.6-1.8 2.2-2.8 4-2.6-.3 1.8-1.9 2.9-4 2.6z") }
    val appleThin by lazy { line(1.8f, APPLE1, "M12 7.6V4.6", "M12 5.2c.6-1.8 2.2-2.8 4-2.6-.3 1.8-1.9 2.9-4 2.6z") }
    val trophy by lazy { line(2f, "M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0z", "M17 5h3v2a3 3 0 0 1-3 3M7 5H4v2a3 3 0 0 0 3 3") }
    val trophyBig by lazy { line(1.8f, "M6 9H4.5a2.5 2.5 0 0 1 0-5H6M18 9h1.5a2.5 2.5 0 0 0 0-5H18M4 22h16M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22M18 2H6v7a6 6 0 0 0 12 0V2z") }
    val gridHome by lazy { fill(rect(3f, 3f, 8f, 8f, 3f), rect(13f, 3f, 8f, 8f, 4f), rect(3f, 13f, 8f, 8f, 4f), rect(13f, 13f, 8f, 8f, 3f)) }
    val dumbbell by lazy { line(1.8f, "M6.5 6.5v11M17.5 6.5v11M3.5 9v6M20.5 9v6M6.5 12h11") }
    val walk by lazy { line(1.8f, circle(13f, 4f, 2f), "M9 21l2-6 3 3v3M7 13l2-4 4 1 3 3M11 15l-1-4") }
    val walk2 by lazy { line(2f, circle(13f, 4f, 2f), "M9 21l2-6 3 3v3M7 13l2-4 4 1 3 3M11 15l-1-4") }
    val bars by lazy { line(1.8f, "M4 20V10M10 20V4M16 20v-7M22 20H2") }
    val tabHome by lazy { line(2.2f, "M4 10.5 12 4l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5H15v-6H9v6H5.5A1.5 1.5 0 0 1 4 19z") }
    val tabHistory by lazy { line(2.2f, rect(3f, 5f, 18f, 16f, 3f), "M8 3v4M16 3v4M3 10h18M8 14h3M8 17h6") }
    val tabProgress by lazy { line(2.2f, "M5 20V12M10 20V6M15 20v-9M20 20V4") }
    val gear by lazy {
        line(
            2.1f, circle(12f, 12f, 3f),
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z",
        )
    }
    val plus by lazy { line(2.6f, "M12 5v14M5 12h14") }
    val calendar by lazy { line(2f, rect(3f, 5f, 18f, 16f, 3f), "M8 3v4M16 3v4M3 10h18") }
    val bell by lazy { line(2f, "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9", "M10.3 21a1.94 1.94 0 0 0 3.4 0") }
    val cloud by lazy { line(2f, "M17.5 19H8a5 5 0 1 1 1.1-9.9A6 6 0 0 1 20.6 12 3.5 3.5 0 0 1 17.5 19z", "M12 12v5M9.5 14.5 12 12l2.5 2.5") }
    val save by lazy { line(2f, "M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z", "M17 21v-8H7v8M7 3v5h8") }
    val drop by lazy { line(2f, "M12 2.7S5.5 9.6 5.5 14.2a6.5 6.5 0 0 0 13 0C18.5 9.6 12 2.7 12 2.7z") }
    val pulse by lazy { line(2f, "M22 12h-4l-3 9L9 3l-3 9H2") }
    val pencil by lazy { line(2.2f, "M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z") }
    val clock by lazy { line(2.2f, circle(12f, 12f, 9f), "M12 7v5l3 2") }
    val external by lazy { line(2.2f, "M14 3h7v7M10 14L21 3M21 14v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5") }
    val bellSmall by lazy { line(2f, "M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0") }
    val pause by lazy { fill(rect(6f, 5f, 4f, 14f, 1.5f), rect(14f, 5f, 4f, 14f, 1.5f)) }
    val play by lazy { fill("M8 5v14l11-7z") }
    val stop by lazy { fill(rect(6f, 6f, 12f, 12f, 2.5f)) }
    val check by lazy { line(3.2f, "M5 12.5l4.5 4.5L19 7.5") }
    val down by lazy { line(2.2f, "M12 3v12M7 10l5 5 5-5M4 20h16") }
    val up by lazy { line(2.4f, "M12 19V5M5 12l7-7 7 7") }
    val pushArt by lazy { line(1.8f, circle(18.5f, 7f, 2f), "M2.5 15.5l5-1.2 8.5-4.3M7.5 14.3l1.5 3.2M2 19h20") }
    val bodyArt by lazy { line(1.8f, circle(12f, 4.5f, 2f), "M5 9l7 1.5L19 9M12 10.5V15l-3 6M12 15l3 6") }

    /** "How was it?" gauges: needle left (easy), up (normal), right (hard). */
    fun gauge(f: Int): ImageVector = when (f) {
        3 -> gHard
        2 -> gNormal
        else -> gEasy
    }
    private val gEasy by lazy { line(2.2f, "M3.5 17a8.5 8.5 0 1 1 17 0", "M12 17L6.8 10.6", circle(12f, 17f, 1.6f)) }
    private val gNormal by lazy { line(2.2f, "M3.5 17a8.5 8.5 0 1 1 17 0", "M12 17L12 8.6", circle(12f, 17f, 1.6f)) }
    private val gHard by lazy { line(2.2f, "M3.5 17a8.5 8.5 0 1 1 17 0", "M12 17L17.2 10.6", circle(12f, 17f, 1.6f)) }

    // badges
    val star by lazy { line(1.9f, "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z") }
    val flame by lazy { line(1.9f, "M12 22c4 0 7-2.8 7-6.8 0-3.6-2.4-5.6-3.7-7.7-.6 1.9-1.6 3-2.8 3.4.4-3.3-.9-6.4-3.5-8.4.2 3.1-1.5 5.3-3.2 7.4C4.6 11.3 5 13.3 5 15.2 5 19.2 8 22 12 22z", "M12 22c-1.8 0-3-1.3-3-3 0-1.8 1.5-2.8 3-4.5 1.5 1.7 3 2.7 3 4.5 0 1.7-1.2 3-3 3z") }
    val bolt by lazy { line(1.9f, "M13 2L4 14h7l-1 8 9-12h-7z") }
    val calCheck by lazy { line(1.9f, rect(3f, 5f, 18f, 16f, 3f), "M8 3v4M16 3v4M3 10h18M8.5 15l2.3 2.3 4.7-4.6") }
    val crown by lazy { line(1.9f, "M3 8l4.5 4L12 5l4.5 7L21 8l-2 11H5z", "M5 22h14") }
    val moon by lazy { line(1.9f, "M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z") }
    val heart by lazy { line(1.9f, "M12 20.5s-8-4.7-8-10.6A4.4 4.4 0 0 1 12 7.3a4.4 4.4 0 0 1 8 2.6c0 5.9-8 10.6-8 10.6z") }
    val dumbBadge by lazy { line(1.9f, "M6.5 6.5v11M17.5 6.5v11M3.5 9v6M20.5 9v6M6.5 12h11") }
    val appleBadge by lazy { line(1.9f, APPLE1, "M12 7.6V4.6", "M12 5.2c.6-1.8 2.2-2.8 4-2.6-.3 1.8-1.9 2.9-4 2.6z") }
}
