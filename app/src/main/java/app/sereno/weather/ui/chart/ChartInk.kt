package app.sereno.weather.ui.chart

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.scene.cut

/*
 * How each design language draws a line, an area and a bar.
 *
 * Every chart in the app is assembled from these, so a language's charts look
 * like one another. The data path is the same in all of them; what differs is
 * whether it is light on a sky, a mountain of card, a printed block, the trace of
 * a chart recorder or a row of character cells.
 */

/** Joins points the way the current language would. Always through every point. */
internal fun route(points: List<Offset>, style: DesignStyle): Path = when (style) {
    DesignStyle.Poster -> Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    DesignStyle.Phosphor -> Path().apply {
        points.forEachIndexed { i, p ->
            if (i == 0) moveTo(p.x, p.y) else { val mid = (points[i - 1].x + p.x) / 2; lineTo(mid, points[i - 1].y); lineTo(mid, p.y); lineTo(p.x, p.y) }
        }
    }
    else -> Curves.smooth(points)
}

internal fun closed(path: Path, points: List<Offset>, baseline: Float): Path = Path().apply {
    addPath(path)
    lineTo(points.last().x, baseline)
    lineTo(points.first().x, baseline)
    close()
}

/** The first [fraction] of a path, measured along its own length. */
internal fun partial(path: Path, fraction: Float): Path {
    if (fraction >= 1f) return path
    if (fraction <= 0f) return Path()
    val m = PathMeasure().apply { setPath(path, false) }
    return Path().also { m.getSegment(0f, m.length * fraction, it, true) }
}

/** The main series of a chart, with whatever lies beneath it. */
internal fun DrawScope.trace(
    points: List<Offset>, baseline: Float, progress: Float, a: Atmosphere, colours: List<Color>, solid: Color,
) {
    if (points.size < 2) return
    val d = density
    val path = route(points, a.style)
    val shown = partial(path, progress)
    val along = if (colours.size > 1) Brush.horizontalGradient(colours, points.first().x, points.last().x) else Brush.horizontalGradient(listOf(solid, solid))
    when (a.style) {
        DesignStyle.Sky -> {
            drawPath(
                closed(path, points, baseline),
                Brush.verticalGradient(listOf(solid.copy(alpha = 0.22f * progress), Color.Transparent), points.minOf { it.y }, baseline),
            )
            drawPath(shown, along, alpha = 0.22f, style = Stroke(9f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(shown, along, style = Stroke(3.2f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        DesignStyle.Papercut -> {
            // The day as a mountain cut from card, rising out of the baseline.
            val risen = points.map { Offset(it.x, baseline - (baseline - it.y) * progress) }
            val back = risen.map { Offset(it.x, it.y - 9f * d * progress) }
            cut(closed(route(back, a.style), back, baseline), app.sereno.weather.design.lerpColor(solid, Color.White, 0.42f), 3f)
            cut(closed(route(risen, a.style), risen, baseline), solid, 4f)
        }
        DesignStyle.Poster -> {
            drawPath(closed(shown, listOf(points.first(), points.first() + (points.last() - points.first()) * progress), baseline), a.ink)
        }
        DesignStyle.Dials -> {
            drawPath(shown, Color.Black, alpha = 0.18f, style = Stroke(2.4f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(shown, a.accent, style = Stroke(1.9f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        DesignStyle.Phosphor -> {
            val cell = 5f * d
            points.forEachIndexed { i, p ->
                if (i > progress * points.size) return@forEachIndexed
                val w = (points[1].x - points[0].x) * 0.78f
                var y = baseline - cell
                while (y > p.y - cell / 2) { drawRect(a.ink, Offset(p.x - w / 2, y), Size(w, cell * 0.72f), alpha = if (y - cell > p.y - cell / 2) 0.34f else 1f); y -= cell }
            }
        }
    }
}

/** A quantity standing on a baseline. */
internal fun DrawScope.column(x: Float, width: Float, top: Float, baseline: Float, colour: Color, a: Atmosphere, progress: Float) {
    val h = (baseline - top) * progress
    if (h < 0.5f) return
    val at = Offset(x - width / 2, baseline - h)
    when (a.style) {
        DesignStyle.Sky -> drawRoundRect(
            Brush.verticalGradient(listOf(colour, colour.copy(alpha = 0.55f)), at.y, baseline), at, Size(width, h), CornerRadius(width / 2),
        )
        DesignStyle.Papercut -> cut(Path().apply { moveTo(at.x, baseline); lineTo(at.x + width * 0.06f, at.y + width * 0.12f); lineTo(at.x + width, at.y); lineTo(at.x + width * 0.95f, baseline); close() }, colour, 2f)
        DesignStyle.Poster -> drawRect(a.accent, at, Size(width, h))
        DesignStyle.Dials -> { drawRect(colour, at, Size(width, h), alpha = 0.35f); drawLine(colour, at, at + Offset(width, 0f), 2f * density) }
        DesignStyle.Phosphor -> {
            val cell = 5f * density
            var y = baseline - cell
            while (y >= at.y - cell * 0.6f) { drawRect(a.ink, Offset(at.x, y), Size(width, cell * 0.72f)); y -= cell }
        }
    }
}

/** Horizontal reference levels. The recorder prints the whole sheet of graph paper. */
internal fun DrawScope.grid(ys: List<Float>, left: Float, right: Float, a: Atmosphere, verticals: List<Float> = emptyList(), bottom: Float = 0f) {
    val d = density
    when (a.style) {
        DesignStyle.Dials -> {
            val top = ys.minOrNull() ?: return
            val step = 9f * d
            var y = top
            while (y <= bottom) { drawLine(a.ink, Offset(left, y), Offset(right, y), 0.6f * d, alpha = 0.10f); y += step }
            var x = left
            while (x <= right) { drawLine(a.ink, Offset(x, top), Offset(x, bottom), 0.6f * d, alpha = 0.10f); x += step }
            ys.forEach { drawLine(a.ink, Offset(left, it), Offset(right, it), 0.9f * d, alpha = 0.32f) }
        }
        DesignStyle.Poster -> ys.forEach { drawLine(a.ink, Offset(left, it), Offset(right, it), 1.5f * d) }
        DesignStyle.Phosphor -> ys.forEach { drawLine(a.ink, Offset(left, it), Offset(right, it), 1.2f * d, alpha = 0.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * d, 5f * d))) }
        DesignStyle.Papercut -> ys.forEach { drawLine(a.ink, Offset(left, it), Offset(right, it), 1f * d, alpha = 0.18f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 4f * d))) }
        DesignStyle.Sky -> ys.forEach { drawLine(a.ink, Offset(left, it), Offset(right, it), 0.8f * d, alpha = 0.10f) }
    }
    verticals.forEach { drawLine(a.ink, Offset(it, ys.minOrNull() ?: 0f), Offset(it, bottom), 0.9f * d, alpha = 0.16f) }
}
