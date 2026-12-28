package app.sereno.weather.design.scene

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalSettledAtmosphere
import app.sereno.weather.design.Mood
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A stage set in cut paper.
 *
 * Nothing here has a gradient: depth comes only from one sheet throwing a shadow
 * on the next. Clouds and sun hang from threads and swing, and each hill slides
 * at its own speed as the page scrolls.
 *
 * Every piece is cut once, when the set is built; a frame only moves them.
 */
@Composable
internal fun PaperScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    // Colours are not animated piece by piece: the whole set changes for another.
    Crossfade(LocalSettledAtmosphere.current to info, modifier, tween(700), label = "set") { (a, scene) ->
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val set = PaperSet(scene, a, size, density)
                onDrawBehind { with(set) { play(time.value, scroll()) } }
            },
        )
    }
}

private val fibre by lazy { ShaderBrush(ImageShader(paperTexture(), TileMode.Repeated, TileMode.Repeated)) }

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

private class PaperSet(private val info: SceneInfo, private val a: Atmosphere, private val size: Size, private val d: Float) {
    private val w = size.width
    private val h = size.height
    private val snowy = info.mood == Mood.Snow

    /** A picture of one piece, with the point it hangs or turns around at (0, 0). */
    private inner class Piece(area: Rect, draw: DrawScope.() -> Unit) {
        private val area = Rect(kotlin.math.floor(area.left), kotlin.math.floor(area.top), kotlin.math.ceil(area.right), kotlin.math.ceil(area.bottom))
        private val image = picture(this.area, d, block = draw)
        fun put(scope: DrawScope, at: Offset, degrees: Float = 0f, scale: Float = 1f, alpha: Float = 1f) = with(scope) {
            withTransform({
                translate(at.x, at.y)
                if (degrees != 0f) rotate(degrees, Offset.Zero)
                if (scale != 1f) scale(scale, scale, Offset.Zero)
            }) { drawImage(image, area.topLeft, alpha = alpha) }
        }
    }

    private fun piece(path: Path, colour: Color, lift: Float, edge: Boolean = true): Piece {
        val b = path.getBounds()
        val out = lift * 1.9f * d + 2 * d
        return Piece(Rect(b.left - 2 * d, b.top - 2 * d, b.right + out, b.bottom + out)) { cut(path, colour, lift, edge) }
    }

    private fun oval(at: Offset, r: Float) = Path().apply { addOval(Rect(at, r)) }

    // Two great arcs of lighter sky, like stacked mats behind a stage.
    private val slack = h * 0.1f
    private val sky = picture(Rect(0f, 0f, w, h + slack), d, opaque = true) {
        drawRect(a.skyTop, size = Size(w, h + slack + 1))
        cut(oval(Offset(w * 0.72f, h * 0.5f), w * 0.98f), lerpColor(a.skyTop, a.skyMid, 0.45f), 3f)
        cut(oval(Offset(w * 0.74f, h * 0.53f), w * 0.7f), lerpColor(a.skyTop, a.skyMid, 0.9f), 3f)
    }

    private val radius = w * 0.135f
    private val hasBody = info.mood in setOf(Mood.ClearDay, Mood.PartlyDay, Mood.ClearNight, Mood.PartlyNight)
    private val rays = if (!hasBody || info.night) null else piece(star(16, radius * 1.62f, radius * 1.16f), Color(0xFFF3A63B), 4f)
    private val body = when {
        !hasBody -> null
        !info.night -> piece(oval(Offset.Zero, radius), Color(0xFFFFD36B), 3f)
        else -> {
            val disc = oval(Offset.Zero, radius)
            val phase = info.moonPhase
            // A crescent, a gibbous or a full disc, on the correct side.
            val shift = (if (phase < 0.5f) -1 else 1) * radius * 2f * (1f - kotlin.math.abs(phase - 0.5f) * 2f).coerceIn(0.28f, 1f) * 1.05f
            val lit = Path.combine(PathOperation.Difference, disc, oval(Offset(shift, -radius * 0.08f), radius))
            Piece(Rect(Offset.Zero, radius + 10 * d)) {
                cut(disc, lerpColor(a.skyTop, a.skyMid, 0.5f), 2f)
                cut(lit, Color(0xFFFFEDBE), 4f)
            }
        }
    }

