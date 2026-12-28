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

/* Neon: black glass boxes edged with a tube, along which the current can be seen to run. */

/** Lettering bent from the same glass as the signs. */
internal fun TextStyle.lit(colour: Color, reach: Float = 26f) = copy(color = colour, shadow = Shadow(colour.copy(alpha = 0.85f), Offset.Zero, reach))

internal fun DrawScope.tube(colour: Color, from: Offset, size: Size, corner: Float, alpha: Float = 1f) {
    val r = CornerRadius(corner)
    drawRoundRect(colour, from, size, r, Stroke(9f * density), alpha = 0.07f * alpha)
    drawRoundRect(colour, from, size, r, Stroke(5f * density), alpha = 0.16f * alpha)
    drawRoundRect(colour, from, size, r, Stroke(1.8f * density), alpha = alpha)
    drawRoundRect(Color.White, from, size, r, Stroke(0.7f * density), alpha = 0.65f * alpha)
}

/** A point [f] of the way round a box, clockwise from its top left corner. */
private fun around(size: Size, f: Float): Offset {
    var s = fract(f) * 2f * (size.width + size.height)
    if (s < size.width) return Offset(s, 0f); s -= size.width
    if (s < size.height) return Offset(size.width, s); s -= size.height
    if (s < size.width) return Offset(size.width - s, size.height); s -= size.width
    return Offset(0f, size.height - s)
}

@Composable
internal fun NeonSection(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) = OnPanel {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val seed = remember(title) { title.hashCode() and 0xFFFF }
    val colour = if (seed % 2 == 0) a.accent else a.second
    Box(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        // The travelling light has a canvas to itself: the glass behind the text stays still.
        Column(
            Modifier.fillMaxWidth()
                .drawBehind {
                    val corner = 18f * density
                    drawRoundRect(a.panel, cornerRadius = CornerRadius(corner), alpha = 0.97f)
                    tube(colour, Offset.Zero, size, corner, 0.85f)
                }
                .padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 20.dp),
        ) {
            if (title != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SText(title, Modifier.weight(1f).semantics { heading() }, style = Sereno.type.label.lit(colour, 18f), color = colour, maxLines = 1)
                    if (trailing != null) trailing()
                }
                Spacer(Modifier.height(14.dp))
            }
            content()
        }
        if (moving) Canvas(Modifier.matchParentSize()) {
            val f = time.value * 0.045f + seed * 0.13f
            for (k in 0..5) glow(if (k == 0) Color.White else colour, around(size, f - k * 0.008f), (15f - k * 1.4f) * density, alpha = 0.75f - k * 0.11f)
        }
    }
}

@Composable
internal fun NeonHero(h: HeroContent) {
    val type = Sereno.type
    val a = Sereno.atmosphere
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(screenFraction(0.265f)))
        // One picture: glowing letters this size are dear to draw and seldom change.
        Box(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.padding(horizontal = 26.dp, vertical = 16.dp)) {
            RollingNumber(h.temperature, giant(156, 132, h.temperature).lit(a.accent, 56f), color = lerpColor(a.accent, Color.White, 0.55f))
        }
        SText(h.condition, Modifier.padding(horizontal = 20.dp), style = type.title.lit(a.second, 30f), color = lerpColor(a.second, Color.White, 0.4f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Section(null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                NeonFigure(h.highLabel, h.high, a.accent); NeonFigure(h.lowLabel, h.low, a.second); NeonFigure(h.feelsLabel, h.feels, a.ink)
            }
            if (h.nowcast != null) {
                Spacer(Modifier.height(13.dp)); Rule(); Spacer(Modifier.height(13.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pulse(if (h.wet) a.second else Color(0xFF7CF5A8)); Spacer(Modifier.width(10.dp)); SText(h.nowcast, style = type.bodyStrong)
                }
            }
            if (h.narrative != null) { Spacer(Modifier.height(8.dp)); SText(listOfNotNull(h.narrative, h.versusYesterday).joinToString(" "), style = type.body, emphasis = 0.85f) }
        }
    }
}

