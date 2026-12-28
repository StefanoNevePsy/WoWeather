package app.sereno.weather.design

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.sereno.weather.domain.model.Condition
import app.sereno.weather.domain.model.WeatherCodes
import kotlin.math.sin

/**
 * The weather icons, taken apart so their pieces can move.
 *
 * The geometry is Lucide's (ISC licence, https://lucide.dev), untouched. All this
 * adds is knowing which stroke is a raindrop and which is a cloud: enough to let
 * rain fall and rays turn without redrawing a single curve by hand.
 */
internal enum class Role { Core, Ray, Moon, Cloud, Back, Drop, Dot, Fog, Bolt, Flake }

internal class Part(val role: Role, data: String) {
    val path: Path = PathParser().parsePathString(data).toPath()
    val length: Float by lazy { PathMeasure().apply { setPath(path, false) }.length }
}

internal object GlyphParts {
    private const val CLOUD = "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242"

    private fun of(vararg parts: Pair<Role, List<String>>) =
        parts.flatMap { (role, paths) -> paths.map { Part(role, it) } }

    private val sun by lazy {
        of(
            Role.Core to listOf("M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0"),
            Role.Ray to listOf(
                "M12 2v2", "M12 20v2", "m4.93 4.93 1.41 1.41", "m17.66 17.66 1.41 1.41",
                "M2 12h2", "M20 12h2", "m6.34 17.66-1.41 1.41", "m19.07 4.93-1.41 1.41",
            ),
        )
    }
    private val moon by lazy {
        of(Role.Moon to listOf("M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"))
    }
    private val cloudSun by lazy {
        of(
            Role.Ray to listOf("M12 2v2", "m4.93 4.93 1.41 1.41", "M20 12h2", "m19.07 4.93-1.41 1.41"),
            Role.Core to listOf("M15.947 12.65a4 4 0 0 0-5.925-4.128"),
            Role.Cloud to listOf("M13 22H7a5 5 0 1 1 4.9-6H13a3 3 0 0 1 0 6Z"),
        )
    }
    private val cloudMoon by lazy {
        of(
            Role.Moon to listOf("M18.376 14.512a6 6 0 0 0 3.461-4.127c.148-.625-.659-.97-1.248-.714a4 4 0 0 1-5.259-5.26c.255-.589-.09-1.395-.716-1.248a6 6 0 0 0-4.594 5.36"),
            Role.Cloud to listOf("M13 16a3 3 0 0 1 0 6H7a5 5 0 1 1 4.9-6z"),
        )
    }
    private val cloudy by lazy {
        of(
            Role.Back to listOf("M21.832 9A3 3 0 0 0 19 7h-2.207a5.5 5.5 0 0 0-10.72.61"),
            Role.Cloud to listOf("M17.5 12a1 1 0 1 1 0 9H9.006a7 7 0 1 1 6.702-9z"),
        )
    }
    private val cloud by lazy { of(Role.Cloud to listOf("M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z")) }
    private val fog by lazy { of(Role.Cloud to listOf(CLOUD), Role.Fog to listOf("M16 17H7", "M17 21H9")) }
    private val drizzle by lazy {
        of(Role.Cloud to listOf(CLOUD), Role.Drop to listOf("M8 14v1", "M16 14v1", "M12 16v1", "M8 19v1", "M16 19v1", "M12 21v1"))
    }
    private val rain by lazy { of(Role.Cloud to listOf(CLOUD), Role.Drop to listOf("M8 14v6", "M16 14v6", "M12 16v6")) }
    private val showers by lazy {
        of(Role.Cloud to listOf(CLOUD), Role.Drop to listOf("m9 13-3 7", "m17 13-3 7", "m9.2 22 3-7"))
    }
    private val snow by lazy {
        of(Role.Cloud to listOf(CLOUD), Role.Dot to listOf("M8 15h.01", "M16 15h.01", "M12 17h.01", "M8 19h.01", "M16 19h.01", "M12 21h.01"))
    }
    private val thunder by lazy {
        of(Role.Cloud to listOf("M6 16.326A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 .5 8.973"), Role.Bolt to listOf("m13 12-3 5h4l-3 5"))
    }
    private val hail by lazy {
        of(
            Role.Cloud to listOf(CLOUD),
            Role.Drop to listOf("M16 14v2", "M8 14v2", "M12 16v2"),
            Role.Dot to listOf("M16 20h.01", "M8 20h.01", "M12 22h.01"),
        )
    }
    private val flake by lazy {
        of(
            Role.Flake to listOf(
                "m10 20-1.25-2.5L6 18", "M10 4 8.75 6.5 6 6", "m14 20 1.25-2.5L18 18", "m14 4 1.25 2.5L18 6",
                "m17 21-3-6h-4", "m17 3-3 6 1.5 3", "M2 12h6.5L10 9", "m20 10-1.5 2 1.5 2", "M22 12h-6.5L14 15",
                "m4 10 1.5 2L4 14", "m7 21 3-6-1.5-3", "m7 3 3 6h4",
            ),
        )
    }