    private val cloudCount = when (info.mood) { Mood.ClearDay -> 2; Mood.ClearNight -> 1; Mood.PartlyDay, Mood.PartlyNight -> 4; else -> 7 }
    private val clouds = List(cloudCount) { i ->
        val base = when {
            info.mood == Mood.Thunder -> Color(0xFF55506E)
            info.night || a.dark -> Color(0xFF7583B8)
            info.mood == Mood.Rain -> Color(0xFFDCE5E8)
            else -> Color(0xFFFFFDF6)
        }
        val depth = (i + 1f) / cloudCount
        val width = w * (0.24f + 0.24f * hash(i, 71)) * (0.8f + 0.5f * depth)
        val scale = androidx.compose.ui.graphics.Matrix().apply { scale(width / 1000f, width / 1000f) }
        piece(Path().apply { addPath(unitCloud(i)); transform(scale) }, lerpColor(lerpColor(base, a.skyMid, 0.5f), base, depth), 3f + 3f * depth)
    }

    private val stars = if (!info.night) null else piece(star(4, 5.6f * d, 2f * d), Color(0xFFFFE9B0), 1.2f, edge = false)

    // --- Hills. Only the crest is a picture; everything under it is a plain rectangle.

    private fun swell(layer: Int, x: Float) = sin(x / w * (3.1f + layer * 0.7f) + layer * 1.9f) * h * 0.028f + sin(x / w * 7.3f + layer * 4.1f) * h * 0.008f
    private val crest = h * 0.036f
    private val hillColours = List(4) { layer ->
        val far = lerpColor(a.skyMid, a.skyLow, 0.35f)
        val near = if (snowy) a.skyLow else lerpColor(a.skyLow, Color(0xFF12313A), if (a.dark) 0.35f else 0.42f)
        lerpColor(far, near, layer / 3f)
    }
    private val hills = List(4) { layer ->
        val ridge = Path().apply {
            moveTo(-40f, crest * 3)
            var x = -40f
            while (x <= w + 40f) { lineTo(x, swell(layer, x)); x += 10f }
            lineTo(w + 40f, crest * 3)
            close()
        }
        Piece(Rect(0f, -crest - 2 * d, w, crest + 1)) { cut(ridge, hillColours[layer], 5f) }
    }
    private fun treeHeight(layer: Int) = h * (0.032f + 0.014f * layer) * 1.25f
    private val trees = List(4) { layer ->
        if (layer == 0) return@List null
        val colour = lerpColor(hillColours[layer], Color(0xFF0E2A2E), if (snowy) 0.55f else 0.28f)
        val tall = treeHeight(layer)
        Piece(Rect(-tall * 0.4f, -tall * 1.25f, tall * 0.4f + 5 * d, 2 * d)) {
            for (tier in 0..2) {
                val y = -tall * (0.2f + tier * 0.27f)
                val half = tall * (0.34f - tier * 0.075f)
                cut(Path().apply { moveTo(-half, y); lineTo(0f, y - tall * 0.46f); lineTo(half, y); close() }, if (snowy && tier == 2) Color(0xFFF7FBFF) else colour, 1.6f)
            }
        }
    }

    private val house = w * 0.085f
    private val glass = if (a.dark) Color(0xFFFFC64D) else Color(0xFF7FA9B8)
    private val cottage = Piece(Rect(-house * 0.7f, -house * 1.25f, house * 0.7f + 6 * d, 6 * d)) {
        val s = house
        cut(Path().apply { addRect(Rect(s * 0.2f, -s * 1.18f, s * 0.4f, -s * 0.7f)) }, Color(0xFF8C3B2A), 1.5f)
        cut(Path().apply { addRect(Rect(-s * 0.5f, -s * 0.66f, s * 0.5f, 0f)) }, Color(0xFFFFF2DA), 2f)
        cut(Path().apply { moveTo(-s * 0.66f, -s * 0.6f); lineTo(0f, -s * 1.15f); lineTo(s * 0.66f, -s * 0.6f); close() }, Color(0xFFD5502F), 2f)
        drawRect(glass, Offset(s * 0.06f, -s * 0.46f), Size(s * 0.25f, s * 0.25f))
        drawRect(Color(0xFF7A4A32), Offset(-s * 0.32f, -s * 0.42f), Size(s * 0.22f, s * 0.42f))
    }

    // --- What falls

    private val drops = if (info.mood != Mood.Rain && info.mood != Mood.Thunder) emptyList() else List(3) { shade ->
        val r = 5f * d
        val p = Path().apply {
            moveTo(0f, -r * 2.3f)
            cubicTo(r * 0.4f, -r, r, -r * 0.4f, r, r * 0.2f)
            cubicTo(r, r * 1.3f, -r, r * 1.3f, -r, r * 0.2f)
            cubicTo(-r, -r * 0.4f, -r * 0.4f, -r, 0f, -r * 2.3f)
            close()
        }
        piece(p, lerpColor(if (a.dark) Color(0xFF8DB9E8) else Color(0xFF3E7FA6), Color.White, 0.3f * (1f - shade / 2f)), 2.2f)
    }

