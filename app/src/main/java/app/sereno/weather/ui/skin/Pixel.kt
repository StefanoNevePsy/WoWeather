package app.sereno.weather.ui.skin

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.*
import app.sereno.weather.design.scene.*
import kotlin.math.*

/* Pixel: windows, slots and counters of a sixteen-bit console. */

/** A window with clipped corners, an outline and one row of light. [u] is the size of a pixel. */
internal fun DrawScope.pixelFrame(fill: Color, line: Color, light: Color, u: Float = 3f * density, at: Offset = Offset.Zero, box: Size = size) {
    val (w, h) = box
    fun r(c: Color, x: Float, y: Float, wide: Float, tall: Float, alpha: Float = 1f) = drawRect(c, at + Offset(x, y), Size(wide, tall), alpha = alpha)
    r(line, u, 0f, w - 2 * u, h); r(line, 0f, u, w, h - 2 * u)
    r(fill, u, u, w - 2 * u, h - 2 * u)
    r(light, 2 * u, u, w - 4 * u, u); r(light, u, 2 * u, u, h - 4 * u)
    r(Color.Black, 2 * u, h - 2 * u, w - 4 * u, u, 0.14f); r(Color.Black, w - 2 * u, 2 * u, u, h - 4 * u, 0.14f)
    r(line, u, u, u, u); r(line, w - 2 * u, u, u, u); r(line, u, h - 2 * u, u, u); r(line, w - 2 * u, h - 2 * u, u, u)
}

internal val PixelLine = Color(0xFF2A1A38)

/** Lettering with the hard offset shadow of a title screen. */
private fun TextStyle.arcade(drop: Float) = copy(shadow = Shadow(PixelLine, Offset(drop, drop), 0.01f))

@Composable
internal fun PixelSection(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) = OnPanel {
    val a = Sereno.atmosphere
    val colour = PLAQUES[remember(title) { title.hashCode() and 0xFFFF } % PLAQUES.size]
    val light = if (a.dark) Color(0xFF6A68C8) else Color.White
    Box(modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = if (title != null) 22.dp else 8.dp, bottom = 6.dp)) {
        Column(
            Modifier.fillMaxWidth().drawBehind { pixelFrame(a.panel, PixelLine, light) }
                .padding(horizontal = 18.dp).padding(top = if (title != null) 30.dp else 18.dp, bottom = 20.dp),
            content = content,
        )
        if (title != null) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).offset(y = (-15).dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.drawBehind { pixelFrame(colour, PixelLine, lerpColor(colour, Color.White, 0.45f)) }.padding(horizontal = 14.dp, vertical = 6.dp)) {
                SText(title.uppercase(), Modifier.semantics { heading() }, style = Sereno.type.label, color = Color.White, maxLines = 1)
            }
            if (trailing != null) { Spacer(Modifier.weight(1f)); Box(Modifier.offset(y = 13.dp)) { Row { trailing() } } }
        }
    }
}

private val PLAQUES = listOf(Color(0xFFB83228), Color(0xFF2E5CB8), Color(0xFF2C7A3C), Color(0xFF9A5A10), Color(0xFF7A3AA0))

@Composable
internal fun PixelHero(h: HeroContent) {
    val type = Sereno.type
    val drop = 4f * androidx.compose.ui.platform.LocalDensity.current.density
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(h.temperature, giant(176, 116, h.temperature).arcade(drop * 1.6f), color = Color.White)
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Counter(h.highLabel, h.high, Color(0xFFFF7A6A), true); Counter(h.lowLabel, h.low, Color(0xFF7CC8FF), false)
            }
        }
        SText(h.condition.uppercase(), Modifier.padding(horizontal = 20.dp), style = type.title.arcade(drop * 0.75f), color = Color(0xFFFFE27A), maxLines = 2)
        // Room for the level to play in.
        Spacer(Modifier.height(screenFraction(0.27f)))
        Section(null) {
            Typed(listOfNotNull(h.nowcast, h.narrative, h.versusYesterday).joinToString("\n"), type.body, charactersPerSecond = 45)
            Spacer(Modifier.height(8.dp))
            SText("${h.feelsLabel}: ${h.feels}", style = type.bodyStrong, color = Sereno.atmosphere.accent)
        }
    }
}

