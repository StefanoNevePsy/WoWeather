package app.sereno.weather.design.scene

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.GlyphParts
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalSettledAtmosphere
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Part
import app.sereno.weather.design.Role
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import app.sereno.weather.design.pose
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Light around a tube: one soft disc, tinted and stretched wherever something glows. */
internal val halo: ImageBitmap by lazy {
    val n = 96
    val pixels = IntArray(n * n) { i ->
        val x = (i % n + 0.5f) / n * 2 - 1
        val y = (i / n + 0.5f) / n * 2 - 1
        val r = sqrt(x * x + y * y)
        val a = ((exp(-r * r * 4.2f) - exp(-4.2f)) / (1 - exp(-4.2f))).coerceIn(0f, 1f)
        ((a * 255).toInt() shl 24) or 0xFFFFFF
    }
    Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun DrawScope.glow(colour: Color, at: Offset, rx: Float, ry: Float = rx, alpha: Float = 1f) {
    if (alpha <= 0.01f) return
    drawImage(
        halo, dstOffset = IntOffset((at.x - rx).toInt(), (at.y - ry).toInt()), dstSize = IntSize((rx * 2).toInt().coerceAtLeast(1), (ry * 2).toInt().coerceAtLeast(1)),
        alpha = alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(colour), blendMode = BlendMode.Plus,
    )
}

/** A street after dark: the weather as a sign over the roofs, and all of it again in the wet road. */
@Composable
internal fun NeonScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    Crossfade(LocalSettledAtmosphere.current to info, modifier, tween(600), label = "street") { (a, scene) ->
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val street = Street(scene, a, size, density)
                onDrawBehind { with(street) { light(time.value, scroll()) } }
            },
        )
    }
}

private class Street(private val info: SceneInfo, private val a: Atmosphere, size: Size, private val d: Float) {
    private val w = size.width
    private val h = size.height
    private val sky = Brush.verticalGradient(0f to a.skyTop, 0.34f to a.skyMid, 0.56f to a.skyLow, 0.57f to a.skyTop, 1f to a.skyTop, startY = 0f, endY = h)
    private val horizon = h * 0.56f

    // --- The sign: the same icon geometry as everywhere else, bent in glass.

    private class Tube(val part: Part, val image: ImageBitmap, val colour: Color)

