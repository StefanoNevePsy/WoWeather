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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalSettledAtmosphere
import app.sereno.weather.design.Mood
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import app.sereno.weather.design.wander
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pigment.
 *
 * What makes a wash look wet is that colour gathers at its edge as it dries and
 * settles unevenly inside. Both are computed once, into small masks that are then
 * tinted and stretched, so a whole painting costs a couple of dozen pictures.
 */
internal object Pigment {
    private fun lattice(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 974634777
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    private fun noise(x: Float, y: Float, seed: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy)
        val a = lattice(xi, yi, seed); val b = lattice(xi + 1, yi, seed)
        val c = lattice(xi, yi + 1, seed); val d = lattice(xi + 1, yi + 1, seed)
        return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v
    }

    private fun cloudy(x: Float, y: Float, seed: Int) =
        noise(x, y, seed) * 0.55f + noise(x * 2.1f, y * 2.1f, seed + 7) * 0.3f + noise(x * 4.3f, y * 4.3f, seed + 13) * 0.15f

    private fun mask(w: Int, h: Int, alpha: (Float, Float) -> Float): ImageBitmap {
        val pixels = IntArray(w * h) { i ->
            val a = alpha((i % w + 0.5f) / w, (i / w + 0.5f) / h)
            // White, premultiplied by the bitmap itself.
            ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or 0xFFFFFF
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** How strongly pigment lies [inside] a shape's edge, both as a share of its size. */
    private fun dried(inside: Float, x: Float, y: Float, seed: Int, soft: Float, rim: Float): Float {
        val body = (inside / soft).coerceIn(0f, 1f)
        val edge = exp(-(inside - soft) * (inside - soft) / (rim * rim))
        return body * (0.42f + 0.34f * cloudy(x * 3.2f, y * 3.2f, seed + 31) + 0.34f * edge) * (0.93f + 0.07f * lattice((x * 400).toInt(), (y * 400).toInt(), seed))
    }

    /** Round washes, each with its own coastline. */
    val blots: List<ImageBitmap> by lazy {
        List(4) { seed ->
            mask(176, 176) { x, y ->
                val dx = (x - 0.5f) * 2; val dy = (y - 0.5f) * 2
                val r = sqrt(dx * dx + dy * dy)
                val coast = 0.74f + 0.46f * (cloudy(x * 4.2f + 9, y * 4.2f, seed * 101) - 0.5f)
                dried(coast - r, x, y, seed, 0.022f, 0.035f)
            }
        }
    }

    /** One pull of a loaded brush: ragged where it starts and ends, streaky along the way. */
    val strokes: List<ImageBitmap> by lazy {
        List(3) { seed ->
            mask(320, 64) { x, y ->
                val centre = 0.5f + 0.1f * (noise(x * 3f, 1f, seed) - 0.5f)
                val half = 0.36f + 0.14f * (cloudy(x * 7f, 3f, seed * 17) - 0.5f)
                val ends = minOf(x - 0.03f * noise(1f, y * 9f, seed) - 0.01f, 0.985f - 0.09f * noise(2f, y * 11f, seed + 3) - x) * 5f
                val inside = minOf(half - abs(y - centre), ends)
                val dry = if (x > 0.62f && noise(x * 5f, y * 22f, seed + 5) < (x - 0.62f) * 1.5f) 0.35f else 1f
                dried(inside, x * 3, y, seed, 0.05f, 0.07f) * dry
            }
        }
    }

    /** The nearest hill, deep enough to run on behind the whole page. */
    val field: ImageBitmap by lazy {
        mask(360, 360) { x, y ->
            val crest = 0.05f + 0.06f * (noise(x * 2.6f + 3f, 0.5f, 19) - 0.3f) + 0.01f * noise(x * 13f, 2f, 5)
            dried(y - crest, x * 2, y * 3, 5, 0.008f, 0.014f)
        }
    }

    /** A hillside: a wet crest, paling downwards. */
    val ridges: List<ImageBitmap> by lazy {
        List(3) { seed ->
            mask(360, 180) { x, y ->
                val crest = 0.16f + 0.2f * (noise(x * 2.6f + seed * 5, 0.5f, seed * 7) - 0.3f) + 0.035f * noise(x * 13f, 2f, seed)
                dried(y - crest, x * 2, y, seed, 0.02f, 0.045f) * (1.15f - 0.35f * y)
            }
        }
    }
}

internal fun DrawScope.wash(mask: ImageBitmap, colour: Color, at: Rect, alpha: Float = 1f) {
    if (at.width < 1f || at.height < 1f || alpha <= 0.004f) return
    drawImage(
        mask, dstOffset = IntOffset(at.left.toInt(), at.top.toInt()), dstSize = IntSize(at.width.toInt().coerceAtLeast(1), at.height.toInt().coerceAtLeast(1)),
        alpha = alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(colour),
    )
}

/** A landscape in a painter's notebook. Washes spread and dry again; the ink lines stay. */
@Composable
internal fun WashScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    Crossfade(LocalSettledAtmosphere.current to info, modifier, tween(1100), label = "painting") { (a, scene) ->
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val drawing = Painting(scene, a, size, density)
                onDrawBehind { with(drawing) { paint(time.value, scroll()) } }
            },
        )
    }
}

