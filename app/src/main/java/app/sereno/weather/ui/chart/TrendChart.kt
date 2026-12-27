package app.sereno.weather.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.LocalChartAxes
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.Sereno
import app.sereno.weather.domain.model.BlendedDay
import app.sereno.weather.domain.model.EnsembleDay
import app.sereno.weather.ui.Formatter

/**
 * The fortnight, with its real uncertainty.
 *
 * The shaded fans are not a visual effect: they run from the 10th to the 90th
 * percentile of the 51-member ECMWF ensemble, so they are narrow while the
 * atmosphere is predictable and open up where it stops being.
 */
@Composable
fun TrendChart(
    days: List<BlendedDay>,
    ensemble: List<EnsembleDay>,
    formatter: Formatter,
    modifier: Modifier = Modifier,
    description: String = "",
    onSelect: (BlendedDay) -> Unit = {},
) {
    if (days.size < 2) return
    val a = Sereno.atmosphere
    val data = Sereno.data
    val type = Sereno.type
    val measurer = rememberTextMeasurer(48)
    val reveal = LocalReveal.current
    val axis = LocalChartAxes.current
    val fans = remember(days, ensemble) { days.map { d -> ensemble.firstOrNull { kotlin.math.abs(it.epochSeconds - d.epochSeconds) < 43_200 } } }
    val range = remember(days, ensemble) {
        Curves.niceRange(
            days.mapNotNull { it.temperatureMax } + days.mapNotNull { it.temperatureMin } + fans.filterNotNull().flatMap { listOf(it.maxP90, it.minP10) },
            step = 5.0, padding = 0.5,
        )
    }
    val tick = type.tick.copy(color = a.ink.copy(alpha = if (a.style == DesignStyle.Poster) 1f else 0.72f))

    Canvas(
        modifier
            .fillMaxWidth()
            .height(218.dp)
            .semantics { contentDescription = description }
            .pointerInput(days, axis) {
                detectTapGestures {
                    val left = if (axis) 34.dp.toPx() else 0f
                    days.getOrNull(((it.x - left) / ((size.width - left) / days.size)).toInt())?.let(onSelect)
                }
            },
    ) {
        val p = reveal.value.coerceIn(0f, 1f)
        val left = if (axis) 34.dp.toPx() else 0f
        val step = (size.width - left) / days.size
        fun x(i: Int) = left + step * (i + 0.5f)
        val top = 12.dp.toPx()
        val floor = size.height - 28.dp.toPx()
        fun y(v: Double) = Curves.project(v, range.start, range.endInclusive, top, floor)
        fun text(s: String, style: TextStyle, cx: Float, ty: Float, end: Boolean = false) {
            val l = measurer.measure(s, style, maxLines = 1, softWrap = false)
            drawText(l, topLeft = Offset(if (end) cx - l.size.width else cx - l.size.width / 2f, ty))
        }
        val levels = generateSequence(range.start) { it + if (range.endInclusive - range.start > 22) 10.0 else 5.0 }.takeWhile { it <= range.endInclusive + 0.01 }.toList()
        grid(levels.map(::y), left, size.width, a, bottom = floor)
        if (axis) levels.forEach { text(formatter.temperature(it), tick, left - 7.dp.toPx(), y(it) - 6.dp.toPx(), end = true) }

        val warm = if (a.style == DesignStyle.Poster) a.accent else data.warm
        val cool = if (a.style == DesignStyle.Poster) a.ink else data.cool
        // The fan opens from its median as the section arrives.
        fun fan(high: (EnsembleDay) -> Double, low: (EnsembleDay) -> Double, centre: (EnsembleDay) -> Double, colour: Color) {
            val known = fans.mapIndexedNotNull { i, f -> f?.let { i to it } }
            if (known.size < 2) return
            val upper = known.map { (i, f) -> Offset(x(i), y(centre(f) + (high(f) - centre(f)) * p)) }
            val lower = known.map { (i, f) -> Offset(x(i), y(centre(f) + (low(f) - centre(f)) * p)) }
            drawPath(Curves.band(upper, lower), colour, alpha = if (a.style == DesignStyle.Poster) 0.28f else 0.2f)
        }
        fan({ it.minP90 }, { it.minP10 }, { it.minP50 }, cool)
        fan({ it.maxP90 }, { it.maxP10 }, { it.maxP50 }, warm)

        fun line(value: (BlendedDay) -> Double?, colour: Color, dashed: Boolean) {
            val points = days.mapIndexedNotNull { i, d -> value(d)?.let { Offset(x(i), y(it)) } }
            if (points.size < 2) return
            val width = when (a.style) { DesignStyle.Poster -> 5f; DesignStyle.Papercut -> 5f; DesignStyle.Dials -> 2f; else -> 3f } * density
            val path = partial(route(points, a.style), p)
            val stroke = Stroke(
                width, cap = if (a.style == DesignStyle.Poster) StrokeCap.Butt else StrokeCap.Round, join = StrokeJoin.Round,
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(width * 2.2f, width * 1.9f)) else null,
            )
            drawPath(path, colour, style = stroke)
            points.forEachIndexed { i, at ->
                if (i.toFloat() / points.size > p) return@forEachIndexed
                drawCircle(a.panel, width * 1.15f, at)
                drawCircle(colour, width * 0.72f, at)
            }
        }
        line({ it.temperatureMin }, cool, dashed = true)
        line({ it.temperatureMax }, warm, dashed = false)

        days.forEachIndexed { i, d ->
            if (days.size > 10 && i % 2 != 0) return@forEachIndexed
            text(formatter.weekdayShort(d.epochSeconds), tick, x(i), floor + 11.dp.toPx())
        }
    }
}
