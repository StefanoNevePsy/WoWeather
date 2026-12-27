package app.sereno.weather.design.scene

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * The weather as a Swiss poster.
 *
 * Each condition is one idea in flat geometry — a disc, a field of bars, a
 * zigzag — cropped hard by the edge of the sheet. Movement is mechanical: shapes
 * travel, stop dead, and travel again, on a beat.
 */
@Composable
internal fun PosterScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    val a = Sereno.atmosphere
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    Canvas(modifier) {
        val t = time.value
        val paper = a.skyMid
        drawRect(paper)
        // The composition occupies the top of the sheet and leaves with the page.
        val y = -scroll()
        val field = Rect(0f, y, size.width, y + minOf(size.height * 0.56f, size.width * 1.24f))
        if (field.bottom < 0f) return@Canvas
        // Dense patterns start under the header, on a hard line, so the place name stays readable.
        val safe = statusBar + 84f * density
        when (info.mood) {
            Mood.ClearDay -> sun(field, a.accent, a.ink, paper, t)
            Mood.PartlyDay -> partly(field, a.accent, a.ink, t)
            Mood.ClearNight, Mood.PartlyNight -> moon(field, a.accent, a.ink, paper, info, t)
            Mood.Overcast -> scales(field.copy(top = field.top + safe), a.ink, a.accent, paper, t)
            Mood.Fog -> bands(field.copy(top = field.top + safe), a.ink, a.accent, t)
            Mood.Rain -> bars(field.copy(top = field.top + safe), a.ink, a.accent, info, t)
            Mood.Thunder -> zigzag(field.copy(top = field.top + safe), a.ink, a.accent, t)
            Mood.Snow -> asterisks(field.copy(top = field.top + safe * 0.8f), a.ink, a.accent, t)
        }
    }
}

/** Moves in whole steps with a sharp ease between them. */
private fun beat(t: Float, period: Float): Float {
    val n = floor(t / period)
    val p = fract(t / period) / 0.28f
    if (p >= 1f) return n + 1f
    val e = if (p < 0.5f) 8f * p * p * p * p else 1f - 8f * (1f - p) * (1f - p) * (1f - p) * (1f - p)
    return n + e
}

private fun DrawScope.sun(f: Rect, accent: Color, ink: Color, paper: Color, t: Float) {
    val c = Offset(f.right - f.width * 0.2f, f.top + f.height * 0.42f)
    val r = f.width * 0.54f
    // Concentric rules march outwards from behind the disc.
    for (i in 0 until 5) {
        val p = fract(t * 0.09f + i / 5f)
        drawCircle(ink, r + p * f.width * 0.75f, c, style = Stroke(f.width * 0.022f * (1f - p)))
    }
    drawCircle(accent, r * (1f + 0.012f * sin(t * 1.6f)), c)
    val turn = beat(t, 2.6f) * 30f
    rotate(turn, c) { clipRect(c.x - r, c.y, c.x + r, c.y + r * 0.055f) { drawCircle(paper, r, c) } }
}

private fun DrawScope.partly(f: Rect, accent: Color, ink: Color, t: Float) {
    val r = f.width * 0.33f
    val slide = sin(beat(t, 3f) * PI.toFloat() / 2)
    val c = Offset(f.left + f.width * 0.66f, f.top + f.height * 0.36f)
    drawCircle(accent, r, c)
    val y = f.top + f.height * 0.60f
    val cx = f.left + f.width * (0.5f + 0.13f * slide)
    drawArc(ink, 180f, 180f, true, Offset(cx - r * 1.12f, y - r * 1.12f), Size(r * 2.24f, r * 2.24f))
    drawArc(ink, 180f, 180f, true, Offset(cx + r * 0.62f, y - r * 0.62f), Size(r * 1.24f, r * 1.24f))
}

private fun DrawScope.moon(f: Rect, accent: Color, ink: Color, paper: Color, info: SceneInfo, t: Float) {
    val step = f.width / 9f
    for (i in 0 until 9) for (k in 0 until 8) {
        val n = i * 8 + k
        val on = hash(n + (beat(t, 1.4f) + 0.5f).toInt() * 3, 131) > 0.52f
        drawCircle(ink, if (on) step * 0.055f else step * 0.022f, Offset(f.left + (i + 0.5f) * step, f.top + (k + 0.8f) * step))
    }
    val r = f.width * 0.4f
    val c = Offset(f.right - f.width * 0.3f, f.top + f.height * 0.42f)
    val phase = info.moonPhase
    val shift = (if (phase < 0.5f) -1 else 1) * 2f * r * (1f - kotlin.math.abs(phase - 0.5f) * 2f).coerceIn(0.34f, 1f)
    val disc = Path().apply { addOval(Rect(c, r)) }
    val bite = Path().apply { addOval(Rect(Offset(c.x + shift, c.y), r)) }
    drawPath(disc, paper)
    drawPath(Path.combine(PathOperation.Difference, disc, bite), accent)
    if (info.mood == Mood.PartlyNight) {
        val y = f.top + f.height * 0.66f
        drawArc(ink, 180f, 180f, true, Offset(f.left + f.width * 0.2f + 14f * density * sin(t * 0.6f), y - r * 0.8f), Size(r * 1.6f, r * 1.6f))
    }
}

