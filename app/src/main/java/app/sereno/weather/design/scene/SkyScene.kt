package app.sereno.weather.design.scene

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.Mood
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import app.sereno.weather.design.wander
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * A sky, lit by where the sun actually is.
 *
 * The gradient is looked up from the sun's real altitude, so dusk arrives on the
 * phone when it arrives outside. Cloud cover then drains it towards grey, and the
 * weather happens in front, in layers that move at different speeds.
 */
@Composable
internal fun SkyScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    val colours = remember(info.sunAltitude, info.mood) { skyColours(info) }
    val light = remember(colours) { cloudSprites(lit(info), shade(info)) }

    Canvas(modifier) {
        val t = time.value
        val offset = scroll()
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to colours.first, 0.42f to colours.second, 0.8f to colours.third, 1f to colours.third))

        val clear = info.mood in CLEARISH
        if (info.night && info.mood != Mood.Thunder) {
            val stars = when (info.mood) { Mood.ClearNight -> 1f; Mood.PartlyNight -> 0.6f; else -> 0f }
            if (stars > 0f) { drawStars(t, stars, offset); drawShootingStar(t) }
        }
        val body = Offset(w * (0.12f + 0.76f * info.progress), h * (0.30f - 0.19f * sin(info.progress * PI.toFloat())) - offset * 0.25f)
        if (clear) if (info.night) drawMoon(body, info.moonPhase, colours.first) else drawSun(body, info.sunAltitude, t)
        else if (!info.night) {
            // Behind overcast the sun is only a brighter patch.
            val r = w * 0.7f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), body, r), r, body)
        }

        drawClouds(info, light, t, offset)
        // The headline is white: clouds dissolve into the sky before they reach it.
        val veil = lerpColor(colours.second, colours.first, 0.35f)
        drawRect(Brush.verticalGradient(0.22f to veil.copy(alpha = 0f), 0.36f to veil.copy(alpha = 0.55f), 0.58f to veil.copy(alpha = 0.72f), 1f to colours.third.copy(alpha = 0.4f)))
        when (info.mood) {
            Mood.Rain -> drawRain(info, t)
            Mood.Thunder -> { drawRain(info, t); drawLightning(t) }
            Mood.Snow -> drawSnow(info, t)
            Mood.Fog -> drawFog(light, t)
            else -> Unit
        }
        // A little weight at the top keeps the status bar and header readable
        // whatever drifts behind them.
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), endY = h * 0.18f), size = Size(w, h * 0.18f))
    }
}

private val CLEARISH = setOf(Mood.ClearDay, Mood.PartlyDay, Mood.ClearNight, Mood.PartlyNight)

private fun c(v: Long) = Color(0xFF000000 or v)

/** Sun altitude in degrees → zenith, middle, horizon. */
private val LADDER = listOf(
    -18f to Triple(c(0x040817), c(0x0A1534), c(0x172850)),
    -9f to Triple(c(0x0A1338), c(0x26305F), c(0x5D4A78)),
    -3f to Triple(c(0x1C2F6B), c(0x6B5A92), c(0xE07F6A)),
    2f to Triple(c(0x2C5596), c(0x8E7FA0), c(0xF2A66E)),
    9f to Triple(c(0x2766B0), c(0x6C9CC9), c(0xE3BF9C)),
    22f to Triple(c(0x1F68BA), c(0x5A9BD8), c(0xA6CBE6)),
    55f to Triple(c(0x155BB4), c(0x4390DA), c(0x93C6EE)),
)

private fun skyColours(info: SceneInfo): Triple<Color, Color, Color> {
    val a = info.sunAltitude.coerceIn(-18f, 55f)
    val i = LADDER.indexOfLast { it.first <= a }.coerceIn(0, LADDER.size - 2)
    val (a0, low) = LADDER[i]
    val (a1, high) = LADDER[i + 1]
    val f = (a - a0) / (a1 - a0)
    val base = Triple(lerpColor(low.first, high.first, f), lerpColor(low.second, high.second, f), lerpColor(low.third, high.third, f))
    val (grey, amount) = when (info.mood) {
        Mood.PartlyDay, Mood.PartlyNight -> Triple(c(0x47698A), c(0x7794AE), c(0xA9BBC8)) to 0.3f
        Mood.Overcast -> Triple(c(0x4C5D6D), c(0x6C7F90), c(0x93A2AE)) to 0.9f
        Mood.Fog -> Triple(c(0x67747E), c(0x86929A), c(0xA8B1B6)) to 0.94f
        Mood.Rain -> Triple(c(0x243646), c(0x3B5265), c(0x5E778A)) to 0.94f
        Mood.Thunder -> Triple(c(0x10121B), c(0x232637), c(0x454A60)) to 0.97f
        Mood.Snow -> Triple(c(0x4F6580), c(0x768CA5), c(0xA9BBCD)) to 0.92f
        else -> return base
    }
    // Night takes the light out of the grey too.
    val day = ((info.sunAltitude + 10f) / 18f).coerceIn(0.24f, 1f)
    fun dim(x: Color) = lerpColor(c(0x05080F), x, day)
    return Triple(
        lerpColor(base.first, dim(grey.first), amount),
        lerpColor(base.second, dim(grey.second), amount),
        lerpColor(base.third, dim(grey.third), amount),
    )
}