/** Size of the prepared washes against the screen. */
private const val STUDY = 0.4f

private class Painting(private val info: SceneInfo, private val a: Atmosphere, size: Size, private val d: Float) {
    private val w = size.width
    private val h = size.height
    private val clear = info.mood in setOf(Mood.ClearDay, Mood.PartlyDay, Mood.ClearNight, Mood.PartlyNight)
    private val wet = info.mood == Mood.Rain || info.mood == Mood.Thunder
    private val pen = if (a.dark) lerpColor(a.ink, a.skyTop, 0.25f) else a.ink
    private val villageHeight = w * 0.24f

    /** A village in pen, coloured in afterwards: bell tower, roofs, cypresses. */
    private val village = picture(Rect(0f, 0f, w * 0.62f, villageHeight), d) {
        val base = villageHeight * 0.96f
        val u = villageHeight
        val nib = Stroke(1.25f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
        var n = 0
        fun j() = (hash(n++, 301) - 0.5f) * 1.6f * d
        fun shape(vararg p: Float) = Path().apply {
            for (i in p.indices step 2) if (i == 0) moveTo(p[0] + j(), p[1] + j()) else lineTo(p[i] + j(), p[i + 1] + j())
            close()
        }
        fun paint(p: Path, colour: Color, alpha: Float) {
            // The colour never quite fits the drawing, which is what makes it one.
            drawPath(p, a.skyTop, alpha = 0.92f)
            drawContext.transform.translate(1.8f * d, 1.4f * d); drawPath(p, colour, alpha = alpha); drawContext.transform.translate(-1.8f * d, -1.4f * d)
            drawPath(p, pen, style = nib)
        }
        val roof = Color(0xFFC4633C); val wall = Color(0xFFE6B97C); val shade = Color(0xFFD69A74)
        fun house(x: Float, wide: Float, tall: Float, colour: Color) {
            paint(shape(x, base, x, base - tall, x + wide, base - tall, x + wide, base), colour, 0.55f)
            paint(shape(x - u * 0.03f, base - tall, x + wide * 0.5f, base - tall - u * 0.12f, x + wide + u * 0.03f, base - tall), roof, 0.75f)
            for (k in 0..1) drawRect(if (a.dark) Color(0xFFFFCF6B) else pen, Offset(x + wide * (0.22f + 0.38f * k), base - tall * 0.62f), Size(u * 0.045f, u * 0.075f), alpha = if (a.dark) 0.95f else 0.7f)
        }
        fun cypress(x: Float, tall: Float) = paint(
            Path().apply { moveTo(x, base); quadraticTo(x - tall * 0.17f, base - tall * 0.42f, x, base - tall); quadraticTo(x + tall * 0.17f, base - tall * 0.42f, x, base); close() },
            Color(0xFF3F6B4A), 0.75f,
        )
        val x0 = u * 0.25f
        cypress(x0 + u * 0.02f, u * 0.5f); cypress(x0 + u * 0.16f, u * 0.38f)
        house(x0 + u * 0.28f, u * 0.34f, u * 0.26f, wall)
        val t = x0 + u * 0.68f
        paint(shape(t, base, t, base - u * 0.68f, t + u * 0.17f, base - u * 0.68f, t + u * 0.17f, base), shade, 0.6f)
        paint(shape(t - u * 0.02f, base - u * 0.68f, t + u * 0.085f, base - u * 0.93f, t + u * 0.19f, base - u * 0.68f), roof, 0.75f)
        drawRect(pen, Offset(t + u * 0.055f, base - u * 0.62f), Size(u * 0.06f, u * 0.1f), alpha = 0.8f)
        house(t + u * 0.2f, u * 0.44f, u * 0.32f, Color(0xFFEFD9A8)); house(t + u * 0.62f, u * 0.3f, u * 0.22f, wall)
        cypress(t + u * 1.05f, u * 0.44f); cypress(t + u * 1.2f, u * 0.56f); cypress(t + u * 1.36f, u * 0.34f)
        drawLine(pen, Offset(0f, base + d), Offset(w * 0.62f, base), 1.1f * d, alpha = 0.55f)
    }

    private val moon = if (!info.night || !clear) null else {
        val r = w * 0.1f
        picture(Rect(-r, -r, r, r), d) {
            val disc = Path().apply { addOval(Rect(Offset.Zero, r * 0.96f)) }
            val phase = info.moonPhase
            val shift = (if (phase < 0.5f) -1 else 1) * r * 2f * (1f - abs(phase - 0.5f) * 2f).coerceIn(0.28f, 1f) * 1.05f
            drawPath(disc, Color(0xFFF7E3A6), alpha = 0.14f)
            drawPath(Path.combine(PathOperation.Difference, disc, Path().apply { addOval(Rect(Offset(shift, -r * 0.06f), r)) }), Color(0xFFF9E8B4), alpha = 0.95f)
        }
    }

    // --- Everything broad is painted once, small, and enlarged: pigment has no sharp detail to lose.

    private val strength = if (a.dark) 0.85f else if (clear) 0.8f else 0.92f

    private fun study(wide: Float, tall: Float, paint: DrawScope.() -> Unit): ImageBitmap =
        picture(Rect(0f, 0f, wide * STUDY, tall * STUDY), d) { scale(STUDY, STUDY, Offset.Zero) { paint() } }

    private fun DrawScope.lay(study: ImageBitmap, x: Float, y: Float, alpha: Float = 1f, swell: Float = 1f) {
        val wide = study.width / STUDY * swell
        val tall = study.height / STUDY * swell
        if (y > h || y + tall < 0f || x > w || x + wide < 0f) return
        drawImage(study, dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize(wide.toInt(), tall.toInt()), alpha = alpha)
    }

    /** Two halves of one sky. They creep over each other, which is all the movement a wet wash has. */
    private val skies = List(2) { half ->
        study(w * 1.3f, h * 0.44f) {
            for (i in 0 until 5) if (i % 2 == half) {
                val r = w * (0.42f + 0.16f * hash(i, 312))
                wash(
                    Pigment.blots[i % 4], lerpColor(a.skyMid, a.second, 0.22f * hash(i, 313)),
                    box(w * (0.27f + 0.23f * i), h * (0.06f + 0.13f * hash(i, 311)), r, r * 0.82f), strength * (0.62f + 0.2f * hash(i, 314)),
                )
            }
        }
    }

    private val hills = List(3) { layer ->
        val snowy = info.mood == Mood.Snow
        val colour = lerpColor(lerpColor(a.skyMid, a.skyLow, 0.45f + 0.28f * layer), if (snowy) Color.White else a.skyLow, 0.2f * layer)
        val tall = h * if (layer == 2) 1.15f else 0.34f
        study(w * 1.06f, tall) {
            val hill = if (layer == 2) Pigment.field else Pigment.ridges[layer]
            val at = Rect(0f, 0f, w * 1.06f, tall)
            // Body colour underneath, so that one hill hides the last.
            repeat(4) { wash(hill, lerpColor(a.skyTop, colour, 0.12f), at, 1f) }
            wash(hill, colour, at, 0.95f)
        }
    }

    private val puffs = run {
        val body = if (a.dark) lerpColor(a.skyMid, a.ink, 0.35f) else lerpColor(a.skyTop, Color.White, 0.6f)
        val under = if (info.mood == Mood.Thunder) Color(0xFF3E3A5C) else lerpColor(a.skyMid, if (a.dark) a.skyTop else a.ink, 0.35f)
        List(3) { i ->
            val r = w * 0.2f
            study(r * 3.4f, r * 2f) {
                val x = r * 1.6f; val y = r * 0.95f
                // Unpainted paper with a wet grey belly.
                wash(Pigment.blots[(i + 1) % 4], under, box(x + r * 0.1f, y + r * 0.3f, r * 1.5f, r * 0.62f), if (clear) 0.4f else 0.75f)
                wash(Pigment.blots[i % 4], body, box(x - r * 0.5f, y, r * 0.95f, r * 0.6f), 0.95f)
                wash(Pigment.blots[(i + 2) % 4], body, box(x + r * 0.35f, y - r * 0.16f, r * 1.15f, r * 0.75f), 0.95f)
            }
        }
    }

    private fun box(x: Float, y: Float, rx: Float, ry: Float = rx) = Rect(x - rx, y - ry, x + rx, y + ry)

    fun DrawScope.paint(t: Float, scroll: Float) {
        drawRect(a.skyTop)
        val up = scroll * 0.18f
        for (half in 0..1) lay(
            skies[half], -w * 0.15f + wander(t * 0.16f, half * 9f) * w * 0.08f, wander(t * 0.13f, half + 20f) * h * 0.015f - h * 0.03f - up,
            swell = 1f + 0.03f * sin(t * 0.23f + half * 2f),
        )
        // Blooms: a drop of water falls in the wash and pushes the pigment outwards.
        for (i in 0 until if (wet) 5 else 3) {
            val life = t / (7f + 3f * hash(i, 321)) + hash(i, 322)
            val p = fract(life)
            val turn = floor(life).toInt()
            val r = w * (0.05f + 0.20f * sqrt(p)) * (0.7f + 0.6f * hash(i, 323))
            val tone = if (i % 2 == 0) a.skyTop else lerpColor(a.skyMid, a.accent, if (clear && !a.dark) 0.22f else 0.05f)
            wash(Pigment.blots[(i + turn) % 4], tone, box(w * hash(i + turn * 7, 324), h * (0.03f + 0.3f * hash(i + turn * 5, 325)) - up, r), 0.55f * sin(p * PI.toFloat()))
        }
        if (clear) body(t, scroll)
        clouds(t, scroll)
        birds(t, scroll)
        land(scroll)
        falling(t)
    }

    private fun DrawScope.body(t: Float, scroll: Float) {
        val x = w * (0.2f + 0.6f * info.progress)
        val y = h * 0.17f - scroll * 0.24f
        if (info.night) {
            for (i in 0 until 30) {
                val at = Offset(hash(i, 331) * w, hash(i, 332) * h * 0.4f - scroll * 0.1f)
                drawCircle(Color(0xFFFFF4D6), (0.7f + 1.5f * hash(i, 333)) * d, at, alpha = 0.35f + 0.5f * abs(sin(t * 0.5f + i)))
            }
            val r = w * 0.1f
            glow(Color(0xFFF7E3A6), Offset(x, y), r * (3f + 0.15f * sin(t * 0.5f)), alpha = 0.4f)
            moon?.let { drawImage(it, Offset(x - r, y - r)) }
            return
        }
        val r = w * 0.115f
        wash(Pigment.blots[2], Color(0xFFFFD988), box(x, y, r * (2.7f + 0.16f * sin(t * 0.42f))), 0.55f)
        // Rays laid on with the side of a brush, turning no faster than a shadow.
        for (i in 0 until 12) rotate(i * 30f + t * 1.6f, Offset(x, y)) {
            val reach = r * (1.75f + 0.22f * sin(t * 0.8f + i * 1.9f))
            wash(Pigment.strokes[i % 3], Color(0xFFF0A02E), Rect(x + r * 1.18f, y - r * 0.1f, x + reach, y + r * 0.1f), 0.8f)
        }
        wash(Pigment.blots[0], Color(0xFFF6B02C), box(x, y, r * 1.32f), 1f)
        wash(Pigment.blots[3], Color(0xFFE9742B), box(x + r * 0.12f, y + r * 0.16f, r * 0.95f), 0.55f)
    }

    private fun DrawScope.clouds(t: Float, scroll: Float) {
        val count = when (info.mood) { Mood.ClearDay -> 2; Mood.ClearNight -> 1; Mood.PartlyDay, Mood.PartlyNight -> 4; else -> 7 }
        for (i in 0 until count) {
            val depth = 0.6f + 0.6f * hash(i, 341)
            val size = (0.65f + 0.45f * hash(i, 342)) * depth
            val x = (fract(hash(i, 343) + i * 0.37f + t * 0.0026f * depth) * 1.6f - 0.5f) * w
            val y = h * (0.03f + 0.21f * hash(i, 344)) - scroll * 0.22f * depth
            lay(puffs[i % 3], x, y, swell = size)
        }
    }

    private fun DrawScope.birds(t: Float, scroll: Float) {
        if (info.mood != Mood.ClearDay && info.mood != Mood.PartlyDay) return
        for (i in 0 until 4) {
            val x = fract(hash(i, 351) * 0.2f + t * 0.013f + i * 0.045f) * w * 1.3f - w * 0.15f
            val y = h * (0.30f + 0.02f * i + 0.012f * sin(t * 0.7f + i * 2)) - scroll * 0.3f
            val s = (5f + 2f * hash(i, 352)) * d
            val flap = sin(t * 7f + i * 1.7f) * 0.5f
            drawLine(pen, Offset(x - s, y - s * (0.35f + flap)), Offset(x, y), 1.4f * d, StrokeCap.Round)
            drawLine(pen, Offset(x, y), Offset(x + s, y - s * (0.35f + flap)), 1.4f * d, StrokeCap.Round)
        }
    }

    private fun DrawScope.land(scroll: Float) {
        for (layer in 0 until 3) {
            val y = h * (0.40f + 0.075f * layer) - scroll * (0.3f + 0.16f * layer)
            if (layer == 2) drawImage(village, Offset(w * 0.40f, y - villageHeight * 0.74f))
            lay(hills[layer], -w * 0.03f, y)
        }
    }

    private fun DrawScope.falling(t: Float) {
        when (info.mood) {
            Mood.Rain, Mood.Thunder -> {
                val ink = lerpColor(a.second, a.skyMid, 0.3f)
                for (i in 0 until (22 + 26 * info.intensity).toInt()) {
                    val y = (fract(hash(i, 361) + t * (0.34f + 0.2f * hash(i, 362))) * 1.15f - 0.1f) * h
                    val x = hash(i, 363) * w
                    val long = (16f + 22f * hash(i, 364)) * d
                    rotate(8f, Offset(x, y)) { wash(Pigment.blots[i % 4], ink, Rect(x - 1.9f * d, y, x + 1.9f * d, y + long), 0.85f) }
                }
                if (info.mood == Mood.Thunder) {
                    val p = fract(t / 6f)
                    val glow = when { p < 0.03f -> 1f; p < 0.06f -> 0.3f; p < 0.3f -> 1f - (p - 0.06f) / 0.24f; else -> 0f }
                    if (glow > 0f) {
                        val x = w * 0.68f; val y = h * 0.13f; val s = w * 0.12f
                        wash(Pigment.blots[1], Color(0xFFFFD75A), box(x, y + s, s * 2.4f), 0.7f * glow)
                        val zig = listOf(Offset(x + s * 0.3f, y), Offset(x - s * 0.35f, y + s), Offset(x + s * 0.2f, y + s * 0.95f), Offset(x - s * 0.4f, y + s * 2.2f))
                        zig.zipWithNext { p0, p1 -> drawLine(pen, p0, p1, 2.6f * d, StrokeCap.Round, alpha = glow) }
                    }
                }
            }
            Mood.Snow -> for (i in 0 until 46) {
                val near = hash(i, 371)
                val y = (fract(hash(i, 372) + t * (0.03f + 0.045f * near)) * 1.1f - 0.05f) * h
                val x = hash(i, 373) * w + sin(t * 0.7f + i) * 12f * d
                val r = (2.5f + 5.5f * near) * d
                wash(Pigment.blots[i % 4], lerpColor(a.skyMid, a.ink, 0.1f), box(x + 0.8f * d, y + 1.2f * d, r * 1.1f), 0.5f)
                wash(Pigment.blots[i % 4], Color.White, box(x, y, r), 1f)
            }
            Mood.Fog -> for (i in 0 until 5) {
                val y = h * (0.26f + 0.07f * i)
                val x = sin(t * 0.13f + i * 2.1f) * w * 0.14f
                wash(Pigment.strokes[i % 3], lerpColor(a.skyTop, Color.White, if (a.dark) 0.2f else 0.4f), Rect(x - w * 0.25f, y, x + w * 1.25f, y + h * 0.085f), 0.85f)
            }
            else -> Unit
        }
    }
}