/** Rows of half-discs, alternate rows sliding against each other. */
private fun DrawScope.scales(f: Rect, ink: Color, accent: Color, paper: Color, t: Float) {
    val n = 4
    val w = f.width / n
    clipRect(f.left, f.top, f.right, f.top + f.height * 0.72f) {
        for (row in 0 until 7) {
            val move = (if (row % 2 == 0) 1 else -1) * beat(t, 2.2f) * w * 0.5f
            val y = f.top + row * w * 0.52f + w * 0.1f
            for (i in -2..n + 2) {
                val x = f.left + ((i * w + move) % ((n + 4) * w) + (n + 4) * w) % ((n + 4) * w) - 2 * w
                drawArc(paper, 180f, 180f, true, Offset(x, y), Size(w, w))
                drawArc(if (row == 3 && i == 1) accent else ink, 180f, 180f, true, Offset(x + w * 0.06f, y + w * 0.06f), Size(w * 0.88f, w * 0.88f))
            }
        }
    }
}

private fun DrawScope.bands(f: Rect, ink: Color, accent: Color, t: Float) {
    var y = f.top + f.height * 0.1f
    for (i in 0 until 11) {
        val h = f.height * 0.052f * (1f - i * 0.082f)
        val w = f.width * (0.5f + 0.4f * hash(i, 141))
        val travel = f.width * 1.6f
        val x = f.left + fract(hash(i, 142) + beat(t + i * 0.23f, 2.8f) * 0.21f * if (i % 2 == 0) 1 else -1) * travel - w * 0.8f
        drawRect(if (i == 4) accent else ink, Offset(x, y), Size(w, h))
        drawRect(if (i == 4) accent else ink, Offset(x - travel * 0.9f, y), Size(w, h))
        y += f.height * 0.062f
    }
}

private fun DrawScope.bars(f: Rect, ink: Color, accent: Color, info: SceneInfo, t: Float) {
    clipRect(f.left, f.top, f.right, f.top + f.height * 0.66f) {
        rotate(-28f, f.center) {
            val columns = 9
            val w = f.width * 1.5f / columns
            for (i in 0 until columns) {
                val speed = 0.3f + 0.35f * hash(i, 151)
                for (k in 0 until 3) {
                    val h = f.height * (0.18f + 0.34f * hash(i * 3 + k, 152))
                    val travel = f.height * 1.8f
                    val y = f.top - f.height * 0.5f + fract(hash(i * 3 + k, 153) + t * speed * (0.5f + info.intensity * 0.6f)) * travel
                    val hot = i * 3 + k == 13
                    drawRect(if (hot) accent else ink, Offset(f.left - f.width * 0.25f + i * w, y), Size(w * (0.22f + 0.3f * hash(i, 154)), h))
                }
            }
        }
    }
}

private fun DrawScope.zigzag(f: Rect, ink: Color, accent: Color, t: Float) = clipRect(f.left, f.top, f.right, f.top + f.height * 0.72f) {
    val beatNow = beat(t, 1.7f)
    val strike = fract(t / 1.7f) < 0.09f
    val jolt = if (strike) 7f * density else 0f
    for (n in 0 until 3) {
        val p = Path()
        val x0 = f.left + f.width * (0.1f + 0.3f * n) + jolt * (n - 1)
        val seg = f.height * 0.17f
        p.moveTo(x0 + f.width * 0.25f, f.top - seg)
        for (i in 0 until 6) p.lineTo(x0 + f.width * (if (i % 2 == 0) 0.02f else 0.3f), f.top + i * seg)
        val front = (beatNow.toInt() % 3) == n
        drawPath(p, if (front) accent else ink, style = Stroke(f.width * if (front) 0.105f else 0.062f, cap = StrokeCap.Butt, join = StrokeJoin.Miter, miter = 12f))
    }
}

private fun DrawScope.asterisks(f: Rect, ink: Color, accent: Color, t: Float) {
    val big = Offset(f.right - f.width * 0.27f, f.top + f.height * 0.38f)
    star(big, f.width * 0.42f, f.width * 0.088f, beat(t, 2.4f) * 30f, ink)
    star(Offset(f.left + f.width * 0.2f, f.top + f.height * 0.25f), f.width * 0.13f, f.width * 0.033f, -beat(t + 0.6f, 2.4f) * 30f, accent)
    star(Offset(f.left + f.width * 0.27f, f.top + f.height * 0.56f), f.width * 0.075f, f.width * 0.02f, beat(t + 1.2f, 2.4f) * 30f, ink)
    for (i in 0 until 14) {
        val y = f.top + fract(hash(i, 161) + beat(t + i * 0.09f, 1.2f) * 0.05f) * f.height * 0.8f
        if (y > f.top) drawCircle(ink, f.width * 0.011f, Offset(f.left + f.width * hash(i, 162), y))
    }
}

private fun DrawScope.star(c: Offset, r: Float, w: Float, angle: Float, colour: Color) {
    for (i in 0 until 3) {
        val a = (angle + i * 60f) * PI.toFloat() / 180f
        val d = Offset(cos(a) * r, sin(a) * r)
        drawLine(colour, c - d, c + d, w, StrokeCap.Butt)
    }
}