    fun forCode(code: Int?, isDay: Boolean): List<Part> = when (WeatherCodes.condition(code)) {
        Condition.Clear -> if (isDay) sun else moon
        Condition.MainlyClear, Condition.PartlyCloudy -> if (isDay) cloudSun else cloudMoon
        Condition.Overcast -> cloudy
        Condition.Fog, Condition.RimeFog -> fog
        Condition.Drizzle, Condition.FreezingDrizzle -> drizzle
        Condition.Rain, Condition.FreezingRain -> if (WeatherCodes.intensity(code) >= 2) showers else rain
        Condition.RainShowers -> showers
        Condition.Snow, Condition.SnowShowers -> snow
        Condition.SnowGrains -> flake
        Condition.Thunderstorm -> thunder
        Condition.ThunderstormHail -> hail
        Condition.Unknown -> cloud
    }
}

/** How a design language inks an icon. */
internal class GlyphInk(
    val style: DesignStyle,
    val ink: Color,
    val sun: Color,
    val drop: Color,
    val bolt: Color,
    val cloudFill: Color,
    val shadow: Color,
)

/**
 * Draws an icon at time [t] into a square of [side] px at the current origin.
 *
 * [draw] is how much of it has been written so far, 0..1. At rest every piece is
 * exactly where Lucide put it.
 */
