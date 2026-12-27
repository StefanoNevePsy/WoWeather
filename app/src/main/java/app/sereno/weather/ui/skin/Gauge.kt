package app.sereno.weather.ui.skin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.wander
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a dial measures and how its face is engraved. */
data class Face(
    val min: Float,
    val max: Float,
    /** Between numbered marks. */
    val major: Float,
    /** Divisions between two numbered marks. */
    val minor: Int,
    val label: (Float) -> String = { it.toInt().toString() },
    val start: Float = 135f,
    val sweep: Float = 270f,
    /** Coloured arcs on the rim: from, to, colour. */
    val zones: List<Triple<Float, Float, Color>> = emptyList(),
    val caption: String = "",
    val unit: String = "",
)

/**
 * A round instrument.
 *
 * The needle is thrown from rest when the dial first appears, overshoots and
 * settles, then never holds perfectly still: real needles tremble, and that is
 * most of what makes a drawn one look alive.
 */
@Composable
fun Gauge(
    value: Double?,
    face: Face,
    modifier: Modifier = Modifier,
    /** Small markers on the rim, e.g. the day's minimum and maximum. */
    bugs: List<Pair<Float, Color>> = emptyList(),
    large: Boolean = false,
    tremble: Float = 0.25f,
    centre: (DrawScope.(Offset, Float) -> Unit)? = null,
) {
    val a = Sereno.atmosphere
    val type = Sereno.type
    val measurer = rememberTextMeasurer(24)
    val motion = Sereno.motion
    val time = LocalAmbient.current
    val seen = LocalReveal.current
    val target = value?.toFloat()?.coerceIn(face.min, face.max) ?: face.min
    val needle by animateFloatAsState(if (seen.value > 0.25f) target else face.min, motion.settle(), label = "needle")

    Canvas(modifier.aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f
        bezel(c, r, a)
        val inner = r * 0.865f
        fun angle(v: Float) = face.start + (v - face.min) / (face.max - face.min) * face.sweep
        fun at(degrees: Float, radius: Float): Offset {
            val rad = degrees * PI.toFloat() / 180f
            return Offset(c.x + cos(rad) * radius, c.y + sin(rad) * radius)
        }
        face.zones.forEach { (from, to, colour) ->
            val z = inner * 0.945f
            drawArc(colour, angle(from), angle(to) - angle(from), false, Offset(c.x - z, c.y - z), Size(z * 2, z * 2), style = Stroke(inner * 0.045f, cap = StrokeCap.Butt))
        }
        val steps = ((face.max - face.min) / face.major * face.minor).toInt()
        val numbers = (if (large) type.data else type.tick).copy(color = a.panelInk, fontSize = if (large) 15.sp else 8.5.sp)
        for (i in 0..steps) {
            val v = face.min + i * face.major / face.minor
            val big = i % face.minor == 0
            drawLine(
                a.panelInk, at(angle(v), inner * if (big) 0.80f else 0.87f), at(angle(v), inner * 0.965f),
                inner * if (big) 0.02f else 0.009f, alpha = if (big) 1f else 0.65f,
            )
            if (big && !(face.sweep >= 359f && i == steps)) label(measurer, face.label(v), numbers, at(angle(v), inner * 0.655f))
        }
        val caption = type.label.copy(color = a.panelInk.copy(alpha = 0.72f), fontSize = if (large) 10.sp else 7.sp)
        if (large) label(measurer, face.caption.uppercase(), caption, Offset(c.x, c.y - inner * 0.30f))
        if (face.unit.isNotEmpty() && !large) label(measurer, face.unit, caption, Offset(c.x, c.y + inner * 0.42f))
        centre?.invoke(this, c, inner)

        bugs.forEach { (v, colour) ->
            val p = at(angle(v.coerceIn(face.min, face.max)), inner * 1.0f)
            rotate(angle(v.coerceIn(face.min, face.max)) - 90f, p) {
                drawPath(Path().apply { val s = inner * 0.07f; moveTo(p.x, p.y - s * 1.3f); lineTo(p.x - s, p.y + s * 0.4f); lineTo(p.x + s, p.y + s * 0.4f); close() }, colour)
            }
        }
        if (value != null) {
            val shake = if (motion.ambientEnabled) wander(time.value * 2.4f, face.max) * tremble else 0f
            needle(c, inner, angle(needle) + shake, a)
        }
        glass(c, inner, a)
    }
}

internal fun DrawScope.label(m: TextMeasurer, text: String, style: TextStyle, at: Offset) {
    if (text.isEmpty()) return
    val l = m.measure(text, style, maxLines = 1, softWrap = false)
    drawText(l, topLeft = Offset(at.x - l.size.width / 2f, at.y - l.size.height / 2f))
}

internal fun DrawScope.bezel(c: Offset, r: Float, a: Atmosphere) {
    drawCircle(Color.Black, r * 0.985f, c + Offset(0f, r * 0.03f), alpha = if (a.dark) 0.6f else 0.2f)
    val metal = if (a.dark) listOf(Color(0xFF5B6064), Color(0xFF1E2123), Color(0xFF3A3E41)) else listOf(Color(0xFFFFFFFF), Color(0xFFB4AFA3), Color(0xFFE9E5DB))
    drawCircle(Brush.linearGradient(metal, c - Offset(r, r), c + Offset(r, r)), r * 0.985f, c)
    drawCircle(Brush.linearGradient(metal.reversed(), c - Offset(r, r), c + Offset(r, r)), r * 0.915f, c)
    val inner = r * 0.875f
    drawCircle(Brush.radialGradient(listOf(a.panel, a.panel, if (a.dark) Color(0xFF050506) else Color(0xFFEDE9DE)), c, inner), inner, c)
    // The rim's shadow falling onto the face.
    drawCircle(Color.Black, inner, c, style = Stroke(r * 0.03f), alpha = if (a.dark) 0.55f else 0.13f)
}

private fun DrawScope.needle(c: Offset, r: Float, degrees: Float, a: Atmosphere) {
    val shape = Path().apply {
        moveTo(c.x + r * 0.86f, c.y)
        lineTo(c.x + r * 0.06f, c.y - r * 0.038f)
        lineTo(c.x - r * 0.24f, c.y - r * 0.052f)
        lineTo(c.x - r * 0.24f, c.y + r * 0.052f)
        lineTo(c.x + r * 0.06f, c.y + r * 0.038f)
        close()
    }
    // The shadow falls downwards whichever way the needle points.
    translate(r * 0.012f, r * 0.045f) { rotate(degrees, c) { drawPath(shape, Color.Black, alpha = 0.32f) } }
    rotate(degrees, c) { drawPath(shape, a.accent) }
    drawCircle(if (a.dark) Color(0xFF2B2E31) else Color(0xFF2A2927), r * 0.105f, c)
    drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), c - Offset(r * 0.1f, r * 0.1f), c), r * 0.095f, c)
}

internal fun DrawScope.glass(c: Offset, r: Float, a: Atmosphere) {
    val p = Path().apply {
        addArc(Rect(c, r * 0.97f), 200f, 125f)
        quadraticTo(c.x + r * 0.15f, c.y - r * 0.25f, c.x - r * 0.91f, c.y - r * 0.33f)
        close()
    }
    drawPath(p, Brush.linearGradient(listOf(Color.White.copy(alpha = if (a.dark) 0.085f else 0.5f), Color.Transparent), c - Offset(r * 0.6f, r), c + Offset(0f, r * 0.1f)))
}
