package app.sereno.weather.design.scene

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalSettledAtmosphere
import app.sereno.weather.design.Mood
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.lerpColor
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A side-scroller that never ends.
 *
 * Everything is drawn at its true size of one pixel per cell and enlarged without
 * smoothing, so nothing can fall between two cells and the whole level weighs
 * less than a single photograph.
 */
@Composable
internal fun PixelScene(info: SceneInfo, modifier: Modifier, scroll: () -> Float) {
    val time = LocalAmbient.current
    val a = LocalSettledAtmosphere.current
    Spacer(
        modifier.drawWithCache {
            val level = Level(info, a, size)
            onDrawBehind { with(level) { play(time.value, scroll()) } }
        },
    )
}

/** Turns rows of letters into a sprite; a space is see-through. */
private fun sprite(rows: List<String>, colours: Map<Char, Long>): ImageBitmap {
    val w = rows.maxOf { it.length }
    val pixels = IntArray(w * rows.size) { i -> rows[i / w].getOrNull(i % w)?.let { colours[it]?.toInt() } ?: 0 }
    return Bitmap.createBitmap(pixels, w, rows.size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private val HERO = mapOf('k' to 0xFF2A1A30, 'r' to 0xFFE0402E, 'd' to 0xFFA82424, 's' to 0xFFFFCFA0, 'b' to 0xFF3560C8, 'n' to 0xFF1E3A86, 'h' to 0xFF6A3A20, 'w' to 0xFFFFFFFF, 'y' to 0xFFFFD63A)
private val HERO_BODY = listOf(
    "   rrrrr    ",
    "  rrrrrrr   ",
    "  dddddddd  ",
    "  hssksk    ",
    " hhssssss   ",
    "  hsssss    ",
    "   ysyys    ",
    "  yyyyyyy   ",
    " bbyyyybb   ",
    " bbbbbbbs   ",
    " sbbbbbb    ",
    "  bbbbbb    ",
)
private val STEPS = listOf(
    listOf("  nnn nnn   ", " nnn   nnn  ", " kk     kk  "),
    listOf("  nnnnnn    ", "   nnnn     ", "   kkkk     "),
)
private val UMBRELLA = listOf(
    "      k       ",
    "    rrrrr     ",
    "  rrwwrwwrr   ",
    " rrwwwrwwwrr  ",
    "rrrrrrrrrrrrr ",
    "r  r  k  r  r ",
    "      k       ",
    "      k       ",
    "      k       ",
)
private val DOG = listOf(
    listOf("         oo ", "o       okoo", " o oooooooo ", "  ooooooow  ", "  oo   oo   ", "  o     o   "),
    listOf("         oo ", " o      okoo", " o oooooooo ", "  ooooooow  ", "   oo oo    ", "   o   o    "),
)
private val TREE = listOf(
    "     gggg     ", "   ggllgggg   ", "  glllggggdg  ", " gglllgggggdg ", " glllggggggdd ", "gglllgggggggdg", "ggglggggggdddg",
    " gggggggggddd ", " dggggggddddd ", "  dddggddddd  ", "    ddttdd    ", "      ttk     ", "      ttk     ", "      ttk     ", "     tttkk    ",
)
private val HOUSE = listOf(
    "           cc       ", "     rrrrrrccrr     ", "    rrrrrrrccrrrr   ", "   rrerrrrerrrrerr  ", "  rrrrrrrrrrrrrrrrr ", " rrrrerrrrrerrrrerrr",
    " kkkkkkkkkkkkkkkkkk ", "  wwwwwwwwwwwwwwww  ", "  wkkkkwwwwwwkkkkw  ", "  wkiikwwwwwwkiikw  ", "  wkiikwkkkkwkiikw  ", "  wkkkkwkttkwkkkkw  ", "  wwwwwwkttkwwwwww  ", "  wwwwwwktykwwwwww  ", "  vvvvvvkttkvvvvvv  ",
)

private class Level(private val info: SceneInfo, private val a: Atmosphere, size: Size) {
    /** One cell on screen. Whole pixels only, or the grid would shimmer. */
    private val cell = (size.width / 152f).roundToInt().coerceAtLeast(1)
    private val w = size.width.toInt() / cell + 1
    private val h = size.height.toInt() / cell + 1
    private val night = info.night || a.panelDark
    private val snowy = info.mood == Mood.Snow
    private val wet = info.mood == Mood.Rain || info.mood == Mood.Thunder
    private val dim = if (night) 0.45f else if (info.mood in setOf(Mood.ClearDay, Mood.PartlyDay, Mood.Snow)) 0f else 0.18f
    private fun tone(argb: Long) = lerpColor(Color(argb), a.skyTop, dim)
    private fun map(vararg p: Pair<Char, Long>) = p.associate { (k, v) -> k to (tone(v).toArgb().toLong() and 0xFFFFFFFF) }

    private fun paint(width: Int, height: Int, at: (Int, Int) -> Int): ImageBitmap =
        Bitmap.createBitmap(IntArray(width * height) { at(it % width, it / width) }, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

    private val order = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    private val floor = (h * 0.545f).toInt()

    /** Five colours and a dither pattern, where a newer machine would have a gradient. */
    private val sky = run {
        val ramp = List(6) { i -> val f = i / 5f; (if (f < 0.5f) lerpColor(a.skyTop, a.skyMid, f * 2) else lerpColor(a.skyMid, a.skyLow, f * 2 - 1)).toArgb() }
        paint(w, h) { x, y ->
            val v = (y.toFloat() / floor).coerceIn(0f, 1f) * 5f
            val i = v.toInt().coerceAtMost(4)
            ramp[if ((v - i) * 16 > order[y % 4 * 4 + x % 4]) i + 1 else i]
        }
    }

    private val loop = 192
    private fun range(seed: Int, tall: Int, rough: Float, top: Color, body: Color, shade: Color, cap: Color? = null): ImageBitmap {
        fun crest(x: Int): Int {
            val f = x * 6.28318f / loop
            val v = sin(f * 2 + seed) * 0.42f + sin(f * 5 + seed * 2.3f) * 0.3f * rough + sin(f * 11 + seed) * 0.16f * rough
            return (tall * (0.42f - 0.36f * v)).toInt()
        }
        return paint(loop, tall) { x, y ->
            val c = crest(x)
            when {
                y < c -> 0
                cap != null && y < c + 4 + x * 7 % 3 -> cap.toArgb()
                y < c + 2 -> top.toArgb()
                (x + y * 2 + seed) % 23 < 3 && y % 7 < 2 -> shade.toArgb()
                else -> body.toArgb()
            }
        }
    }

    private val far = lerpColor(a.skyLow, tone(0xFF5A78B8), 0.55f)
    private val mountains = range(1, 44, 1.6f, lerpColor(far, Color.White, 0.25f), far, lerpColor(far, Color.Black, 0.08f), if (night) lerpColor(far, Color.White, 0.35f) else Color.White)
    private val grass = if (snowy) tone(0xFFE8F2FC) else tone(0xFF58B848)
    private val hills = range(4, 34, 0.5f, lerpColor(grass, Color.White, 0.25f), lerpColor(grass, a.skyMid, 0.35f), lerpColor(grass, a.skyMid, 0.48f))

    /** Turf over earth with stones in it. */
    private val ground = run {
        val earth = tone(0xFFB06A38); val deep = tone(0xFF8A4C2A); val stone = tone(0xFFD09A60); val blade = lerpColor(grass, Color.Black, 0.22f); val light = lerpColor(grass, Color.White, 0.3f)
        paint(16, 24) { x, y ->
            val hang = 4 + (x * 5 + 3) % 7 / 3
            when {
                y == 0 -> light
                y < hang -> grass
                y == hang -> blade
                y % 12 == 11 || (x + y / 12 * 8) % 16 == 0 -> deep
                (x * 7 + y * 13) % 31 == 0 -> stone
                else -> earth
            }.toArgb()
        }
    }
    private val under = tone(0xFF8A4C2A)

    private val tree = sprite(TREE, if (snowy) map('g' to 0xFFF2F8FF, 'l' to 0xFFFFFFFF, 'd' to 0xFF7FA8B8, 't' to 0xFF8A5630, 'k' to 0xFF5A3420) else map('g' to 0xFF3C9C40, 'l' to 0xFF7CD05C, 'd' to 0xFF226E38, 't' to 0xFF8A5630, 'k' to 0xFF5A3420))
    private val house = sprite(HOUSE, map('r' to if (snowy) 0xFFF6FAFF else 0xFFD8503C, 'e' to if (snowy) 0xFFC8DCF0 else 0xFFA83428, 'c' to 0xFF9A6A5A, 'w' to 0xFFFFF0D0, 'v' to 0xFFD8B890, 'k' to 0xFF4A2C30, 't' to 0xFF9A5C30, 'y' to 0xFFFFD63A) + ('i' to if (night) 0xFFFFE070 else 0xFF8AD0F0))
    private val walker = STEPS.map { sprite(HERO_BODY + it, HERO) }
    private val umbrella = sprite(UMBRELLA, HERO)
    private val dog = DOG.map { sprite(it, mapOf('o' to 0xFFC87838, 'k' to 0xFF2A1A30, 'w' to 0xFFFFE8C8)) }

    private val clouds = List(3) { kind ->
        val cw = 30 + kind * 9
        val ch = 13 + kind * 2
        val body = when { info.mood == Mood.Thunder -> Color(0xFF6A6090); night -> Color(0xFF7078B0); wet -> Color(0xFFC0CCD8); else -> Color.White }
        val lobes = listOf(Triple(0.26f, 0.62f, 0.36f), Triple(0.5f, 0.42f, 0.42f), Triple(0.74f, 0.64f, 0.34f)).map { (x, y, r) -> Triple(x * cw + kind, y * ch, r * ch) }
        fun inside(x: Int, y: Int) = y < ch - 1 && (lobes.any { (cx, cy, r) -> val dx = (x - cx) / 1.45f; val dy = y - cy; dx * dx + dy * dy < r * r } || y > ch * 0.62f && x in 3 until cw - 3)
        paint(cw, ch) { x, y ->
            when {
                !inside(x, y) -> 0
                !inside(x, y + 1) || !inside(x, y + 2) -> lerpColor(body, a.skyTop, 0.38f).toArgb()
                !inside(x, y + 4) -> lerpColor(body, a.skyTop, 0.18f).toArgb()
                else -> body.toArgb()
            }
        }
    }

    private val orb = if (info.mood !in setOf(Mood.ClearDay, Mood.PartlyDay, Mood.ClearNight, Mood.PartlyNight)) null else List(2) { frame ->
        paint(24, 24) { x, y ->
            val dx = x - 11.5f; val dy = y - 11.5f
            val r = sqrt(dx * dx + dy * dy)
            if (info.night) {
                val shift = (if (info.moonPhase < 0.5f) -1 else 1) * 22f * (1f - abs(info.moonPhase - 0.5f) * 2f).coerceIn(0.3f, 1f)
                val bx = dx - shift
                when { r > 9.6f -> 0; bx * bx + dy * dy < 92f -> 0x30FFFFFF; r > 8.4f -> 0xFFE8D088.toInt(); (x * 5 + y * 3) % 17 == 0 -> 0xFFE8D088.toInt(); else -> 0xFFFFF4C0.toInt() }
            } else {
                val ray = r in 9.4f..11.8f && (abs(dx) < 1f || abs(dy) < 1f || abs(abs(dx) - abs(dy)) < 1f) == (frame == 0)
                val eye = y in 9..11 && (x == 8 || x == 15) && (frame == 0 || y == 10)
                val smile = y == 15 && x in 9..14 || y == 14 && (x == 8 || x == 15)
                when { ray && r > 9.8f -> 0xFFFFE070.toInt(); r > 8.6f -> 0; eye || smile -> 0xFF8A4A10.toInt(); r > 7.6f -> 0xFFF0A020.toInt(); dx + dy < -7f -> 0xFFFFF0A0.toInt(); else -> 0xFFFFD63A.toInt() }
            }
        }
    }

    private fun DrawScope.put(image: ImageBitmap, x: Int, y: Int, alpha: Float = 1f) {
        if (x + image.width < 0 || x > w || y + image.height < 0 || y > h) return
        drawImage(image, dstOffset = IntOffset(x * cell, y * cell), dstSize = IntSize(image.width * cell, image.height * cell), filterQuality = FilterQuality.None, alpha = alpha)
    }

    private fun DrawScope.dot(colour: Color, x: Int, y: Int, wide: Int = 1, tall: Int = 1, alpha: Float = 1f) =
        drawRect(colour, Offset(x * cell.toFloat(), y * cell.toFloat()), Size(wide * cell.toFloat(), tall * cell.toFloat()), alpha = alpha)

    private fun DrawScope.repeated(image: ImageBitmap, moved: Float, y: Int) {
        var x = -(((moved % image.width) + image.width) % image.width).toInt()
        while (x < w) { put(image, x, y); x += image.width }
    }

    fun DrawScope.play(t: Float, scroll: Float) {
        put(sky, 0, 0)
        val up = scroll / cell
        val base = floor - (up * 0.55f).toInt()
        val walk = t * 9f

        if (info.night) for (i in 0 until 40) {
            val x = (hash(i, 501) * w).toInt(); val y = (hash(i, 502) * floor * 0.8f).toInt()
            val bright = (t * 1.3f + i * 0.7f).toInt() % 5
            dot(Color.White, x, y, alpha = if (bright == 0) 1f else 0.55f)
            if (bright == 0 && i % 4 == 0) { dot(Color.White, x - 1, y, 3, alpha = 0.6f); dot(Color.White, x, y - 1, 1, 3, 0.6f) }
        }
        orb?.let { put(it[if (info.night) 0 else if (fract(t / 1.2f) < 0.5f) 0 else 1], ((0.16f + 0.62f * info.progress) * w).toInt() - 12, (h * 0.06f - up * 0.2f + 1.4f * sin(t * 0.9f)).toInt()) }

        if (info.mood == Mood.Thunder) bolt(t)
        val count = when (info.mood) { Mood.ClearDay -> 3; Mood.ClearNight -> 2; Mood.PartlyDay, Mood.PartlyNight -> 6; else -> 11 }
        for (i in 0 until count) {
            val near = 0.4f + 0.6f * hash(i, 511)
            val track = w + 60
            put(clouds[i % 3], (fract(hash(i, 512) + i * 0.31f - t * 0.012f * near) * track).toInt() - 48, (h * (0.03f + 0.30f * hash(i, 513)) - up * 0.3f * near).toInt())
        }

        repeated(mountains, walk * 0.10f, base - 52 + (up * 0.18f).toInt())
        dot(far, 0, base - 9 + (up * 0.18f).toInt(), w, 20)
        repeated(hills, walk * 0.28f, base - 26 + (up * 0.08f).toInt())
        dot(lerpColor(grass, a.skyMid, 0.35f), 0, base + 7, w, 20)
        if (info.mood == Mood.Fog) mist(t, base - 34)

        // Trees and the odd house go by at walking pace.
        val span = 260
        for (i in 0 until 6) {
            val x = Math.floorMod((i * 43 + (hash(i, 521) * 18).toInt()) - walk.toInt(), span) - 24
            if (i == 3) {
                put(house, x, base - 15)
                for (k in 0 until 3) { val p = fract(t * 0.4f + k / 3f); dot(Color.White, x + 11 + (p * 5).toInt(), base - 17 - (p * 10).toInt(), 2, 2, 0.8f * (1 - p)) }
            } else put(tree, x, base - 15)
        }
        repeated(ground, walk, base)
        dot(under, 0, base + 24, w, (h - base).coerceAtLeast(0))

        val step = (t * 4.2f).toInt() % 2
        val x = (w * 0.36f).toInt()
        // The puddle-dodger, the weather in hand.
        if (wet || snowy) put(umbrella, x + 1, base - 22 - step)
        put(walker[step], x, base - 15 + if (step == 1) 0 else 0)
        put(dog[(t * 6f).toInt() % 2], x - 19, base - 6 - if ((t * 6f).toInt() % 2 == 0) 0 else 1)

        falling(t, base)
        if (info.mood == Mood.Fog) mist(t + 40, base - 12)
    }

    private fun DrawScope.falling(t: Float, base: Int) {
        if (wet) {
            val drop = Color(0xFFB8E0FF)
            for (i in 0 until (34 + 40 * info.intensity).toInt()) {
                val y = (fract(hash(i, 531) + t * (0.8f + 0.5f * hash(i, 532))) * (h + 8)).toInt() - 4
                val x = (hash(i, 533) * (w + 20)).toInt() - y / 6
                if (y < base) dot(drop, x, y, 1, 3, 0.75f)
            }
            for (i in 0 until 9) {
                val p = fract(t * 1.9f + hash(i, 541))
                val at = (hash(i + (t * 1.9f + hash(i, 541)).toInt() * 9, 542) * w).toInt()
                val r = (p * 3).toInt()
                dot(drop, at - r, base - 1 - r, alpha = 0.9f); dot(drop, at + r, base - 1 - r, alpha = 0.9f)
            }
        }
        if (snowy) for (i in 0 until 56) {
            val near = hash(i, 551)
            val y = (fract(hash(i, 552) + t * (0.05f + 0.07f * near)) * (h + 4)).toInt() - 2
            val x = (hash(i, 553) * w + 4 * sin(t * 0.9f + i)).toInt()
            dot(Color.White, x, y, if (near > 0.6f) 2 else 1, if (near > 0.6f) 2 else 1)
        }
    }

    private fun DrawScope.bolt(t: Float) {
        val p = fract(t / 4.6f)
        if (p > 0.10f || p in 0.03f..0.045f) return
        if (p < 0.03f) dot(Color.White, 0, 0, w, h, 0.22f)
        var x = (w * (0.25f + 0.5f * hash((t / 4.6f).toInt(), 561))).toInt()
        var y = (h * 0.12f).toInt()
        var i = 0
        while (y < floor - 18) {
            val run = if (hash(i, 562 + (t / 4.6f).toInt()) > 0.5f) 1 else -1
            dot(Color(0xFFFFF6B0), x, y, 3, 4)
            x += run * 3; y += 4; i++
        }
    }

    private fun DrawScope.mist(t: Float, y: Int) {
        for (row in 0 until 4) for (k in 0 until 4) {
            val long = 34 + (hash(row * 4 + k, 571) * 30).toInt()
            val x = (fract(hash(row * 4 + k, 572) + t * 0.012f * (1 + row % 2)) * (w + 80)).toInt() - 70
            dot(Color.White, x, y + row * 7, long, 3, 0.42f)
        }
    }
}