internal fun DrawScope.drawGlyph(
    parts: List<Part>,
    side: Float,
    t: Float,
    draw: Float,
    ink: GlyphInk,
    moving: Boolean,
) {
    if (ink.style == DesignStyle.Phosphor || ink.style == DesignStyle.Pixel) return drawPixelGlyph(parts, side, t, draw, ink, moving)
    val unit = side / 26f
    val width = when (ink.style) {
        DesignStyle.Poster -> 2.7f
        DesignStyle.Dials -> 1.5f
        DesignStyle.Papercut -> 2.3f
        DesignStyle.Watercolour -> 1.35f
        else -> 1.75f
    }
    val cap = if (ink.style == DesignStyle.Poster) StrokeCap.Butt else StrokeCap.Round
    val join = if (ink.style == DesignStyle.Poster) StrokeJoin.Miter else StrokeJoin.Round
    val paper = ink.style == DesignStyle.Papercut
    withTransform({ scale(unit, unit, Offset.Zero); translate(1f, 1f) }) {
        parts.forEachIndexed { index, part ->
            val pose = pose(part.role, index, parts.size, t, moving)
            if (pose.alpha <= 0.01f) return@forEachIndexed
            val colour = when (part.role) {
                Role.Core, Role.Ray -> ink.sun
                Role.Drop, Role.Dot, Role.Flake -> ink.drop
                Role.Bolt -> ink.bolt
                Role.Moon -> if (paper) ink.sun else ink.ink
                Role.Back -> ink.ink.copy(alpha = ink.ink.alpha * 0.55f)
                else -> ink.ink
            }
            val filled = when {
                paper -> part.role in PAPER_FILLED
                ink.style == DesignStyle.Poster -> part.role == Role.Core && parts.size > 5 && parts.none { it.role == Role.Cloud }
                else -> false
            }
            withTransform({
                translate(pose.dx, pose.dy)
                rotate(pose.rotation, Offset(12f, 12f))
                scale(pose.scale, pose.scale, Offset(12f, 12f))
            }) {
                val path = if (draw >= 1f || filled) part.path else part.trimmed(draw)
                if (paper) {
                    // Two soft offsets read as a real shadow at icon size.
                    val style = if (filled) Fill else Stroke(width, cap = cap, join = join)
                    withTransform({ translate(0.35f, 0.9f) }) { drawPath(path, ink.shadow, alpha = pose.alpha * draw, style = style) }
                    val body = if (part.role == Role.Cloud || part.role == Role.Back) {
                        if (part.role == Role.Back) lerpColor(ink.cloudFill, ink.ink, 0.18f) else ink.cloudFill
                    } else colour
                    drawPath(path, body, alpha = pose.alpha * draw, style = style)
                } else if (ink.style == DesignStyle.Watercolour) {
                    // Pigment first, not quite inside the lines; then the pen.
                    if (part.role in PAPER_FILLED && draw > 0f) withTransform({ translate(0.7f, 0.8f) }) {
                        drawPath(part.path, if (part.role == Role.Cloud || part.role == Role.Back) ink.cloudFill else colour, alpha = pose.alpha * draw * if (part.role == Role.Back) 0.3f else 0.5f)
                    }
                    val penned = part.role == Role.Cloud || part.role == Role.Back || part.role == Role.Core || part.role == Role.Moon
                    drawPath(path, if (penned) ink.ink else colour, alpha = pose.alpha, style = Stroke(if (penned) width else 1.9f, cap = cap, join = join))
                } else if (ink.style == DesignStyle.Neon) {
                    drawPath(path, colour, alpha = pose.alpha * 0.16f, style = Stroke(5.4f, cap = cap, join = join))
                    drawPath(path, colour, alpha = pose.alpha * 0.30f, style = Stroke(3.2f, cap = cap, join = join))
                    drawPath(path, lerpColor(colour, Color.White, 0.35f), alpha = pose.alpha, style = Stroke(1.5f, cap = cap, join = join))
                } else {
                    if (filled) drawPath(path, colour, alpha = pose.alpha)
                    drawPath(path, colour, alpha = pose.alpha, style = Stroke(width, cap = cap, join = join))
                }
            }
        }
    }
}

private val PAPER_FILLED = setOf(Role.Core, Role.Moon, Role.Cloud, Role.Back, Role.Bolt)

internal class Pose(
    val dx: Float = 0f, val dy: Float = 0f, val rotation: Float = 0f, val scale: Float = 1f, val alpha: Float = 1f,
)

internal fun pose(role: Role, index: Int, count: Int, t: Float, moving: Boolean): Pose {
    if (!moving) return Pose()
    val s = { rate: Float, phase: Float -> sin(t * rate + phase) }
    return when (role) {
        // With a cloud in front only a quarter of the rays are drawn, so they
        // sway; a full sun turns.
        Role.Ray -> if (count > 7) Pose(rotation = t * 14f % 360f) else Pose(rotation = s(0.9f, 0f) * 7f)
        Role.Core -> Pose(scale = 1f + s(1.4f, 0f) * 0.02f)
        Role.Moon -> Pose(rotation = s(0.7f, 0f) * 5f)
        Role.Cloud -> Pose(dx = s(0.8f, 0f) * 0.45f)
        Role.Back -> Pose(dx = s(0.55f, 2f) * 1f)
        Role.Fog -> Pose(dx = s(0.9f, index * 2.4f) * 1.7f, alpha = 0.75f + 0.25f * s(1.1f, index.toFloat()))
        Role.Drop -> {
            val p = fract(t * 1.15f + hash(index, 3))
            Pose(dy = (p - 0.5f) * 4.6f, alpha = (1.35f - kotlin.math.abs(p - 0.5f) * 2.7f).coerceIn(0f, 1f))
        }
        Role.Dot -> {
            val p = fract(t * 0.42f + hash(index, 5))
            Pose(dx = s(1.7f, index.toFloat()) * 0.7f, dy = (p - 0.5f) * 4.5f, alpha = (1.35f - kotlin.math.abs(p - 0.5f) * 2.7f).coerceIn(0f, 1f))
        }
        Role.Bolt -> {
            val p = fract(t * 0.42f)
            // Strike, flicker, linger, fade. Under three flashes a second.
            val a = when { p < 0.05f -> 1f; p < 0.09f -> 0.25f; p < 0.45f -> 1f; p < 0.7f -> 1f - (p - 0.45f) * 2.6f; else -> 0.35f }
            Pose(alpha = a, dy = if (p < 0.05f) -0.4f else 0f)
        }
        Role.Flake -> Pose(rotation = t * 11f % 360f)
    }
}

