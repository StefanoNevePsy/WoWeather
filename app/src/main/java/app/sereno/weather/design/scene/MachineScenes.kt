package app.sereno.weather.design.scene

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import kotlin.math.sin

/** The painted metal an instrument panel is made of. */
@Composable
internal fun DialScene(modifier: Modifier) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val brushed = remember {
        val w = 256
        val h = 64
        val random = java.util.Random(3)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            var v = 0.0
            for (x in 0 until w) {
                // Long horizontal correlation is what makes noise look brushed.
                v = v * 0.94 + random.nextGaussian() * 0.34
                val alpha = (kotlin.math.abs(v) * 10).toInt().coerceAtMost(26)
                pixels[y * w + x] = (alpha shl 24) or if (v > 0) 0xFFFFFF else 0
            }
        }
        android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(a.skyTop, a.skyMid, a.skyLow)))
        drawRect(ShaderBrush(ImageShader(brushed, TileMode.Repeated, TileMode.Mirror)))
        // A reflection crossing the metal, as when someone walks past a window.
        val x = (fract(time.value / 19f) * 3f - 1f) * size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = if (a.dark) 0.05f else 0.4f), Color.Transparent),
                Offset(x, 0f), Offset(x + size.width * 0.6f, size.height * 0.28f),
            ),
        )
    }
}

/**
 * A cathode-ray tube, or — in light mode — a reflective liquid-crystal display.
 *
 * The weather falls as characters on the terminal's own grid.
 */
@Composable
internal fun PhosphorScene(info: SceneInfo, modifier: Modifier) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val measurer = rememberTextMeasurer()
    val style = Sereno.type.body
    val glyphs = remember(info.mood) {
        when (info.mood) {
            Mood.Rain -> "|':"
            Mood.Thunder -> "/|'"
            Mood.Snow -> "*+."
            Mood.Fog, Mood.Overcast -> "~-="
            Mood.ClearDay, Mood.PartlyDay -> "+."
            else -> ".+*"
        }
    }
    val laid = remember(glyphs, style) { glyphs.map { measurer.measure(it.toString(), style) } }
    Canvas(modifier) {
        val t = time.value
        drawRect(a.skyMid)
        val cw = 11f * density
        val ch = 20f * density
        val columns = (size.width / cw).toInt()
        val rows = (size.height / ch).toInt()
        val falling = info.mood == Mood.Rain || info.mood == Mood.Thunder || info.mood == Mood.Snow
        val count = when (info.mood) { Mood.Rain, Mood.Thunder -> 90; Mood.Snow -> 60; Mood.Fog -> 80; Mood.Overcast -> 40; else -> 44 }
        for (i in 0 until count) {
            val column: Int
            val row: Int
            var alpha = 0.1f + 0.2f * hash(i, 171)
            if (falling) {
                val speed = if (info.mood == Mood.Snow) 0.06f else 0.42f
                column = (hash(i, 172) * columns).toInt() + if (info.mood == Mood.Snow) Math.round(sin(t + i)) else 0
                row = (fract(hash(i, 173) + t * speed * (0.6f + 0.6f * hash(i, 174))) * (rows + 2)).toInt() - 1
            } else if (info.mood == Mood.Fog || info.mood == Mood.Overcast) {
                column = (fract(hash(i, 172) + t * 0.012f * (1f + hash(i, 174))) * columns).toInt()
                row = (hash(i, 173) * rows).toInt()
            } else {
                column = (hash(i, 172) * columns).toInt()
                row = (hash(i, 173) * rows * 0.9f).toInt()
                alpha *= if ((t * 1.4f + i * 1.7f).toInt() % 4 == 0) 0.3f else 1f
            }
            drawText(laid[i % laid.size], a.ink, Offset(column * cw, row * ch), alpha = alpha)
        }
    }
}

/**
 * Glass, scanlines and flicker: drawn over the content rather than behind it,
 * because that is where the glass is.
 */
@Composable
internal fun PhosphorGlass(modifier: Modifier) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val lines = remember(a.dark) {
        val dark = a.dark
        val pixels = if (dark) intArrayOf(0x00000000, 0x00000000, 0x3A000000) else intArrayOf(0, 0, 0x12000000)
        android.graphics.Bitmap.createBitmap(pixels, 1, 3, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Canvas(modifier) {
        drawRect(ShaderBrush(ImageShader(lines, TileMode.Repeated, TileMode.Repeated)))
        if (a.dark) {
            // The refresh bar rolling down, and the tube darkening at its edges.
            val y = fract(time.value / 7f) * size.height * 1.4f - size.height * 0.2f
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, a.ink.copy(alpha = 0.05f), Color.Transparent), y, y + size.height * 0.16f),
                Offset(0f, y), Size(size.width, size.height * 0.16f),
            )
            drawRect(
                Brush.radialGradient(
                    0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.42f),
                    center = center, radius = size.maxDimension * 0.62f,
                ),
            )
        }
    }
}
