package app.sereno.weather.ui.skin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.fract
import app.sereno.weather.design.hash
import app.sereno.weather.design.scene.cut
import app.sereno.weather.design.wander
import kotlin.math.sin

enum class Reading { Wind, Humidity, Uv, Pressure, Visibility, Dew, Air, Pollen }

/** One measured quantity, with enough about it to draw as well as to print. */
data class Condition(
    val reading: Reading,
    val label: String,
    val value: String,
    val unit: String = "",
    val detail: String? = null,
    /** Raw number in the unit the dial is engraved in. */
    val raw: Double? = null,
    /** 0..1 along its natural range. */
    val fraction: Float? = null,
    val direction: Double? = null,
    val colour: Color? = null,
    val face: Face? = null,
) {
    val glyph: Glyph get() = when (reading) {
        Reading.Wind -> Glyph.Wind
        Reading.Humidity -> Glyph.Droplets
        Reading.Uv -> Glyph.Sun
        Reading.Pressure -> Glyph.Gauge
        Reading.Visibility -> Glyph.Eye
        Reading.Dew -> Glyph.Thermometer
        Reading.Air -> Glyph.Leaf
        Reading.Pollen -> Glyph.Flower
    }
    val spoken: String get() = listOfNotNull(label, "$value $unit".trim(), detail).joinToString(", ")
}

@Composable
fun Conditions(items: List<Condition>) {
    when (Sereno.style) {
        DesignStyle.Sky -> Grid(items, 2, 10.dp) { SkyTile(it) }
        DesignStyle.Papercut -> Grid(items, 2, 14.dp) { PaperTag(it) }
        DesignStyle.Poster -> PosterList(items)
        DesignStyle.Dials -> Grid(items, 3, 10.dp) { DialTile(it) }
        DesignStyle.Phosphor -> items.forEach { PhosphorLine(it) }
        DesignStyle.Watercolour -> Grid(items, 2, 16.dp) { WashWell(it) }
        DesignStyle.Neon -> Grid(items, 3, 12.dp) { NeonRing(it) }
        DesignStyle.Pixel -> items.forEach { PixelStat(it) }
    }
}

