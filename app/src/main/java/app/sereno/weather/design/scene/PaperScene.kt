package app.sereno.weather.design.scene

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A stage set in cut paper.
 *
 * Nothing here has a gradient: depth comes only from one sheet throwing a shadow
 * on the next. Clouds and sun hang from threads and swing, and each hill slides
 * at its own speed as the page scrolls.
 */
@Composable
internal fun PaperScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    val a = Sereno.atmosphere
    val fibre = remember { paperTexture() }
    Canvas(modifier) {
        val t = time.value
        val offset = scroll()
        drawRect(a.skyTop)
        // Two great arcs of lighter sky, like stacked mats behind a stage.
        cut(Path().apply { addOval(Rect(Offset(size.width * 0.72f, size.height * 0.5f - offset * 0.1f), size.width * 0.98f)) }, lerpColor(a.skyTop, a.skyMid, 0.45f), 3f)
        cut(Path().apply { addOval(Rect(Offset(size.width * 0.74f, size.height * 0.53f - offset * 0.14f), size.width * 0.7f)) }, lerpColor(a.skyTop, a.skyMid, 0.9f), 3f)

        if (info.night) paperStars(t, a)
        hangingBody(info, a, t, offset)
        hangingClouds(info, a, t, offset)
        when (info.mood) {
            Mood.Rain, Mood.Thunder -> paperRain(info, a, t)
            Mood.Snow -> paperSnow(t)
            else -> Unit
        }
        hills(info, a, t, offset)
        if (info.mood == Mood.Fog) paperFog(a, t)
        if (info.mood == Mood.Thunder) paperBolt(a, t, offset)
        drawRect(ShaderBrush(ImageShader(fibre, TileMode.Repeated, TileMode.Repeated)), alpha = 0.5f)
    }
}

/** A piece of paper: its shadow in three soft steps, then the sheet, then a lit edge. */
internal fun DrawScope.cut(path: Path, colour: Color, lift: Float = 4f, edge: Boolean = true) {
    val d = density
    for (i in 3 downTo 1) translate(lift * 0.28f * i * d, lift * 0.62f * i * d) {
        drawPath(path, Color(0xFF14101F), alpha = 0.085f)
    }
    drawPath(path, colour)
    if (edge) drawPath(path, Color.White, alpha = 0.16f, style = Stroke(0.8f * d, join = StrokeJoin.Round))
}

private fun paperTexture(): ImageBitmap {
    val side = 128
    val random = java.util.Random(7)
    val pixels = IntArray(side * side) {
        val v = random.nextGaussian()
        val alpha = (kotlin.math.abs(v) * 9).toInt().coerceAtMost(34)
        if (v > 0) (alpha shl 24) or 0xFFFFFF else (alpha shl 24)
    }
    return android.graphics.Bitmap.createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.thread(x: Float, to: Float, a: Atmosphere) =
    drawLine(a.ink, Offset(x, -20f), Offset(x, to), 0.7f * density, alpha = 0.35f)

private fun DrawScope.hangingBody(info: SceneInfo, a: Atmosphere, t: Float, scroll: Float) {
    if (info.mood !in setOf(Mood.ClearDay, Mood.PartlyDay, Mood.ClearNight, Mood.PartlyNight)) return
    val r = size.width * 0.135f
    val at = Offset(size.width * (0.2f + 0.6f * info.progress), size.height * 0.225f - scroll * 0.3f)
    rotate(sin(t * 0.8f) * 2.2f, Offset(at.x, -size.height * 0.2f)) {
        thread(at.x, at.y - r, a)
        if (!info.night) {
            val spikes = Path()
            val n = 16
            for (i in 0 until n * 2) {
                val angle = i * PI.toFloat() / n + t * 0.07f
                val reach = if (i % 2 == 0) r * 1.62f else r * 1.16f
                val p = Offset(at.x + cos(angle) * reach, at.y + sin(angle) * reach)
                if (i == 0) spikes.moveTo(p.x, p.y) else spikes.lineTo(p.x, p.y)
            }
            spikes.close()
            cut(spikes, Color(0xFFF3A63B), 4f)
            cut(Path().apply { addOval(Rect(at, r)) }, Color(0xFFFFD36B), 3f)
        } else {
            val disc = Path().apply { addOval(Rect(at, r)) }
            val phase = info.moonPhase
            // A crescent, a gibbous or a full disc, on the correct side.
            val shift = (if (phase < 0.5f) -1 else 1) * r * 2f * (1f - kotlin.math.abs(phase - 0.5f) * 2f).coerceIn(0.28f, 1f) * 1.05f
            val bite = Path().apply { addOval(Rect(Offset(at.x + shift, at.y - r * 0.08f), r)) }
            cut(disc, lerpColor(a.skyTop, a.skyMid, 0.5f), 2f)
            cut(Path.combine(PathOperation.Difference, disc, bite), Color(0xFFFFEDBE), 4f)
        }
    }
}

/** A cloud silhouette from overlapping discs over a flat base. */
private fun cloudPath(cx: Float, cy: Float, w: Float, kind: Int): Path {
    var out = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(cx - w * 0.5f, cy, cx + w * 0.5f, cy + w * 0.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f)))
    }
    val lobes = listOf(
        listOf(-0.28f to 0.15f, -0.02f to 0.22f, 0.26f to 0.14f),
        listOf(-0.2f to 0.2f, 0.12f to 0.17f, 0.33f to 0.11f),
        listOf(-0.32f to 0.11f, -0.08f to 0.17f, 0.18f to 0.21f),
    )[kind % 3]
    lobes.forEach { (x, r) ->
        val lobe = Path().apply { addOval(Rect(Offset(cx + x * w, cy + w * 0.06f - r * w * 0.25f), r * w)) }
        // Trim to the base so the cloud sits flat.
        val trimmed = Path.combine(PathOperation.Intersect, lobe, Path().apply { addRect(Rect(cx - w, cy - w, cx + w, cy + w * 0.2f)) })
        out = Path.combine(PathOperation.Union, out, trimmed)
    }
    return out
}