private fun lit(info: SceneInfo): Color = when {
    info.mood == Mood.Thunder -> c(0x565B72)
    info.night -> c(0x3B4A6B)
    info.mood == Mood.Rain -> c(0x8FA2B2)
    info.mood == Mood.Overcast || info.mood == Mood.Fog -> c(0xC3CDD5)
    info.sunAltitude < 7f -> c(0xFFD9BC)
    else -> Color.White
}

private fun shade(info: SceneInfo): Color = when {
    info.mood == Mood.Thunder -> c(0x1B1D2A)
    info.night -> c(0x141D33)
    info.mood == Mood.Rain -> c(0x41525F)
    info.mood == Mood.Overcast || info.mood == Mood.Fog -> c(0x73828F)
    info.sunAltitude < 7f -> c(0xA87F92)
    else -> c(0x9DB8D0)
}

/**
 * Three clouds, built from a few dozen soft puffs each and kept as bitmaps.
 * Drawing the puffs live would mean hundreds of gradients per frame.
 */
private fun cloudSprites(light: Color, dark: Color): List<ImageBitmap> = List(3) { kind ->
    val w = 640
    val h = 300
    val image = ImageBitmap(w, h)
    val canvas = GraphicsCanvas(image)
    val paint = Paint()
    fun puff(x: Float, y: Float, r: Float, colour: Color, alpha: Float) {
        paint.shader = RadialGradientShader(
            Offset(x, y), r,
            listOf(colour.copy(alpha = alpha), colour.copy(alpha = alpha * 0.72f), colour.copy(alpha = 0f)),
            listOf(0f, 0.5f, 1f),
        )
        canvas.drawRect(Rect(x - r, y - r, x + r, y + r), paint)
    }
    val count = 46
    // Underside first, sunlit tops last.
    for (pass in 0..2) for (i in 0 until count) {
        val u = hash(i, kind * 7 + 1)
        val arch = sin(u * PI.toFloat()).let { it * it * 0.55f + it * 0.45f }
        val bump = 0.7f + 0.5f * hash((u * 6).toInt(), kind + 20)
        val rise = arch * bump * hash(i, kind * 7 + 2)
        val r = 26f + arch * 52f * (0.6f + 0.4f * hash(i, kind + 40))
        val x = 70f + u * (w - 140f)
        val y = h * 0.74f - rise * h * 0.46f + pass * -7f + 8f
        val tone = (rise * 1.25f + pass * 0.22f).coerceIn(0f, 1f)
        puff(x, y.coerceIn(r, h - r), r, lerpColor(dark, light, tone), if (pass == 0) 0.34f else 0.3f)
    }
    image
}

private fun DrawScope.drawClouds(info: SceneInfo, sprites: List<ImageBitmap>, t: Float, scroll: Float) {
    val (count, alpha) = when (info.mood) {
        Mood.ClearDay, Mood.ClearNight -> 2 to 0.35f
        Mood.PartlyDay, Mood.PartlyNight -> 7 to 0.92f
        Mood.Fog -> 5 to 0.4f
        else -> 13 to 0.95f
    }
    val speed = 5f + info.windKmh.coerceAtMost(70f) * 0.35f
    val heavy = count > 10
    for (i in 0 until count) {
        val depth = (i + 1f) / count
        val scale = (0.7f + depth * 0.9f) * (0.8f + 0.5f * hash(i, 2)) * if (heavy) 1.5f else 1f
        val w = size.width * 0.72f * scale
        val h = w * 300f / 640f
        val span = size.width + w
        val x = fract(hash(i, 1) + t * speed * (0.4f + depth) / span * density / 3f) * span - w
        val lane = if (heavy) -0.06f + 0.34f * hash(i, 3) else 0.02f + 0.36f * hash(i, 3)
        val y = size.height * lane - scroll * (0.12f + depth * 0.3f) + wander(t * 0.25f, i.toFloat()) * 5f
        drawImage(
            sprites[i % sprites.size],
            dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize(w.toInt(), h.toInt()),
            alpha = alpha * (0.62f + 0.38f * depth),
        )
    }
}