@Composable
private fun NeonFigure(label: String, value: String, colour: Color) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    SText(value, style = Sereno.type.dataLarge.lit(colour, 16f), color = lerpColor(colour, Color.White, 0.35f))
    SText(label, style = Sereno.type.caption, emphasis = 0.65f)
}

/** Each reading is an arc of tube, lit as far as the reading goes. */
@Composable
internal fun NeonRing(c: Condition) {
    val a = Sereno.atmosphere
    val seen = LocalReveal.current
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val i = c.reading.ordinal
    val colour = c.colour ?: listOf(a.second, a.accent, Color(0xFFFFB02E), Color(0xFFB98CFF), Color(0xFF7CF5A8))[i % 5]
    val lit by animateFloatAsState(if (seen.value > 0.3f) (c.fraction ?: 0f).coerceIn(0f, 1f) else 0f, Sereno.motion.settle(), label = "ring")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                fun arc(sweep: Float, wide: Float, tint: Color, alpha: Float) = drawArc(tint, 135f, sweep, false, alpha = alpha, style = Stroke(wide * density, cap = StrokeCap.Round))
                arc(270f, 2.4f, a.ink, 0.16f)
                val sweep = 270f * lit
                if (sweep > 1f) { arc(sweep, 10f, colour, 0.12f); arc(sweep, 6f, colour, 0.25f); arc(sweep, 2.8f, colour, 1f); arc(sweep, 1.1f, Color.White, 0.75f) }
                val angle = (if (c.direction != null) c.direction.toFloat() + 90f else 135f + sweep) * PI.toFloat() / 180f
                val at = center + Offset(cos(angle), sin(angle)) * (size.minDimension / 2)
                glow(colour, at, 13f * density, alpha = if (moving) 0.65f + 0.35f * sin(time.value * 2.4f + i) else 0.8f)
                drawCircle(Color.White, 2.6f * density, at)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SGlyph(c.glyph, size = 15.dp, tint = colour, emphasis = 1f)
                SText(c.value, style = Sereno.type.dataLarge.copy(fontSize = 22.sp, lineHeight = 25.sp), maxLines = 1)
                SText(c.unit.ifEmpty { " " }, style = Sereno.type.tick, emphasis = 0.7f, maxLines = 1)
            }
        }
        SText(c.label, style = Sereno.type.caption, emphasis = 0.75f, maxLines = 1)
    }
}

@Composable
internal fun NeonNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    val x by animateFloatAsState(selected.toFloat(), Sereno.motion.settle(), label = "tube")
    Row(
        modifier.fillMaxWidth().drawBehind {
            drawRect(Color(0xFF07050F))
            val slot = size.width / items.size
            val c = slot * (x + 0.5f)
            val half = slot * 0.3f
            drawLine(a.ink, Offset(0f, 0f), Offset(size.width, 0f), 1f * density, alpha = 0.18f)
            glow(a.accent, Offset(c, 0f), slot * 0.62f, 46f * density, 0.6f)
            drawLine(a.accent, Offset(c - half, 1.5f * density), Offset(c + half, 1.5f * density), 6f * density, StrokeCap.Round, alpha = 0.35f)
            drawLine(lerpColor(a.accent, Color.White, 0.5f), Offset(c - half, 1.5f * density), Offset(c + half, 1.5f * density), 2.6f * density, StrokeCap.Round)
        }.navigationBarsPadding().height(62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            Item(item, on, { onSelect(i) }, Modifier.weight(1f).fillMaxHeight()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SGlyph(item.glyph, size = 21.dp, tint = if (on) lerpColor(a.accent, Color.White, 0.45f) else a.ink, emphasis = if (on) 1f else 0.5f)
                    Spacer(Modifier.height(3.dp))
                    SText(item.label, style = Sereno.type.dataSmall, color = if (on) lerpColor(a.accent, Color.White, 0.45f) else a.ink, emphasis = if (on) 1f else 0.55f, maxLines = 1)
                }
            }
        }
    }
}
