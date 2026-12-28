package app.sereno.weather.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.GlyphParts
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalChartAxes
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.drawGlyph
import app.sereno.weather.design.fract
import app.sereno.weather.design.glyphInk
import app.sereno.weather.domain.model.BlendedHour
import app.sereno.weather.ui.Formatter

/**
 * Temperature, rain and sky for the hours ahead, in one frame.
 *
 * Dragging anywhere scrubs through it; the reading appears in the section above,
 * not in a bubble over the very thing being read.
 */
@Composable
fun HourlyChart(
    hours: List<BlendedHour>,
    nowEpoch: Long,
    formatter: Formatter,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    description: String = "",
) {
    if (hours.size < 2) return
    val a = Sereno.atmosphere
    val data = Sereno.data
    val type = Sereno.type
    val moving = Sereno.motion.ambientEnabled
    val measurer = rememberTextMeasurer(64)
    val time = LocalAmbient.current
    val reveal = LocalReveal.current
    val axis = LocalChartAxes.current
    val haptics = LocalHapticFeedback.current
    val pick = rememberUpdatedState(onSelect)
    val current = rememberUpdatedState(selected)

    val temperatures = remember(hours) { hours.mapNotNull { it.temperature } }
    if (temperatures.size < 2) return
    val range = remember(hours) { Curves.niceRange(temperatures, step = 2.0, padding = 0.8) }
    val ceiling = remember(hours) { Curves.niceCeiling(maxOf(2.0, hours.maxOf { it.precipitation ?: 0.0 })) }
    val dry = remember(hours) { hours.none { it.isWet } }
    val every = if (hours.size > 30) 6 else 3
    val slots = remember(hours, every) { hours.indices.filter { it % every == every / 2 }.map { it to GlyphParts.forCode(hours[it].weatherCode, hours[it].isDay) } }
    val ink = glyphInk()
    val tick = type.tick.copy(color = a.ink.copy(alpha = if (a.style == DesignStyle.Poster) 1f else 0.72f))

    // Only the symbols move on their own. Everything else is kept as one picture
    // and drawn again when it changes, not thirty times a second.
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().height(if (dry) 206.dp else 262.dp)) {
    Canvas(Modifier.matchParentSize()) {
        val left = if (axis) GUTTER.toPx() else 0f
        val step = (size.width - left) / hours.size
        val glyph = 23.dp.toPx()
        val t = if (moving) time.value else 40f
        slots.forEach { (i, parts) ->
            translate(left + step * (i + 0.5f) - glyph / 2, 8.dp.toPx()) { drawGlyph(parts, glyph, t + i, reveal.value.coerceIn(0f, 1f), ink, moving) }
        }
    }
    Canvas(
        Modifier
            .matchParentSize()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .semantics { contentDescription = description }
            .pointerInput(hours, axis) {
                fun index(x: Float): Int {
                    val left = if (axis) GUTTER.toPx() else 0f
                    return ((x - left) / ((size.width - left) / hours.size)).toInt().coerceIn(0, hours.lastIndex)
                }
                fun choose(x: Float) {
                    val i = index(x)
                    if (i != current.value) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick.value(i) }
                }
                detectHorizontalDragGestures(
                    onDragStart = { choose(it.x) }, onDragEnd = { pick.value(null) }, onDragCancel = { pick.value(null) },
                ) { change, _ -> change.consume(); choose(change.position.x) }
            }
            .pointerInput(hours, axis) {
                detectTapGestures {
                    val left = if (axis) GUTTER.toPx() else 0f
                    val i = ((it.x - left) / ((size.width - left) / hours.size)).toInt().coerceIn(0, hours.lastIndex)
                    pick.value(if (i == current.value) null else i)
                }
            },
    ) {
        val p = reveal.value.coerceIn(0f, 1f)
        val left = if (axis) GUTTER.toPx() else 0f
        val step = (size.width - left) / hours.size
        fun x(i: Int) = left + step * (i + 0.5f)
        val top = 50.dp.toPx()
        val floor = (if (dry) 170 else 158).dp.toPx()
        val rainTop = 178.dp.toPx()
        val base = if (dry) floor else 226.dp.toPx()

        fun text(s: String, style: TextStyle, cx: Float, y: Float, end: Boolean = false) {
            val l = measurer.measure(s, style, maxLines = 1, softWrap = false)
            val at = if (end) cx - l.size.width else (cx - l.size.width / 2f).coerceIn(left, size.width - l.size.width)
            drawText(l, topLeft = Offset(at, y))
        }

        // Night, as one block per run of dark hours.
        var from = -1
        hours.forEachIndexed { i, h ->
            if (!h.isDay && from < 0) from = i
            if (from >= 0 && (h.isDay || i == hours.lastIndex)) {
                val end = if (h.isDay) i else i + 1
                if (a.style != DesignStyle.Phosphor && a.style != DesignStyle.Poster) {
                    drawRoundRect(a.ink, Offset(left + from * step, 0f), Size((end - from) * step, base), alpha = 0.055f, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f * density))
                }
                from = -1
            }
        }

        val mid = (range.start + range.endInclusive) / 2
        fun y(v: Double) = Curves.project(v, range.start, range.endInclusive, top, floor)
        grid(listOf(y(range.endInclusive), y(mid), y(range.start)), left, size.width, a, bottom = floor)
        if (axis) listOf(range.endInclusive, mid, range.start).forEach { text(formatter.temperature(it), tick, left - 7.dp.toPx(), y(it) - 6.dp.toPx(), end = true) }

        val points = hours.mapIndexedNotNull { i, h -> h.temperature?.let { Offset(x(i), y(it)) } }
        trace(points, floor, p, a, temperatures.map { data.forTemperature(it) }, data.forTemperature(temperatures.average()))

        if (!dry) {
            grid(listOf(rainTop), left, size.width, a, bottom = base)
            drawLine(a.ink, Offset(left, base), Offset(size.width, base), (if (a.style == DesignStyle.Poster) 2f else 1f) * density, alpha = if (a.style == DesignStyle.Poster) 1f else 0.3f)
            if (axis) {
                text(formatter.precipitation(ceiling, withUnit = false), tick, left - 7.dp.toPx(), rainTop - 6.dp.toPx(), end = true)
                text("mm".takeIf { formatter.settings.precipUnit.symbol == "mm" } ?: formatter.settings.precipUnit.symbol, tick, left - 7.dp.toPx(), base - 13.dp.toPx(), end = true)
            }
            // Likelihood behind, amount in front.
            if (a.style != DesignStyle.Phosphor) {
                val chance = hours.mapIndexed { i, h -> Offset(x(i), Curves.project((h.precipitationProbability ?: 0.0) * p, 0.0, 100.0, rainTop, base)) }
                drawPath(closed(route(chance, a.style), chance, base), if (a.style == DesignStyle.Poster) a.ink else data.probability, alpha = 0.16f)
            }
            hours.forEachIndexed { i, h ->
                val mm = h.precipitation ?: 0.0
                if (mm < BlendedHour.WET_THRESHOLD_MM) return@forEachIndexed
                // Bars stand up one after another, left to right.
                val own = ((p * 1.7f - i.toFloat() / hours.size * 0.7f)).coerceIn(0f, 1f)
                val colour = if ((h.snowfall ?: 0.0) > 0.05) data.cold else data.precip
                column(x(i), (step * 0.56f).coerceAtMost(13.dp.toPx()), Curves.project(mm, 0.0, ceiling, rainTop, base), base, colour, a, own)
            }
        }

        hours.forEachIndexed { i, h ->
            if (i % every != 0) return@forEachIndexed
            text(formatter.hourShort(h.epochSeconds), tick, x(i), base + 9.dp.toPx())
        }

        // Label the extremes on the curve itself: they are what people look for.
        if (p > 0.9f && selected == null && points.size == hours.size) {
            val strong = type.dataSmall.copy(color = if (a.style == DesignStyle.Poster) a.ink else a.ink)
            val hi = hours.indices.maxBy { hours[it].temperature ?: -99.0 }
            val lo = hours.indices.minBy { hours[it].temperature ?: 99.0 }
            text(formatter.temperature(hours[hi].temperature), strong, x(hi), points[hi].y - 21.dp.toPx())
            if (hi != lo && a.style != DesignStyle.Papercut && a.style != DesignStyle.Poster && a.style != DesignStyle.Phosphor) {
                text(formatter.temperature(hours[lo].temperature), strong, x(lo), points[lo].y + 7.dp.toPx())
            }
        }

        // Now, breathing.
        val hoursIn = (nowEpoch - hours.first().epochSeconds) / 3600f
        if (hoursIn in 0f..hours.size.toFloat() - 1f && selected == null && points.size == hours.size) {
            val i = hoursIn.toInt()
            val f = hoursIn - i
            val at = points[i] + (points[(i + 1).coerceAtMost(points.lastIndex)] - points[i]) * f
            val colour = if (a.style == DesignStyle.Poster || a.style == DesignStyle.Papercut) a.accent else a.panelAccent
            drawCircle(a.panel, 6.5f * density, at, alpha = p)
            drawCircle(colour, 4.6f * density, at, alpha = p)
        }

        selected?.takeIf { it in hours.indices }?.let { i ->
            drawLine(a.ink, Offset(x(i), 34.dp.toPx()), Offset(x(i), base), 1.4f * density, alpha = 0.65f)
            points.getOrNull(i)?.let {
                drawCircle(a.panel, 8f * density, it)
                drawCircle(a.panelAccent, 6f * density, it)
                drawCircle(Color.White, 6f * density, it, style = Stroke(1.2f * density), alpha = 0.7f)
            }
        }
    }
    if (moving && selected == null && temperatures.size == hours.size) Canvas(Modifier.matchParentSize()) {
        val hoursIn = (nowEpoch - hours.first().epochSeconds) / 3600f
        if (hoursIn < 0f || hoursIn > hours.size - 1f) return@Canvas
        val left = if (axis) GUTTER.toPx() else 0f
        val step = (size.width - left) / hours.size
        val i = hoursIn.toInt()
        val f = hoursIn - i
        val value = temperatures[i] + (temperatures[(i + 1).coerceAtMost(temperatures.lastIndex)] - temperatures[i]) * f
        val at = Offset(left + step * (hoursIn + 0.5f), Curves.project(value, range.start, range.endInclusive, 50.dp.toPx(), (if (dry) 170 else 158).dp.toPx()))
        val beat = fract(time.value * 0.6f)
        val colour = if (a.style == DesignStyle.Poster || a.style == DesignStyle.Papercut) a.accent else a.panelAccent
        // A ring, so that the still dot beneath stays visible.
        val r = (5f + 13f * beat) * density
        drawCircle(colour, r, at, alpha = (1f - beat) * 0.6f * reveal.value.coerceIn(0f, 1f), style = Stroke((r - 4.6f * density).coerceIn(1f, 5f * density)))
    }
    }
}

private val GUTTER = 34.dp