@Composable
private fun Grid(items: List<Condition>, columns: Int, gap: androidx.compose.ui.unit.Dp, cell: @Composable (Condition) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { Box(Modifier.weight(1f).clearAndSetSemantics { contentDescription = it.spoken }) { cell(it) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// --- Sky: tiles whose background is the quantity itself -------------------------------

@Composable
private fun SkyTile(c: Condition) {
    val a = Sereno.atmosphere
    val data = Sereno.data
    val time = LocalAmbient.current
    val seen = LocalReveal.current
    val moving = Sereno.motion.ambientEnabled
    val colour = c.colour ?: when (c.reading) {
        Reading.Wind -> data.wind
        Reading.Humidity, Reading.Dew -> data.precip
        Reading.Uv -> data.uv
        else -> data.cloud
    }
    Box(Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(20.dp)).background(a.ink(if (a.dark) 0.07f else 0.045f))) {
        Canvas(Modifier.fillMaxSize()) { skyFigure(c, colour, if (moving) time.value else 40f, seen.value.coerceIn(0f, 1f)) }
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SGlyph(c.glyph, size = 15.dp, emphasis = 0.6f)
                Spacer(Modifier.size(6.dp))
                SText(c.label, style = Sereno.type.caption, emphasis = 0.6f, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                SText(c.value, style = Sereno.type.dataLarge.copy(fontSize = 29.sp, lineHeight = 32.sp))
                if (c.unit.isNotEmpty()) SText(" ${c.unit}", Modifier.padding(bottom = 4.dp), style = Sereno.type.caption, emphasis = 0.6f)
            }
            SText(c.detail ?: " ", style = Sereno.type.caption, emphasis = 0.62f, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun DrawScope.skyFigure(c: Condition, colour: Color, t: Float, seen: Float) {
    val w = size.width
    val h = size.height
    val f = (c.fraction ?: 0.5f) * seen
    when (c.reading) {
        Reading.Humidity -> for (layer in 0..1) {
            // Water filled to the reading.
            val level = h * (1f - 0.06f - f * 0.82f)
            val p = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 8f) { lineTo(x, level + sin(x / w * 7f + t * (1.3f + layer * 0.5f) + layer * 2f) * 4.5f * density + layer * 5f * density); x += 8f }
                lineTo(w, h); close()
            }
            drawPath(p, colour, alpha = 0.13f + 0.05f * layer)
        }
        Reading.Wind -> {
            val speed = 0.12f + (c.fraction ?: 0f) * 0.9f
            for (i in 0 until 9) {
                val y = h * (0.12f + 0.1f * i)
                val p = fract(hash(i, 3) + t * speed * (0.6f + 0.6f * hash(i, 4)))
                val len = w * (0.2f + 0.4f * hash(i, 5))
                val x = p * (w + len) - len
                val path = Path().apply {
                    moveTo(x, y); quadraticTo(x + len * 0.5f, y + wander(t, i.toFloat()) * 7f * density, x + len, y)
                }
                drawPath(path, Brush.horizontalGradient(listOf(Color.Transparent, colour, Color.Transparent), x, x + len), alpha = 0.55f * seen, style = Stroke(1.6f * density, cap = StrokeCap.Round))
            }
            c.direction?.let { compass(Offset(w - 30f * density, 32f * density), 17f * density, it, colour) }
        }
        Reading.Uv -> {
            val at = Offset(w * 0.98f, h * 0.06f)
            drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.55f), Color.Transparent), at, w * (0.25f + 0.55f * f)), w * (0.25f + 0.55f * f), at)
            for (i in 0 until 11) {
                val lit = i < f * 11f
                drawRoundRect(colour, Offset(14f * density + i * (w - 28f * density) / 11f, h - 6f * density), Size((w - 28f * density) / 11f - 3f * density, 3f * density), alpha = if (lit) 1f else 0.18f, cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * density))
            }
        }
        Reading.Pressure -> {
            val at = Offset(w * 0.86f, h * 0.44f)
            val r = h * 0.29f
            drawArc(colour, 150f, 240f, false, Offset(at.x - r, at.y - r), Size(r * 2, r * 2), alpha = 0.25f, style = Stroke(4f * density, cap = StrokeCap.Round))
            drawArc(colour, 150f, 240f * f, false, Offset(at.x - r, at.y - r), Size(r * 2, r * 2), style = Stroke(4f * density, cap = StrokeCap.Round))
        }
        Reading.Visibility -> for (i in 0 until 6) {
            // Ridges receding; how many you can make out is the reading.
            val clear = ((f * 6f) - i).coerceIn(0f, 1f)
            val p = Path().apply {
                moveTo(w * 0.35f, h)
                var x = w * 0.35f
                while (x <= w) { lineTo(x, h * (0.94f - i * 0.12f) - (sin(x / w * (9f + i) + i * 2f) * 0.5f + 0.5f) * h * 0.09f * (x / w)); x += 6f }
                lineTo(w, h); close()
            }
            drawPath(p, Brush.horizontalGradient(listOf(Color.Transparent, colour.copy(alpha = 0.24f * clear)), w * 0.35f, w))
        }
        Reading.Dew -> for (i in 0 until 14) {
            val at = Offset(w * (0.45f + 0.52f * hash(i, 6)), h * (0.08f + 0.6f * hash(i, 7)))
            val r = (1.5f + 4f * hash(i, 8)) * density * (0.9f + 0.1f * sin(t + i))
            drawCircle(colour, r, at, alpha = 0.22f * seen)
            drawCircle(Color.White, r * 0.3f, at - Offset(r * 0.3f, r * 0.3f), alpha = 0.6f * seen)
        }
        Reading.Air, Reading.Pollen -> for (i in 0 until (5 + f * 34).toInt()) {
            val x = fract(hash(i, 9) + t * 0.018f * (0.4f + hash(i, 10))) * w
            val y = h * (0.05f + 0.75f * hash(i, 11)) + wander(t * 0.6f, i.toFloat()) * 6f * density
            drawCircle(colour, (1f + 2.4f * hash(i, 12)) * density, Offset(x, y), alpha = (0.2f + 0.45f * hash(i, 13)) * (0.25f + 0.75f * x / w))
        }
    }
}

/** The arrow flies with the wind; the reading names where it comes from. */
private fun DrawScope.compass(at: Offset, r: Float, from: Double, colour: Color) {
    drawCircle(colour, r, at, style = Stroke(1f * density), alpha = 0.4f)
    rotate(from.toFloat() + 180f, at) {
        val p = Path().apply { moveTo(at.x, at.y - r * 0.72f); lineTo(at.x - r * 0.42f, at.y + r * 0.55f); lineTo(at.x, at.y + r * 0.26f); lineTo(at.x + r * 0.42f, at.y + r * 0.55f); close() }
        drawPath(p, colour)
    }
}

// --- Papercut: tags on strings ------------------------------------------------------------