    private val flake = if (!snowy) null else {
        val r = 12f * d
        Piece(Rect(Offset.Zero, r * 1.25f)) {
            for (pass in 0..1) for (k in 0 until 3) translate(if (pass == 0) d else 0f, if (pass == 0) 2 * d else 0f) {
                rotate(k * 60f, Offset.Zero) {
                    val ink = if (pass == 0) Color(0xFF14101F).copy(alpha = 0.12f) else Color.White
                    drawLine(ink, Offset(-r, 0f), Offset(r, 0f), r * 0.17f, StrokeCap.Round)
                    for (s in listOf(-1f, 1f)) {
                        val b = s * r * 0.55f
                        drawLine(ink, Offset(b, 0f), Offset(b + s * r * 0.26f, -r * 0.26f), r * 0.13f, StrokeCap.Round)
                        drawLine(ink, Offset(b, 0f), Offset(b + s * r * 0.26f, r * 0.26f), r * 0.13f, StrokeCap.Round)
                    }
                }
            }
        }
    }

    private val banks = if (info.mood != Mood.Fog) emptyList() else List(5) { i ->
        val tall = h * 0.035f
        val from = i % 2 * w * 0.3f - w * 0.1f
        piece(Path().apply { addRoundRect(RoundRect(Rect(from, 0f, w * (0.75f + 0.1f * i), tall), CornerRadius(tall / 2))) }, lerpColor(a.skyMid, Color.White, if (a.dark) 0.18f else 0.6f), 4f)
    }

    private val bolt = if (info.mood != Mood.Thunder) null else {
        val s = w * 0.17f
        piece(
            Path().apply {
                moveTo(s * 0.2f, 0f); lineTo(-s * 0.5f, s * 1.1f); lineTo(-s * 0.05f, s * 1.1f)
                lineTo(-s * 0.3f, s * 2.1f); lineTo(s * 0.6f, s * 0.8f); lineTo(s * 0.12f, s * 0.8f)
                lineTo(s * 0.5f, 0f); close()
            },
            Color(0xFFFFC93D), 6f,
        )
    }

    // --- A frame

    fun DrawScope.play(t: Float, scroll: Float) {
        drawImage(sky, Offset(0f, -min(scroll * 0.12f, slack)))
        stars?.let { s ->
            for (i in 0 until 26) s.put(this, Offset(hash(i, 101) * w, hash(i, 102) * h * 0.42f), sin(t * 0.9f + i) * 16f, (2.2f + 3.4f * hash(i, 103)) / 5.6f)
        }
        body?.let { b ->
            val at = Offset(w * (0.2f + 0.6f * info.progress), h * 0.225f - scroll * 0.3f)
            rotate(sin(t * 0.8f) * 2.2f, Offset(at.x, -h * 0.2f)) {
                thread(at.x, at.y - radius)
                rays?.put(this, at, t * 4f)
                b.put(this, at)
            }
        }
        for (i in 0 until cloudCount) {
            val depth = (i + 1f) / cloudCount
            val x = w * fract(0.12f + i * 0.39f + hash(i, 73) * 0.12f + t * 0.0022f * (0.5f + depth))
            val y = h * (0.09f + 0.30f * hash(i, 74)) - scroll * (0.2f + 0.3f * depth)
            val swing = sin(t * (0.7f + 0.3f * hash(i, 75)) + i * 2.1f) * (1.6f + info.windKmh * 0.05f)
            rotate(swing, Offset(x, -h * 0.15f)) { thread(x, y); clouds[i].put(this, Offset(x, y)) }
        }
        if (drops.isNotEmpty()) for (i in 0 until (26 + 34 * info.intensity).toInt()) {
            val depth = hash(i, 111)
            val at = Offset(hash(i, 113) * w + sin(t * 2f + i) * 3f * d, fract(hash(i, 112) + t * (0.24f + 0.2f * depth)) * h * 0.95f - h * 0.05f)
            drops[(depth * 2.99f).toInt()].put(this, at, sin(t * 3f + i) * 9f, (2.4f + 2.6f * depth) / 5f)
        }
        flake?.let { f ->
            for (i in 0 until 34) {
                val depth = hash(i, 121)
                val at = Offset(hash(i, 123) * w + sin(t * 0.8f + i) * 14f * d, fract(hash(i, 122) + t * (0.035f + 0.04f * depth)) * h * 1.05f - h * 0.03f)
                f.put(this, at, t * (12f + 22f * hash(i, 124)) * (if (i % 2 == 0) 1 else -1), (4f + 8f * depth) / 12f)
            }
        }
        for (layer in 0 until 4) hill(layer, h * (0.43f + 0.075f * layer) - scroll * (0.28f + 0.17f * layer), t)
        banks.forEachIndexed { i, b -> b.put(this, Offset(sin(t * 0.18f + i * 1.9f) * w * 0.16f, h * (0.30f + 0.08f * i))) }
        bolt?.let { b ->
            // Lowered on its thread, held, whisked away.
            val p = fract(t / 5f)
            val drop = when { p < 0.08f -> p / 0.08f; p < 0.5f -> 1f; p < 0.58f -> 1f - (p - 0.5f) / 0.08f; else -> 0f }
            if (drop > 0f) translate(0f, -(1f - drop) * h * 0.45f) {
                val at = Offset(w * 0.3f, h * 0.2f - scroll * 0.4f)
                rotate(sin(t * 7f) * 3f, Offset(at.x, -h * 0.1f)) { thread(at.x, at.y); b.put(this, at) }
            }
        }
        drawRect(fibre, alpha = 0.5f)
    }