private val clouds = HashMap<Int, Path>()
private fun unitCloud(kind: Int) = clouds.getOrPut(kind) { cloudPath(0f, 0f, 1000f, kind) }

private fun DrawScope.hangingClouds(info: SceneInfo, a: Atmosphere, t: Float, scroll: Float) {
    val count = when (info.mood) { Mood.ClearDay -> 2; Mood.ClearNight -> 1; Mood.PartlyDay, Mood.PartlyNight -> 4; else -> 7 }
    val base = when {
        info.mood == Mood.Thunder -> Color(0xFF55506E)
        info.night || a.dark -> Color(0xFF7583B8)
        info.mood == Mood.Rain -> Color(0xFFDCE5E8)
        else -> Color(0xFFFFFDF6)
    }
    for (i in 0 until count) {
        val depth = (i + 1f) / count
        val w = size.width * (0.24f + 0.24f * hash(i, 71)) * (0.8f + 0.5f * depth)
        val x = size.width * fract(0.12f + i * 0.39f + hash(i, 73) * 0.12f + t * 0.0022f * (0.5f + depth))
        val y = size.height * (0.09f + 0.30f * hash(i, 74)) - scroll * (0.2f + 0.3f * depth)
        val swing = sin(t * (0.7f + 0.3f * hash(i, 75)) + i * 2.1f) * (1.6f + info.windKmh * 0.05f)
        rotate(swing, Offset(x, -size.height * 0.15f)) {
            thread(x, y, a)
            translate(x, y) {
                val s = w / 1000f
                val m = androidx.compose.ui.graphics.Matrix().apply { scale(s, s) }
                val p = Path().apply { addPath(unitCloud(i)); transform(m) }
                cut(p, lerpColor(lerpColor(base, a.skyMid, 0.5f), base, depth), 3f + 3f * depth)
            }
        }
    }
}

private fun DrawScope.hills(info: SceneInfo, a: Atmosphere, t: Float, scroll: Float) {
    val snowy = info.mood == Mood.Snow
    val far = lerpColor(a.skyMid, a.skyLow, 0.35f)
    val near = if (snowy) a.skyLow else lerpColor(a.skyLow, Color(0xFF12313A), if (a.dark) 0.35f else 0.42f)
    for (layer in 0 until 4) {
        val f = layer / 3f
        val top = size.height * (0.43f + 0.075f * layer) - scroll * (0.28f + 0.17f * layer)
        val colour = lerpColor(far, near, f)
        fun ridge(x: Float) = top + sin(x / size.width * (3.1f + layer * 0.7f) + layer * 1.9f) * size.height * 0.028f +
            sin(x / size.width * 7.3f + layer * 4.1f) * size.height * 0.008f
        if (layer >= 1) trees(layer, ::ridge, lerpColor(colour, Color(0xFF0E2A2E), if (snowy) 0.55f else 0.28f), info, t, snowy)
        if (layer == 2) cottage(size.width * 0.79f, ridge(size.width * 0.79f), a, t)
        val p = Path().apply {
            moveTo(-40f, size.height * 1.3f)
            var x = -40f
            while (x <= size.width + 40f) { lineTo(x, ridge(x)); x += 14f }
            lineTo(size.width + 40f, size.height * 1.3f)
            close()
        }
        cut(p, colour, 5f)
    }
}