private fun DrawScope.drawSun(at: Offset, altitude: Float, t: Float) {
    val low = (1f - altitude / 18f).coerceIn(0f, 1f)
    val core = lerpColor(Color(0xFFFFFBEB), Color(0xFFFFD9A0), low)
    val halo = lerpColor(Color(0xFFFFF0C2), Color(0xFFFF9C5A), low)
    val r = size.width * (0.085f + low * 0.02f)
    val breathe = 1f + 0.03f * sin(t * 0.8f)
    val wide = size.width * 0.95f * breathe
    drawCircle(Brush.radialGradient(0f to halo.copy(alpha = 0.55f), 0.25f to halo.copy(alpha = 0.22f), 1f to Color.Transparent, center = at, radius = wide), wide, at)
    // Long soft shafts, turning too slowly to notice until you look away.
    rotate(t * 1.6f, at) {
        for (i in 0 until 14) rotate(i * 360f / 14 + hash(i) * 14f, at) {
            val len = size.width * (0.42f + 0.38f * hash(i, 4)) * (1f + 0.08f * sin(t * 0.7f + i))
            val half = size.width * (0.012f + 0.03f * hash(i, 5))
            val shaft = Path().apply {
                moveTo(at.x, at.y); lineTo(at.x + len, at.y - half); lineTo(at.x + len, at.y + half); close()
            }
            drawPath(shaft, Brush.radialGradient(listOf(halo.copy(alpha = 0.2f), Color.Transparent), at, len))
        }
    }
    val ring = r * 2.1f * breathe
    drawCircle(Brush.radialGradient(0.42f to core.copy(alpha = 0.95f), 0.52f to core.copy(alpha = 0.4f), 1f to Color.Transparent, center = at, radius = ring), ring, at)
    drawCircle(core, r, at)
}

private fun DrawScope.drawMoon(at: Offset, phase: Float, sky: Color) {
    val r = size.width * 0.085f
    val lit = (1f - cos(phase * 2 * PI.toFloat())) / 2f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFBFD2FF).copy(alpha = 0.10f + 0.28f * lit), Color.Transparent), at, r * 6f), r * 6f, at)
    val disc = Path().apply { addOval(Rect(at, r)) }
    drawPath(disc, lerpColor(sky, Color(0xFF8FA3CC), 0.14f))
    // The terminator is half an ellipse; its width and side give the phase.
    val waxing = phase < 0.5f
    val half = Path().apply { addRect(if (waxing) Rect(at.x, at.y - r, at.x + r, at.y + r) else Rect(at.x - r, at.y - r, at.x, at.y + r)) }
    val semicircle = Path.combine(PathOperation.Intersect, disc, half)
    val k = kotlin.math.abs(cos(phase * 2 * PI.toFloat())) * r
    val bulge = Path().apply { addOval(Rect(at.x - k, at.y - r, at.x + k, at.y + r)) }
    val shape = Path.combine(if (lit < 0.5f) PathOperation.Difference else PathOperation.Union, semicircle, bulge)
    drawPath(shape, Brush.radialGradient(listOf(Color(0xFFFDFBF2), Color(0xFFDCE3F2)), at, r * 1.2f))
    // Maria, visible only on the lit part.
    for (i in 0 until 6) {
        val m = Path().apply {
            addOval(Rect(Offset(at.x + (hash(i, 8) - 0.5f) * r * 1.2f, at.y + (hash(i, 9) - 0.5f) * r * 1.2f), r * (0.1f + 0.16f * hash(i, 10))))
        }
        drawPath(Path.combine(PathOperation.Intersect, shape, m), Color(0xFF9AA8C4).copy(alpha = 0.28f))
    }
}

private fun DrawScope.drawStars(t: Float, strength: Float, scroll: Float) {
    for (i in 0 until 150) {
        val y = hash(i, 12).let { it * it } * size.height * 0.75f
        val bright = hash(i, 13)
        val twinkle = 0.72f + 0.28f * sin(t * (0.8f + 2.2f * hash(i, 14)) + i)
        val r = (0.35f + 1.0f * bright * bright) * density * 0.75f
        val at = Offset(hash(i, 11) * size.width, y - scroll * 0.06f * (0.4f + bright))
        val colour = when (i % 9) { 0 -> Color(0xFFFFE1BF); 4 -> Color(0xFFC4D6FF); else -> Color.White }
        val alpha = strength * twinkle * (0.35f + 0.65f * bright) * (1f - y / size.height)
        if (bright > 0.93f) drawCircle(colour, r * 3.2f, at, alpha = alpha * 0.14f)
        drawCircle(colour, r, at, alpha = alpha)
    }
}