    private val side = w * 0.40f
    private val pad = side * 0.12f
    private val tubes = run {
        val parts = when (info.mood) {
            Mood.ClearDay -> GlyphParts.forCode(0, true)
            Mood.ClearNight -> GlyphParts.forCode(0, false)
            Mood.PartlyDay -> GlyphParts.forCode(2, true)
            Mood.PartlyNight -> GlyphParts.forCode(2, false)
            Mood.Overcast -> GlyphParts.forCode(3, true)
            Mood.Fog -> GlyphParts.forCode(45, true)
            Mood.Rain -> GlyphParts.forCode(63, true)
            Mood.Thunder -> GlyphParts.forCode(95, true)
            Mood.Snow -> GlyphParts.forCode(73, true)
        }
        parts.map { part ->
            val colour = when (part.role) {
                Role.Core, Role.Ray -> Color(0xFFFFB02E)
                Role.Moon -> Color(0xFFFFE9A8)
                Role.Bolt -> Color(0xFFFFE04A)
                Role.Drop -> Color(0xFF35E0FF)
                Role.Dot, Role.Flake -> Color(0xFFC8F6FF)
                Role.Fog -> Color(0xFFB9B4FF)
                else -> if (info.mood == Mood.Rain) Color(0xFFFF5AA8) else a.second
            }
            Tube(part, picture(Rect(0f, 0f, side + pad * 2, side + pad * 2), d) {
                withTransform({ translate(pad, pad); scale(side / 24f, side / 24f, Offset.Zero) }) {
                    fun pass(width: Float, tint: Color, alpha: Float) = drawPath(part.path, tint, alpha = alpha, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    pass(4.2f, colour, 0.07f); pass(3.1f, colour, 0.10f); pass(2.2f, colour, 0.16f); pass(1.5f, colour, 0.35f)
                    pass(0.95f, colour, 1f); pass(0.4f, Color.White, 0.85f)
                }
            }, colour)
        }
    }

    /** Every tube with the current off, as one picture. */
    private val unlit = picture(Rect(0f, 0f, side + pad * 2, side + pad * 2), d) { tubes.forEach { drawImage(it.image, Offset.Zero, alpha = 0.10f) } }

    // --- Roofs

    private val rows = List(2) { row ->
        val tall = h * (0.20f + 0.03f * row)
        picture(Rect(0f, 0f, w, tall), d) {
            val fill = lerpColor(a.skyTop, if (row == 0) a.skyMid else Color.Black, if (row == 0) 0.55f else 0.35f)
            var x = -w * 0.03f * row
            var i = row * 50
            while (x < w) {
                val wide = w * (0.09f + 0.10f * hash(i, 401))
                val top = tall * (if (row == 0) 0.08f + 0.5f * hash(i, 402) else 0.35f + 0.45f * hash(i, 402))
                drawRect(fill, Offset(x, top), Size(wide + 1, tall - top))
                if (hash(i, 403) > 0.6f) drawLine(fill, Offset(x + wide / 2, top), Offset(x + wide / 2, top - tall * 0.12f), 1.6f * d)
                val lit = listOf(Color(0xFFFFC978), a.accent, a.second)
                val cw = 9f * d
                var wy = top + 8 * d
                var n = 0
                while (wy < tall - 10 * d) {
                    var wx = x + 6 * d
                    while (wx < x + wide - 7 * d) {
                        val roll = hash(i * 31 + n++, 404)
                        if (roll > 0.62f) drawRect(lit[(roll * 97).toInt() % 3], Offset(wx, wy), Size(3.6f * d, 5f * d), alpha = if (row == 0) 0.35f else 0.75f)
                        wx += cw
                    }
                    wy += 11f * d
                }
                x += wide; i++
            }
        }
    }

    fun DrawScope.light(t: Float, scroll: Float) {
        drawRect(sky)
        val up = scroll * 0.35f
        val centre = Offset(w * 0.5f, h * 0.205f - scroll * 0.25f)
        if (info.night) for (i in 0 until 26) drawCircle(Color.White, (0.6f + hash(i, 411)) * d, Offset(hash(i, 412) * w, hash(i, 413) * h * 0.3f), alpha = 0.25f + 0.5f * kotlin.math.abs(sin(t * 0.6f + i)))
        if (info.mood == Mood.Thunder) {
            val p = fract(t / 5f)
            val flash = when { p < 0.02f -> 0.5f; p < 0.05f -> 0.1f; p < 0.16f -> 0.35f * (1 - (p - 0.05f) / 0.11f); else -> 0f }
            if (flash > 0f) drawRect(a.skyLow, size = Size(w, horizon), alpha = flash)
        }
        glow(a.skyLow, Offset(w * 0.5f, horizon - up), w * 0.9f, h * 0.16f, 0.5f)

        roofs(0, t, up * 0.7f)
        sign(t, centre)
        roofs(1, t, up)

        // The road, holding everything above it upside down.
        val road = horizon - up
        if (road < h) {
            drawRect(lerpColor(a.skyTop, Color.Black, 0.35f), Offset(0f, road), Size(w, h - road))
            scale(1f, -0.62f, Offset(0f, road)) { drawImage(rows[1], Offset(0f, road - rows[1].height), alpha = 0.32f) }
            tubes.firstOrNull()?.let { glow(it.colour, Offset(centre.x, road + h * 0.09f), side * 0.55f, h * 0.13f, 0.34f + 0.05f * sin(t * 2.3f)) }
            glow(a.accent, Offset(w * 0.12f, road + h * 0.05f), w * 0.12f, h * 0.10f, 0.35f)
            glow(a.second, Offset(w * 0.87f, road + h * 0.06f), w * 0.12f, h * 0.11f, 0.35f)
            // Ripples break the reflections into bands.
            for (i in 0 until 16) {
                val y = road + (i + fract(t * 0.12f)) * (i + 2) * 2.1f * d
                drawRect(lerpColor(a.skyTop, Color.Black, 0.5f), Offset(0f, y), Size(w, (0.8f + i * 0.16f) * d), alpha = 0.55f)
            }
            drawLine(a.skyLow, Offset(0f, road), Offset(w, road), 1.2f * d, alpha = 0.6f)
        }
        falling(t, road)
    }

    private fun DrawScope.roofs(row: Int, t: Float, up: Float) {
        val top = horizon - rows[row].height - up
        drawImage(rows[row], Offset(0f, top))
        // People come home and go to bed.
        for (i in 0 until 7) {
            val on = fract(t * 0.05f + hash(i + row * 9, 421)) < 0.5f
            if (on) drawRect(Color(0xFFFFD79A), Offset(w * hash(i, 422 + row), horizon - up - rows[row].height * (0.05f + 0.22f * hash(i, 424))), Size(3.6f * d, 5f * d), alpha = 0.8f)
        }
    }

    private fun DrawScope.sign(t: Float, centre: Offset) {
        // A tired transformer: every so often the whole sign dips.
        val q = fract(t / 11f)
        val mains = if (q in 0.40f..0.408f || q in 0.415f..0.425f) 0.45f else 1f
        glow(a.second, centre, side * 1.15f, alpha = 0.26f * mains)
        glow(tubes.first().colour, centre, side * 0.75f, alpha = 0.30f * mains)
        val origin = centre - Offset(side / 2 + pad, side / 2 + pad)
        val unit = side / 24f
        // What is off is still a glass tube, faintly there.
        drawImage(unlit, origin)
        val rays = tubes.count { it.part.role == Role.Ray }
        tubes.forEachIndexed { i, tube ->
            val rest = pose(tube.part.role, i, tubes.size, t, true)
            // Rays do not turn, being bolted down: they light one after the other.
            val ray = tube.part.role == Role.Ray
            val chase = if (ray) 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 3.2f - i * 6.283f / rays.coerceAtLeast(1))) else rest.alpha
            val shift = if (ray || tube.part.role == Role.Cloud || tube.part.role == Role.Back || tube.part.role == Role.Core) Offset.Zero else Offset(rest.dx * unit, rest.dy * unit)
            drawImage(tube.image, origin + shift, alpha = (chase * mains).coerceIn(0f, 1f))
        }
    }

    private fun DrawScope.falling(t: Float, road: Float) {
        when (info.mood) {
            Mood.Rain, Mood.Thunder -> {
                for (i in 0 until (30 + 34 * info.intensity).toInt()) {
                    val fast = 0.55f + 0.5f * hash(i, 431)
                    val y = (fract(hash(i, 432) + t * fast) * 1.15f - 0.1f) * h
                    val x = hash(i, 433) * w
                    val long = (14f + 26f * hash(i, 434)) * d
                    drawLine(if (i % 3 == 0) a.accent else if (i % 3 == 1) a.second else Color.White, Offset(x, y), Offset(x - long * 0.12f, y + long), 1.2f * d, StrokeCap.Round, alpha = 0.22f + 0.3f * hash(i, 435))
                }
                for (i in 0 until 9) {
                    val p = fract(t * 1.1f + hash(i, 441))
                    val at = Offset(hash(i, 442) * w, road + h * 0.03f + h * 0.2f * hash(i, 443))
                    drawOval(a.second, at - Offset(16f * d * p, 4f * d * p), Size(32f * d * p, 8f * d * p), alpha = 0.6f * (1 - p), style = Stroke(1.2f * d))
                }
            }
            Mood.Snow -> for (i in 0 until 40) {
                val near = hash(i, 451)
                val at = Offset(hash(i, 452) * w + sin(t * 0.8f + i) * 12f * d, (fract(hash(i, 453) + t * (0.03f + 0.05f * near)) * 1.1f - 0.05f) * h)
                glow(if (i % 3 == 0) a.second else a.accent, at, (5f + 7f * near) * d, alpha = 0.5f)
                drawCircle(Color.White, (1f + 1.4f * near) * d, at)
            }
            Mood.Fog -> for (i in 0 until 6) glow(if (i % 2 == 0) a.skyLow else a.second, Offset(w * (0.5f + 0.5f * sin(t * 0.09f + i * 1.7f)), h * (0.2f + 0.08f * i)), w * 0.75f, h * 0.07f, 0.28f)
            else -> Unit
        }
    }
}
