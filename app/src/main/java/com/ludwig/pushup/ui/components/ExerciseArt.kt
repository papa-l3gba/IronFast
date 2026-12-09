package com.ludwig.pushup.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

/** Which picture to draw for an exercise. */
enum class ArtKind { Push, Bench, Dumbbell, Body }

/** Picture for an exercise: push-ups, bench press, any weighted one = dumbbell, else a body. */
fun artFor(id: String, weighted: Boolean): ArtKind = when {
    id == "push" -> ArtKind.Push
    id == "bench" -> ArtKind.Bench
    weighted -> ArtKind.Dumbbell
    else -> ArtKind.Body
}

/**
 * Bold sports-pictogram illustration (white figure, soft shadow) drawn on a 100 x 100 grid,
 * meant to sit on the exercise's colored gradient box.
 */
@Composable
fun ExerciseArt(kind: ArtKind, shade: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val k = size.minDimension / 100f
        fun p(x: Float, y: Float) = Offset(x * k, y * k)
        fun limb(w: Float, vararg pts: Float, color: Color = Color.White) {
            val path = Path().apply {
                moveTo(pts[0] * k, pts[1] * k)
                var i = 2
                while (i < pts.size) { lineTo(pts[i] * k, pts[i + 1] * k); i += 2 }
            }
            drawPath(path, color, style = Stroke(w * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        fun head(x: Float, y: Float, r: Float) = drawCircle(Color.White, r * k, p(x, y))
        fun shadow(x: Float, w: Float, y: Float) =
            drawOval(shade.copy(alpha = .45f), p(x, y), Size(w * k, 7f * k))
        fun box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
            drawRoundRect(c, p(x, y), Size(w * k, h * k), CornerRadius(r * k))

        when (kind) {
            ArtKind.Push -> {
                shadow(12f, 78f, 80f)
                box(8f, 79f, 84f, 3f, 1.5f, Color.White.copy(alpha = .9f))
                limb(10f, 14f, 73f, 64f, 52f)                 // body, straight plank
                limb(8f, 64f, 52f, 66f, 64f, 70f, 77f)        // arm
                head(77f, 44f, 8f)
            }
            ArtKind.Bench -> {
                val dark = Color(0xFF1E1E24)
                shadow(12f, 76f, 83f)
                box(18f, 60f, 56f, 7f, 3.5f, dark)            // bench
                limb(4f, 28f, 66f, 28f, 84f, color = dark)
                limb(4f, 66f, 66f, 66f, 84f, color = dark)
                limb(10f, 66f, 55f, 36f, 55f)                 // torso lying down
                limb(8f, 36f, 55f, 25f, 43f, 22f, 78f)        // leg, knee up
                limb(7f, 60f, 54f, 60f, 32f)                  // arm pushing up
                head(79f, 52f, 7.5f)
                // barbell seen from the side: plate with a hole
                drawCircle(Color.White, 15f * k, p(60f, 27f))
                drawCircle(shade.copy(alpha = .55f), 11f * k, p(60f, 27f))
                drawCircle(Color.White, 4f * k, p(60f, 27f))
            }
            ArtKind.Dumbbell -> {
                shadow(14f, 72f, 82f)
                rotate(-25f, p(50f, 50f)) {
                    box(22f, 46f, 56f, 8f, 4f, Color(0xFFD4D4DC))   // handle
                    box(20f, 32f, 10f, 36f, 3f, Color.White)       // big plates
                    box(70f, 32f, 10f, 36f, 3f, Color.White)
                    box(12f, 38f, 8f, 24f, 3f, Color(0xFFE9E9F2))  // small outer plates
                    box(80f, 38f, 8f, 24f, 3f, Color(0xFFE9E9F2))
                    box(22f, 35f, 3f, 30f, 1.5f, shade.copy(alpha = .18f)) // plate edges
                    box(75f, 35f, 3f, 30f, 1.5f, shade.copy(alpha = .18f))
                }
            }
            ArtKind.Body -> {
                shadow(22f, 56f, 83f)
                limb(11f, 50f, 33f, 50f, 56f)                 // torso
                limb(7f, 48f, 35f, 34f, 27f, 26f, 13f)        // arms up in a V
                limb(7f, 52f, 35f, 66f, 27f, 74f, 13f)
                limb(8f, 50f, 56f, 40f, 70f, 34f, 84f)        // legs apart
                limb(8f, 50f, 56f, 60f, 70f, 66f, 84f)
                head(50f, 21f, 8f)
            }
        }
    }
}