    private fun DrawScope.thread(x: Float, to: Float) = drawLine(a.ink, Offset(x, -20f), Offset(x, to), 0.7f * d, alpha = 0.35f)

    private fun DrawScope.hill(layer: Int, top: Float, t: Float) {
        if (top - crest > h || top + h < 0 && layer < 3) return
        trees[layer]?.let { tree ->
            for (i in 0 until 4 + layer) {
                val x = w * fract(hash(i, 80 + layer) + 0.13f * i)
                if (layer == 2 && x > w * 0.68f && x < w * 0.93f) continue
                val scale = (0.75f + 0.5f * hash(i, 90 + layer)) / 1.25f
                val sway = sin(t * 1.3f + i + layer) * (0.8f + info.windKmh * 0.07f).coerceAtMost(7f)
                tree.put(this, Offset(x, top + swell(layer, x) + treeHeight(layer) * scale * 0.12f), sway, scale)
            }
        }
        if (layer == 2) {
            val at = Offset(w * 0.79f, top + swell(2, w * 0.79f) + house * 0.2f)
            // Smoke: rings of paper drifting off.
            for (i in 0 until 4) {
                val p = fract(t * 0.13f + i / 4f)
                drawCircle(Color.White, house * (0.07f + 0.14f * p), at + Offset(house * 0.3f + sin(t + i) * house * 0.1f + p * house * 0.6f, -house * (1.2f + 1.5f * p)), alpha = 0.7f * (1f - p))
            }
            cottage.put(this, at)
            if (a.dark) drawCircle(glass, house * 0.42f, at + Offset(house * 0.18f, -house * 0.34f), alpha = 0.16f + 0.05f * sin(t * 5f))
        }
        val y = kotlin.math.round(top)
        hills[layer].put(this, Offset(0f, y))
        // The next hill covers what lies further down.
        val under = y + kotlin.math.ceil(crest + 1) - 1
        val depth = if (layer == 3) h - under else min(h - under, h * 0.075f + crest * 2 + 1)
        if (depth > 0) drawRect(hillColours[layer], Offset(0f, under), Size(w, depth))
    }
}

/** A star of [points] points around the origin. */
private fun star(points: Int, outer: Float, inner: Float) = Path().apply {
    for (i in 0 until points * 2) {
        val angle = i * PI.toFloat() / points - PI.toFloat() / 2
        val reach = if (i % 2 == 0) outer else inner
        if (i == 0) moveTo(cos(angle) * reach, sin(angle) * reach) else lineTo(cos(angle) * reach, sin(angle) * reach)
    }
    close()
}

/** A cloud silhouette from overlapping discs over a flat base. */
private fun cloudPath(cx: Float, cy: Float, w: Float, kind: Int): Path {
    var out = Path().apply { addRoundRect(RoundRect(Rect(cx - w * 0.5f, cy, cx + w * 0.5f, cy + w * 0.2f), CornerRadius(w * 0.1f))) }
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
private fun unitCloud(kind: Int) = clouds.getOrPut(kind % 3) { cloudPath(0f, 0f, 1000f, kind) }