private fun Part.trimmed(fraction: Float): Path {
    if (fraction <= 0f) return Path()
    val out = Path()
    PathMeasure().apply { setPath(path, false) }.getSegment(0f, length * fraction, out, true)
    return out
}

// --- Pixels ------------------------------------------------------------------

private const val GRID = 26
private val rasters = HashMap<Pair<Part, Boolean>, IntArray>()

/** Which cells of a 26×26 grid a stroke covers: the icon as a character generator would hold it. */
private fun raster(part: Part, fill: Boolean = false): IntArray = rasters.getOrPut(part to fill) {
    val bitmap = Bitmap.createBitmap(GRID, GRID, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bitmap).apply {
        translate(1f, 1f)
        drawPath(
            part.path.asAndroidPath(),
            Paint().apply {
                isAntiAlias = false
                style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
                strokeWidth = 1.4f
                strokeCap = Paint.Cap.ROUND
                color = -1
            },
        )
    }
    val pixels = IntArray(GRID * GRID)
    bitmap.getPixels(pixels, 0, GRID, 0, 0, GRID, GRID)
    pixels.indices.filter { pixels[it] != 0 }.toIntArray()
}

private fun DrawScope.drawPixelGlyph(
    parts: List<Part>, side: Float, t: Float, draw: Float, ink: GlyphInk, moving: Boolean,
) {
    val cell = side / GRID
    parts.forEachIndexed { index, part ->
        // Everything snaps to the grid, and full turns become blinking.
        val pose = if (part.role == Role.Ray || part.role == Role.Flake) {
            Pose(alpha = if (!moving || (t * 1.6f + index * 0.5f).toInt() % 3 != 0) 1f else 0.35f)
        } else pose(part.role, index, parts.size, t, moving)
        if (pose.alpha < 0.2f) return@forEachIndexed
        val dx = Math.round(pose.dx)
        val dy = Math.round(pose.dy)
        val alpha = if (pose.alpha > 0.66f) 1f else 0.5f
        val full = ink.style == DesignStyle.Pixel
        val body = when {
            !full -> ink.ink
            part.role == Role.Core || part.role == Role.Ray || part.role == Role.Moon -> ink.sun
            part.role == Role.Drop || part.role == Role.Dot || part.role == Role.Flake -> ink.drop
            part.role == Role.Bolt -> ink.bolt
            else -> ink.ink
        }
        val box = if (full) cell * 1.02f else cell * 0.86f
        if (full && (part.role == Role.Cloud || part.role == Role.Core || part.role == Role.Back || part.role == Role.Moon)) {
            val fill = if (part.role == Role.Cloud || part.role == Role.Back) ink.cloudFill else ink.sun
            raster(part, fill = true).forEach { i ->
                if (i / GRID <= draw * GRID) drawRect(fill, Offset((i % GRID + dx) * cell, (i / GRID + dy) * cell), Size(box, box), alpha = alpha)
            }
        }
        raster(part).forEach { i ->
            val x = i % GRID + dx
            val y = i / GRID + dy
            if (y > draw * GRID) return@forEach
            drawRect(body, Offset(x * cell, y * cell), Size(box, box), alpha = alpha)
        }
    }
}