private fun DrawScope.drawShootingStar(t: Float) {
    val cycle = 13f
    val n = (t / cycle).toInt()
    val p = fract(t / cycle) * cycle / 0.9f
    if (p > 1f) return
    val from = Offset(size.width * (0.35f + 0.6f * hash(n, 30)), size.height * (0.04f + 0.18f * hash(n, 31)))
    val travel = Offset(-size.width * 0.5f, size.height * 0.15f)
    val head = from + travel * p
    val tail = from + travel * max(0f, p - 0.28f)
    drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), tail, head), tail, head, 1.6f * density, StrokeCap.Round, alpha = 1f - p)
}

private fun DrawScope.drawRain(info: SceneInfo, t: Float) {
    val slant = (info.windKmh / 60f).coerceIn(0f, 1f) * 0.42f
    val count = (70 + 150 * info.intensity).toInt()
    val tint = Color(0xFFD6E8F7)
    for (i in 0 until count) {
        val depth = hash(i, 21)
        val length = size.height * (0.022f + 0.045f * depth)
        val fall = fract(hash(i, 22) + t * (0.75f + 0.8f * depth)) * (size.height * 1.15f) - size.height * 0.1f
        val x = hash(i, 23) * size.width * 1.4f - fall * slant
        val from = Offset(x, fall)
        val to = Offset(x - length * slant, fall + length)
        drawLine(
            Brush.linearGradient(listOf(tint.copy(alpha = 0f), tint.copy(alpha = 0.16f + 0.4f * depth)), from, to),
            from, to, (0.5f + 0.9f * depth) * density, StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawLightning(t: Float) {
    val cycle = 6.5f
    val n = (t / cycle).toInt()
    val p = fract(t / cycle) * cycle
    if (p > 0.95f) return
    // Two pulses, then a slow fade. Kept well below the rate and brightness
    // at which flashing becomes a hazard.
    val glow = when { p < 0.08f -> 1f; p < 0.18f -> 0.3f; p < 0.28f -> 0.85f; else -> 0.85f * (1f - (p - 0.28f) / 0.67f) }
    val x0 = size.width * (0.2f + 0.6f * hash(n, 41))
    val source = Offset(x0, size.height * 0.12f)
    drawRect(Color(0xFFC7CEFF), alpha = 0.10f * glow)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE1FF).copy(alpha = 0.5f * glow), Color.Transparent), source, size.width * 0.8f), size.width * 0.8f, source)
    val bolt = Path().apply { moveTo(source.x, source.y) }
    var x = source.x
    var y = source.y
    for (i in 1..11) {
        y += size.height * 0.031f
        x += (hash(n * 31 + i, 42) - 0.5f) * size.width * 0.15f
        bolt.lineTo(x, y)
        if (i == 4 || i == 7) {
            var bx = x
            var by = y
            bolt.moveTo(bx, by)
            for (k in 1..4) {
                by += size.height * 0.02f
                bx += (hash(n * 17 + i * 5 + k, 43) - if (i == 4) 0.15f else 0.85f) * size.width * 0.1f
                bolt.lineTo(bx, by)
            }
            bolt.moveTo(x, y)
        }
    }
    drawPath(bolt, Color(0xFFB9C4FF), alpha = 0.35f * glow, style = Stroke(7f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(bolt, Color.White, alpha = glow, style = Stroke(1.7f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawSnow(info: SceneInfo, t: Float) {
    val push = info.windKmh / 60f
    for (i in 0 until (90 + 90 * info.intensity).toInt()) {
        val depth = hash(i, 51)
        val fall = fract(hash(i, 52) + t * (0.035f + 0.075f * depth)) * size.height * 1.06f - size.height * 0.03f
        val sway = sin(t * (0.5f + depth) + i) * size.width * 0.03f
        val x = fract(hash(i, 53) + t * push * 0.05f * (0.4f + depth)) * size.width * 1.1f - size.width * 0.05f + sway
        val r = (0.8f + 2.6f * depth * depth) * density
        drawCircle(
            Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0.75f), Color.Transparent), Offset(x, fall), r * 1.25f),
            r * 1.25f, Offset(x, fall), alpha = 0.45f + 0.5f * depth,
        )
    }
}

private fun DrawScope.drawFog(sprites: List<ImageBitmap>, t: Float) {
    for (i in 0 until 7) {
        val w = size.width * (1.9f + hash(i, 61))
        val h = size.height * (0.16f + 0.1f * hash(i, 62))
        val x = sin(t * 0.055f * (0.6f + hash(i, 63)) + i * 1.7f) * size.width * 0.32f - w * 0.25f
        drawImage(
            sprites[i % 3], dstOffset = IntOffset(x.toInt(), (size.height * (0.12f + i * 0.09f)).toInt()),
            dstSize = IntSize(w.toInt(), h.toInt()), alpha = 0.5f, blendMode = BlendMode.SrcOver,
        )
    }
}
