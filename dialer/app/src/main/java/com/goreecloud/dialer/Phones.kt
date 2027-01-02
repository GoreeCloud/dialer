package com.goreecloud.dialer

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos

/**
 * Android before 9 draws a path at the size it is written in and then enlarges the result, which blurs its edge.
 * So the path is handed over [times] as large and made small again. Newer versions draw the same picture either way.
 */
private fun DrawScope.sharp(path: Path, color: Color, times: Float, line: Stroke? = null, alpha: Float = 1f) {
    val large = Path().apply { addPath(path); transform(Matrix().apply { scale(times, times) }) }
    withTransform({ scale(1 / times, 1 / times, Offset.Zero) }) {
        drawPath(large, color, alpha, if (line == null) Fill else Stroke(line.width * times, cap = line.cap, join = line.join))
    }
}

/** The two phones of the app icon, drawn so that they can move. One unit is a 128th of the icon. */
internal object Phones {
    val Teal = Color(0xFF00697A)
    val White = Color(0xFFF2FBFB)
    val Screen = Color(0xFF064D58)
    val Amber = Color(0xFFFFB938)
    val Green = Color(0xFF35C97A)
    val Red = Color(0xFFEE5448)
    private val Lens = Color(0xFFB97100)
    private val Glass = Color(0xFFFFE3AE)
    private val handset: Path by lazy {
        PathParser().parsePathString("M20 56C20 36 40 25 64 25s44 11 44 31v5a7 7 0 0 1-7 7H86a7 7 0 0 1-7-7v-7c-4-2-9.5-3-15-3s-11 1-15 3v7a7 7 0 0 1-7 7H27a7 7 0 0 1-7-7z").toPath()
    }

    private fun DrawScope.box(color: Color, width: Float, height: Float, round: Float, x: Float = 0f, y: Float = 0f) =
        drawRoundRect(color, Offset(x - width / 2, y - height / 2), Size(width, height), CornerRadius(round))

    private fun DrawScope.at(middle: Offset, turn: Float, scale: Float, draw: DrawScope.() -> Unit) = withTransform({
        translate(middle.x, middle.y); rotate(turn, Offset.Zero); scale(scale, scale, Offset.Zero)
    }, draw)

    /** The one seen from behind, with its two cameras. */
    fun DrawScope.back(middle: Offset, turn: Float, scale: Float) = at(middle, turn, scale) {
        box(Amber, 56f, 98f, 16f)
        box(Lens, 27f, 27f, 9.5f, -8.5f, -29.5f)
        drawCircle(Glass, 4.8f, Offset(-14f, -35f)); drawCircle(Glass, 4.8f, Offset(-3f, -24f))
    }

    /** The one seen from the front. [gap] keeps it apart from what lies behind it, [camera] is the small bar at its top. */
    fun DrawScope.front(middle: Offset, turn: Float, scale: Float, gap: Color? = null, camera: Color = White, face: DrawScope.() -> Unit) = at(middle, turn, scale) {
        if (gap != null) box(gap, 68f, 110f, 20f)
        box(White, 60f, 102f, 17f)
        box(Screen, 51f, 93f, 13f)
        face()
        box(camera, 17f, 5.5f, 2.75f, 0f, -39.3f)
    }

    fun DrawScope.callButton(y: Float, scale: Float = 1f) {
        drawCircle(Green, 20f * scale, Offset(0f, y))
        withTransform({ translate(0f, y); rotate(-135f, Offset.Zero); scale(.29f * scale, .29f * scale, Offset.Zero); translate(-64f, -46f) }) { sharp(handset, Color.White, 3f) }
    }

