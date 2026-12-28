package app.sereno.weather.design.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.floor

/** Draws once into a picture whose top left corner is at [area]'s. */
internal fun picture(area: Rect, density: Float, opaque: Boolean = false, block: DrawScope.() -> Unit): ImageBitmap {
    val image = ImageBitmap(area.width.toInt().coerceAtLeast(1), area.height.toInt().coerceAtLeast(1), if (opaque) ImageBitmapConfig.Rgb565 else ImageBitmapConfig.Argb8888)
    CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
        translate(-area.left, -area.top, block)
    }
    image.prepareToDraw()
    return image
}

/**
 * A piece of paper that has already been cut.
 *
 * An outline with its soft shadow costs a graphics chip five irregular shapes,
 * and it was paying that for every piece on every frame. Here the piece is cut
 * once and then only moved. Big sheets keep just their four edges as pictures,
 * the middle being a plain rectangle, so a tall card costs little memory.
 *
 * The first two drawings go straight to the canvas: while a size or a colour is
 * animating each frame has a new piece, and preparing it would be wasted.
 */
internal class Cutout(private val path: Path, private val colour: Color, private val lift: Float, private val edge: Boolean = true, private val inset: Float = 5f) {
    private class Part(val image: ImageBitmap, val at: Offset)

    private var drawings = 0
    private var parts: List<Part>? = null
    private var middle: Rect? = null

    fun draw(scope: DrawScope) = with(scope) {
        val ready = parts
        if (ready == null && ++drawings <= 2) { cut(path, colour, lift, edge); return@with }
        val pieces = ready ?: prepare(density).also { parts = it }
        middle?.let { drawRect(colour, it.topLeft, it.size) }
        pieces.forEach { drawImage(it.image, it.at) }
    }

    private fun prepare(d: Float): List<Part> {
        val b = path.getBounds()
        val out = lift * 0.62f * 3 * d + 2 * d
        val whole = Rect(floor(b.left - 2 * d), floor(b.top - 2 * d), ceil(b.right + out), ceil(b.bottom + out))
        fun part(area: Rect) = Part(picture(area, d) { cut(path, colour, lift, edge) }, area.topLeft)
        if (whole.width * whole.height < 260_000f) return listOf(part(whole))
        val m = inset * d
        val l = ceil(b.left + m); val t = ceil(b.top + m); val r = floor(b.right - m); val q = floor(b.bottom - m)
        // One pixel of overlap, so that no seam shows while a card tilts.
        middle = Rect(l - 1, t - 1, r + 1, q + 1)
        return listOf(
            Rect(whole.left, whole.top, whole.right, t), Rect(whole.left, q, whole.right, whole.bottom),
            Rect(whole.left, t, l, q), Rect(r, t, whole.right, q),
        ).map(::part)
    }
}

internal fun DrawScope.cut(piece: Cutout) = piece.draw(this)

/** A piece of paper: its shadow in three soft steps, then the sheet, then a lit edge. */
internal fun DrawScope.cut(path: Path, colour: Color, lift: Float = 4f, edge: Boolean = true) {
    val d = density
    for (i in 3 downTo 1) translate(lift * 0.28f * i * d, lift * 0.62f * i * d) {
        drawPath(path, Color(0xFF14101F), alpha = 0.085f)
    }
    drawPath(path, colour)
    if (edge) drawPath(path, Color.White, alpha = 0.16f, style = Stroke(0.8f * d, join = StrokeJoin.Round))
}