private fun DrawScope.trees(layer: Int, ridge: (Float) -> Float, colour: Color, info: SceneInfo, t: Float, snowy: Boolean) {
    for (i in 0 until 4 + layer) {
        val x = size.width * fract(hash(i, 80 + layer) + 0.13f * i)
        if (layer == 2 && x > size.width * 0.68f && x < size.width * 0.93f) continue
        val h = size.height * (0.032f + 0.014f * layer) * (0.75f + 0.5f * hash(i, 90 + layer))
        val base = ridge(x) + h * 0.12f
        val sway = sin(t * 1.3f + i + layer) * (0.8f + info.windKmh * 0.07f).coerceAtMost(7f)
        rotate(sway, Offset(x, base)) {
            for (tier in 0..2) {
                val y = base - h * (0.2f + tier * 0.27f)
                val w = h * (0.34f - tier * 0.075f)
                val p = Path().apply { moveTo(x - w, y); lineTo(x, y - h * 0.46f); lineTo(x + w, y); close() }
                cut(p, if (snowy && tier == 2) Color(0xFFF7FBFF) else colour, 1.6f)
            }
        }
    }
}

private fun DrawScope.cottage(x: Float, ground: Float, a: Atmosphere, t: Float) {
    val w = size.width * 0.085f
    val y = ground + w * 0.2f
    // Smoke: rings of paper drifting off.
    for (i in 0 until 4) {
        val p = fract(t * 0.13f + i / 4f)
        drawCircle(Color.White, w * (0.07f + 0.14f * p), Offset(x + w * 0.3f + sin(t + i) * w * 0.1f + p * w * 0.6f, y - w * (1.2f + 1.5f * p)), alpha = 0.7f * (1f - p))
    }
    cut(Path().apply { addRect(Rect(x + w * 0.2f, y - w * 1.18f, x + w * 0.4f, y - w * 0.7f)) }, Color(0xFF8C3B2A), 1.5f)
    cut(Path().apply { addRect(Rect(x - w * 0.5f, y - w * 0.66f, x + w * 0.5f, y)) }, Color(0xFFFFF2DA), 2f)
    cut(Path().apply { moveTo(x - w * 0.66f, y - w * 0.6f); lineTo(x, y - w * 1.15f); lineTo(x + w * 0.66f, y - w * 0.6f); close() }, Color(0xFFD5502F), 2f)
    val window = if (a.dark) Color(0xFFFFC64D) else Color(0xFF7FA9B8)
    if (a.dark) drawCircle(window, w * 0.42f, Offset(x + w * 0.18f, y - w * 0.34f), alpha = 0.16f + 0.05f * sin(t * 5f))
    drawRect(window, Offset(x + w * 0.06f, y - w * 0.46f), Size(w * 0.25f, w * 0.25f))
    drawRect(Color(0xFF7A4A32), Offset(x - w * 0.32f, y - w * 0.42f), Size(w * 0.22f, w * 0.42f))
}

private fun DrawScope.paperStars(t: Float, a: Atmosphere) {
    for (i in 0 until 26) {
        val at = Offset(hash(i, 101) * size.width, hash(i, 102) * size.height * 0.42f)
        val r = (2.2f + 3.4f * hash(i, 103)) * density
        rotate(sin(t * 0.9f + i) * 16f, at) {
            val p = Path()
            for (k in 0 until 8) {
                val ang = k * PI.toFloat() / 4 - PI.toFloat() / 2
                val reach = if (k % 2 == 0) r else r * 0.36f
                val q = Offset(at.x + cos(ang) * reach, at.y + sin(ang) * reach)
                if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
            }
            p.close()
            cut(p, Color(0xFFFFE9B0), 1.2f, edge = false)
        }
    }
}