@Composable
private fun PaperTag(c: Condition) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val i = c.reading.ordinal
    val colours = if (a.dark) listOf(0xFF3F4D85, 0xFF44598F, 0xFF553F78, 0xFF2F5C78) else listOf(0xFFF9DFA8, 0xFFCFE6E4, 0xFFF6CBB5, 0xFFDDE5B8)
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                rotationZ = if (moving) sin(time.value * 1.1f + i * 1.7f) * 1.1f else 0f
            }
            .drawWithCache {
                val tag = app.sereno.weather.design.scene.Cutout(handCut(size, density, 30 + i, 1.6f), Color(colours[i % colours.size]), 3.5f)
                onDrawBehind {
                    cut(tag)
                    // The punched hole.
                    drawCircle(a.panel, 4.5f * density, Offset(size.width / 2, 11f * density))
                    drawCircle(Color.Black, 4.5f * density, Offset(size.width / 2, 11f * density), alpha = 0.18f, style = Stroke(1.2f * density))
                }
            }
            .padding(horizontal = 14.dp)
            .padding(top = 20.dp, bottom = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (c.direction != null) Canvas(Modifier.size(20.dp)) { compass(center, size.minDimension / 2, c.direction, a.ink) }
            else SGlyph(c.glyph, size = 18.dp, emphasis = 1f)
            Spacer(Modifier.size(7.dp))
            SText(c.label, style = Sereno.type.caption, emphasis = 0.7f, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        SText("${c.value} ${c.unit}".trim(), style = Sereno.type.dataLarge, maxLines = 1)
        SText(c.detail ?: " ", style = Sereno.type.caption, emphasis = 0.65f, maxLines = 1)
    }
}

// --- Poster: a price list -------------------------------------------------------------------

@Composable
private fun PosterList(items: List<Condition>) {
    val a = Sereno.atmosphere
    items.forEachIndexed { i, c ->
        if (i > 0) Rule()
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).clearAndSetSemantics { contentDescription = c.spoken }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SText(c.label, style = Sereno.type.headline)
                if (c.detail != null) SText(c.detail, style = Sereno.type.caption)
            }
            if (c.direction != null) Canvas(Modifier.size(34.dp).padding(3.dp)) {
                rotate(c.direction.toFloat() + 180f) {
                    val p = Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                    drawPath(p, a.accent)
                }
            }
            Spacer(Modifier.size(12.dp))
            SText(c.value, style = Sereno.type.title.copy(fontSize = 52.sp, lineHeight = 50.sp), maxLines = 1)
            if (c.unit.isNotEmpty()) SText(" ${c.unit}", Modifier.padding(top = 20.dp), style = Sereno.type.caption)
        }
    }
}

// --- Dials ------------------------------------------------------------------------------------

@Composable
private fun DialTile(c: Condition) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (c.direction != null && c.reading == Reading.Wind) WindDial(c) else if (c.face != null) Gauge(c.raw, c.face, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        SText("${c.value} ${c.unit}".trim(), style = Sereno.type.data, maxLines = 1)
        SText(c.label.uppercase(), style = Sereno.type.label.copy(letterSpacing = 0.sp), emphasis = 0.55f, maxLines = 1)
    }
}

@Composable
private fun WindDial(c: Condition) {
    val face = Face(0f, 360f, 90f, 6, { listOf("N", "E", "S", "W")[(it / 90f).toInt() % 4] }, start = -90f, sweep = 360f, caption = "")
    // Gusts are what makes a vane swing, so the vane swings with them.
    Gauge(((c.direction ?: 0.0) + 360) % 360, face, Modifier.fillMaxWidth(), tremble = 3f + 9f * (c.fraction ?: 0f))
}

// --- Phosphor ------------------------------------------------------------------------------------

@Composable
private fun PhosphorLine(c: Condition) {
    val a = Sereno.atmosphere
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clearAndSetSemantics { contentDescription = c.spoken }, verticalAlignment = Alignment.CenterVertically) {
        SText(c.label.uppercase(), style = Sereno.type.body, maxLines = 1)
        Canvas(Modifier.weight(1f).height(16.dp).padding(horizontal = 7.dp)) {
            var x = 0f
            while (x < size.width) { drawRect(a.ink, Offset(x, size.height * 0.72f), Size(2f * density, 2f * density), alpha = 0.45f); x += 8f * density }
        }
        SText(listOfNotNull(c.detail?.uppercase()?.takeIf { it.length < 13 }, "${c.value}${c.unit}").joinToString(" "), style = Sereno.type.body, maxLines = 1)
    }
}