@Composable
private fun Counter(label: String, value: String, colour: Color, up: Boolean) {
    Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) {
            val u = size.width / 6
            for (row in 0 until 3) for (pass in 0..1) {
                val wide = (row * 2 + 2) * u
                val y = if (up) row * u * 1.4f else (2 - row) * u * 1.4f
                drawRect(if (pass == 0) PixelLine else colour, Offset((size.width - wide) / 2 + if (pass == 0) u * 0.7f else 0f, u + y + if (pass == 0) u * 0.7f else 0f), Size(wide, u * 1.45f))
            }
        }
        Spacer(Modifier.width(6.dp))
        Column {
            SText(value, style = Sereno.type.dataLarge.arcade(6f), color = Color.White, maxLines = 1)
            SText(label.uppercase(), style = Sereno.type.tick.arcade(3f), color = Color.White, maxLines = 1)
        }
    }
}

/** A line of a character sheet: ten blocks, lit from the left. */
@Composable
internal fun PixelStat(c: Condition) {
    val a = Sereno.atmosphere
    val seen = LocalReveal.current
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val i = c.reading.ordinal
    val colour = c.colour ?: listOf(Color(0xFF3C9C6A), Color(0xFF3A8AE0), Color(0xFFF0A020), Color(0xFF9A5AD0), Color(0xFF5A9AB0))[i % 5]
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = c.spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SGlyph(c.glyph, size = 26.dp, tint = if (a.dark) lerpColor(colour, Color.White, 0.35f) else colour, emphasis = 1f)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                SText(c.label, Modifier.weight(1f), style = Sereno.type.bodyStrong, maxLines = 1)
                SText("${c.value} ${c.unit}".trim(), style = Sereno.type.dataLarge.copy(fontSize = 27.sp, lineHeight = 28.sp), maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.weight(1f).height(11.dp)) {
                    val n = 12
                    val step = size.width / n
                    val f = (c.fraction ?: 0f) * seen.value.coerceIn(0f, 1f) * n
                    drawRect(PixelLine)
                    val u = 2f * density
                    for (k in 0 until n) {
                        val on = k < f
                        val last = on && k + 1 >= f
                        val alpha = if (!on) 0.16f else if (last && moving && fract(time.value * 0.8f) > 0.6f) 0.55f else 1f
                        drawRect(if (on) colour else Color.White, Offset(k * step + u, u), Size(step - u * if (k == n - 1) 2f else 1f, size.height - 2 * u), alpha = alpha)
                        if (on) drawRect(Color.White, Offset(k * step + u, u), Size(step - u * if (k == n - 1) 2f else 1f, u), alpha = 0.45f)
                    }
                }
                if (c.detail != null) { Spacer(Modifier.width(9.dp)); SText(c.detail, style = Sereno.type.tick, maxLines = 1) }
            }
        }
    }
}

/** Four inventory slots and a cursor that cannot keep still. */
@Composable
internal fun PixelNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val x by animateFloatAsState(selected.toFloat(), Sereno.motion.settle(), label = "cursor")
    val bar = if (a.dark) Color(0xFF18163F) else Color(0xFF5A3A6A)
    Box(
        modifier.fillMaxWidth().drawBehind {
            drawRect(PixelLine); drawRect(bar, Offset(0f, 3f * density), Size(size.width, size.height))
            drawRect(Color.White, Offset(0f, 3f * density), Size(size.width, 3f * density), alpha = 0.22f)
        }.navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 11.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                Item(item, on, { onSelect(i) }, Modifier.weight(1f).height(56.dp)) {
                    Column(
                        Modifier.fillMaxSize().drawBehind {
                            val fill = if (on) Color(0xFFFFD63A) else if (a.dark) Color(0xFF302E78) else Color(0xFFFFF4D6)
                            pixelFrame(fill, PixelLine, if (on) Color(0xFFFFF4B0) else lerpColor(fill, Color.White, 0.35f))
                        },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        val ink = if (on || !a.dark) PixelLine else Color.White
                        SGlyph(item.glyph, size = 21.dp, tint = ink, emphasis = 1f)
                        SText(item.label, style = Sereno.type.dataSmall, color = ink, maxLines = 1)
                    }
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val slot = (size.width - 16f * density + 6f * density) / items.size
            val u = 3f * density
            val c = 8f * density + slot * x + (slot - 6f * density) / 2
            val bob = if (moving && fract(time.value * 1.2f) < 0.5f) 0f else -u
            for (pass in 0..1) for (row in 0..2) {
                val wide = (5 - row * 2) * u + if (pass == 0) 2 * u else 0f
                drawRect(if (pass == 0) PixelLine else Color(0xFFFF5A4A), Offset(c - wide / 2, bob - u + row * u - if (pass == 0) u else 0f), Size(wide, if (pass == 0) u * 3 else u))
            }
        }
    }
}