private fun DrawScope.paperRain(info: SceneInfo, a: Atmosphere, t: Float) {
    val colour = if (a.dark) Color(0xFF8DB9E8) else Color(0xFF3E7FA6)
    for (i in 0 until (26 + 34 * info.intensity).toInt()) {
        val depth = hash(i, 111)
        val y = fract(hash(i, 112) + t * (0.24f + 0.2f * depth)) * size.height * 0.95f - size.height * 0.05f
        val x = hash(i, 113) * size.width + sin(t * 2f + i) * 3f * density
        val r = (2.4f + 2.6f * depth) * density
        rotate(sin(t * 3f + i) * 9f, Offset(x, y)) {
            val p = Path().apply {
                moveTo(x, y - r * 2.3f)
                cubicTo(x + r * 0.4f, y - r, x + r, y - r * 0.4f, x + r, y + r * 0.2f)
                cubicTo(x + r, y + r * 1.3f, x - r, y + r * 1.3f, x - r, y + r * 0.2f)
                cubicTo(x - r, y - r * 0.4f, x - r * 0.4f, y - r, x, y - r * 2.3f)
                close()
            }
            cut(p, lerpColor(colour, Color.White, 0.3f * (1f - depth)), 1.6f)
        }
    }
}

private fun DrawScope.paperSnow(t: Float) {
    for (i in 0 until 34) {
        val depth = hash(i, 121)
        val y = fract(hash(i, 122) + t * (0.035f + 0.04f * depth)) * size.height * 1.05f - size.height * 0.03f
        val x = hash(i, 123) * size.width + sin(t * 0.8f + i) * 14f * density
        val r = (4f + 8f * depth) * density
        rotate(t * (12f + 22f * hash(i, 124)) * (if (i % 2 == 0) 1 else -1), Offset(x, y)) {
            for (pass in 0..1) for (k in 0 until 3) rotate(k * 60f, Offset(x, y)) {
                val shadow = pass == 0
                val o = if (shadow) Offset(density, 2f * density) else Offset.Zero
                val ink = if (shadow) Color(0xFF14101F) else Color.White
                val al = if (shadow) 0.12f else 1f
                drawLine(ink, Offset(x - r, y) + o, Offset(x + r, y) + o, r * 0.17f, StrokeCap.Round, alpha = al)
                for (s in listOf(-1f, 1f)) {
                    val b = x + s * r * 0.55f
                    drawLine(ink, Offset(b, y) + o, Offset(b + s * r * 0.26f, y - r * 0.26f) + o, r * 0.13f, StrokeCap.Round, alpha = al)
                    drawLine(ink, Offset(b, y) + o, Offset(b + s * r * 0.26f, y + r * 0.26f) + o, r * 0.13f, StrokeCap.Round, alpha = al)
                }
            }
        }
    }
}

private fun DrawScope.paperFog(a: Atmosphere, t: Float) {
    for (i in 0 until 5) {
        val y = size.height * (0.30f + 0.08f * i)
        val x = sin(t * 0.18f + i * 1.9f) * size.width * 0.16f
        val h = size.height * 0.035f
        val p = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(x - size.width * 0.1f + i % 2 * size.width * 0.3f, y, x + size.width * (0.75f + 0.1f * i), y + h), androidx.compose.ui.geometry.CornerRadius(h / 2)))
        }
        cut(p, lerpColor(a.skyMid, Color.White, if (a.dark) 0.18f else 0.6f), 4f)
    }
}

private fun DrawScope.paperBolt(a: Atmosphere, t: Float, scroll: Float) {
    val x = size.width * 0.3f
    val y = size.height * 0.2f - scroll * 0.4f
    val s = size.width * 0.17f
    // Lowered on its thread, held, whisked away.
    val p = fract(t / 5f)
    val drop = when { p < 0.08f -> p / 0.08f; p < 0.5f -> 1f; p < 0.58f -> 1f - (p - 0.5f) / 0.08f; else -> 0f }
    if (drop <= 0f) return
    translate(0f, -(1f - drop) * size.height * 0.45f) {
        rotate(sin(t * 7f) * 3f, Offset(x, -size.height * 0.1f)) {
            thread(x, y, a)
            val b = Path().apply {
                moveTo(x + s * 0.2f, y); lineTo(x - s * 0.5f, y + s * 1.1f); lineTo(x - s * 0.05f, y + s * 1.1f)
                lineTo(x - s * 0.3f, y + s * 2.1f); lineTo(x + s * 0.6f, y + s * 0.8f); lineTo(x + s * 0.12f, y + s * 0.8f)
                lineTo(x + s * 0.5f, y); close()
            }
            cut(b, Color(0xFFFFC93D), 6f)
        }
    }
}