    fun DrawScope.tick(y: Float) {
        drawCircle(Green, 20f, Offset(0f, y))
        sharp(Path().apply { moveTo(-8.6f, y + .6f); lineTo(-2.9f, y + 6.6f); lineTo(8.9f, y - 6f) }, Color.White, 10f,
            Stroke(4.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    /** Somebody calls: a figure, Decline and Answer. */
    fun DrawScope.ringing() {
        box(Amber, 51f, 93f, 13f)
        drawCircle(Screen, 13.7f, Offset(0f, -12f))
        sharp(Path().apply {
            moveTo(-25.5f, 25f); cubicTo(-25.5f, 12.5f, -14f, 5.7f, 0f, 5.7f); cubicTo(14f, 5.7f, 25.5f, 12.5f, 25.5f, 25f); lineTo(25.5f, 33.5f)
            arcTo(androidx.compose.ui.geometry.Rect(-.5f, 20.5f, 25.5f, 46.5f), 0f, 90f, false); lineTo(-12.5f, 46.5f)
            arcTo(androidx.compose.ui.geometry.Rect(-25.5f, 20.5f, .5f, 46.5f), 90f, 90f, false); close()
        }, Screen, 10f)
        drawCircle(Red, 8.8f, Offset(-12.3f, 32f)); drawCircle(Green, 8.8f, Offset(12.3f, 32f))
    }
}

/** Runs from 0 to 1 again and again. Stands still at [rest] when the person asked their phone for less movement. */
@Composable
internal fun loop(millis: Int, rest: Float = 0f): State<Float> {
    if (!remember { ValueAnimator.areAnimatorsEnabled() }) return remember { mutableStateOf(rest) }
    return rememberInfiniteTransition(label = "Dialer").animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart), label = "loop")
}

private fun wave(at: Float) = ((1 - cos(at * 2 * PI)) / 2).toFloat()
private val travel = CubicBezierEasing(.4f, 0f, .3f, 1f)

/** While the call connects: three dots travel from the front phone to the other one. Drawn for Dialer, approved December 27, 2026. */
@Composable
internal fun ConnectingPhones(modifier: Modifier = Modifier, dots: Boolean = true) {
    val run = loop(1800)
    Canvas(modifier) {
        val now = run.value
        val unit = minOf(size.width / 188f, size.height / 136f)
        withTransform({ translate((size.width - 188f * unit) / 2, (size.height - 136f * unit) / 2); scale(unit, unit, Offset.Zero); translate(30f, 4f) }) {
            with(Phones) {
                val lean = wave(now)
                withTransform({ rotate(-2.5f * lean, Offset(22f, 110f)) }) { back(Offset(10f, 63f), -14f, 1f) }
                withTransform({ rotate(2.5f * lean, Offset(108f, 118f)) }) { front(Offset(108f, 72f), 10f, 1f) { callButton(4f, 1f + .08f * wave((now / .6f).coerceAtMost(1f))) } }
            }
            if (dots) for (index in 0..2) {
                // Shifted, so that the three are on their way in the very first picture too.
                val at = (now + .3f + index * .2f) % 1f
                val go = travel.transform(at)
                drawCircle(Color.White, 4.2f, Offset(82f - 118f * go, 58f - 34f * go), alpha = minOf(at / .15f, (1 - at) / .15f, 1f))
            }
        }
    }
}

/** Nobody has called yet: the phone dozes. Drawn for Dialer, approved December 27, 2026. */
@Composable
internal fun SleepingPhone(modifier: Modifier = Modifier) {
    val paint = LocalPaint.current
    val run = loop(3200)
    Canvas(modifier) {
        val now = run.value
        val unit = size.minDimension / 128f
        withTransform({ scale(unit, unit, Offset.Zero) }) {
            drawRoundRect(paint.chosen, size = Size(128f, 128f), cornerRadius = CornerRadius(42f))
            val breath = wave(now)
            withTransform({ translate(0f, 3f * breath); rotate(-8f + 3f * breath, Offset(64f, 110f)) }) {
                drawRoundRect(paint.onChosen, Offset(38f, 20f), Size(52f, 92f), CornerRadius(15f))
                drawRoundRect(paint.back, Offset(43f, 25f), Size(42f, 82f), CornerRadius(11f))
                drawRoundRect(paint.onChosen, Offset(57f, 29.5f), Size(14f, 4.5f), CornerRadius(2.25f))
                val line = Stroke(3.5f, cap = StrokeCap.Round)
                for (x in listOf(50f, 69f)) sharp(Path().apply { moveTo(x, 64f); relativeQuadraticTo(4.5f, 4.5f, 9f, 0f) }, paint.onChosen, 4f, line)
                sharp(Path().apply { moveTo(59f, 79f); relativeQuadraticTo(5f, 3.5f, 10f, 0f) }, paint.onChosen, 4f, line)
            }
            for ((x, y, late) in listOf(Triple(95f, 32f, .35f), Triple(100f, 27f, 0f))) {
                val at = (now + late) % 1f
                val large = (.6f + .5f * at) * if (late > 0) 1f else .8f
                withTransform({ translate(x + 14f * at, y + 8f - 34f * at); scale(large, large, Offset.Zero) }) {
                    sharp(Path().apply { moveTo(-4f, -4.5f); lineTo(4f, -4.5f); lineTo(-4f, 4.5f); lineTo(4f, 4.5f) }, paint.onChosen, 4f,
                        Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round), minOf(at / .35f, (1 - at) / .65f, 1f))
                }
            }
        }
    }
}
