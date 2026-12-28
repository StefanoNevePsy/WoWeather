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

/*
 * Watercolour: everything lies on one sheet of paper. Titles are written over a
 * pull of the brush, quantities are how much pigment there is.
 */

internal val PIGMENTS = listOf(Color(0xFF4E9FD1), Color(0xFFE0913A), Color(0xFF7C9A45), Color(0xFFC65A4A), Color(0xFF7A6BB0), Color(0xFF3E9A8C))

@Composable
internal fun WashSection(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, seen: RevealState, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) {
    val a = Sereno.atmosphere
    val seed = remember(title) { title.hashCode() and 0xFFFF }
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 28.dp, bottom = 10.dp)) {
        if (title != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SText(
                        title,
                        Modifier
                            .drawBehind {
                                // Painted from left to right as the section comes into view.
                                val p = seen.progress.value.coerceIn(0f, 1f)
                                val over = 16f * density
                                clipRect(-over, -size.height, -over + (size.width + over * 2) * p, size.height * 2) {
                                    wash(
                                        Pigment.strokes[seed % 3], PIGMENTS[seed % PIGMENTS.size],
                                        Rect(-over, size.height * 0.30f, size.width + over, size.height * 1.12f), if (a.dark) 0.55f else 0.5f,
                                    )
                                }
                            }
                            .semantics { heading() },
                        style = Sereno.type.label.copy(lineHeight = 32.sp), maxLines = 1,
                    )
                }
                if (trailing != null) trailing()
            }
            Spacer(Modifier.height(16.dp))
        }
        content()
    }
}

/** The page the sections lie on: its top edge is where the painting was left to run out. */
internal fun Modifier.washSheet(paper: Color): Modifier = drawWithCache {
    val fade = 30f * density
    onDrawBehind {
        drawRect(paper, Offset(0f, fade), Size(size.width, size.height - fade))
        // The same crest that hills have, in paper white.
        clipRect(0f, -fade, size.width, fade + 1) {
            for (i in 0..2) wash(Pigment.ridges[i], paper, Rect(-20f, -fade * (0.9f - 0.35f * i), size.width + 20f, fade * 7f), 1f)
        }
    }
}

@Composable
internal fun WashHero(h: HeroContent) {
    val type = Sereno.type
    val a = Sereno.atmosphere
    Column(Modifier.fillMaxWidth().heightIn(min = screenFraction(0.66f)).padding(horizontal = 24.dp).padding(bottom = 56.dp)) {
        Spacer(Modifier.height(screenFraction(0.20f)))
        Box(Modifier.graphicsLayer { rotationZ = -3f; transformOrigin = TransformOrigin(0f, 0.5f) }) {
            RollingNumber(h.temperature, giant(206, 158, h.temperature))
        }
        Spacer(Modifier.height(34.dp))
        // Paper left bare for writing on.
        Column(
            Modifier.fillMaxWidth().drawWithCache {
                val d = density
                val k = 0.35f
                val (wide, tall) = size
                val area = Rect(-24f * d, -60f * d, size.width + 24f * d, size.height + 62f * d)
                val bare = picture(Rect(0f, 0f, area.width * k, area.height * k), d) {
                    for (i in 0..2) {
                        val r = Rect((-150f + 30f * i) * d, (-52f - 10f * i) * d, wide + (90f + 30f * i) * d, tall + (62f - 6f * i) * d).translate(-area.left, -area.top)
                        wash(Pigment.blots[3 - i], a.skyTop, Rect(r.left * k, r.top * k, r.right * k, r.bottom * k), 1f)
                    }
                }
                onDrawBehind {
                    drawImage(bare, dstOffset = androidx.compose.ui.unit.IntOffset(area.left.toInt(), area.top.toInt()), dstSize = androidx.compose.ui.unit.IntSize(area.width.toInt(), area.height.toInt()))
                }
            },
        ) {
            SText(h.condition, style = type.title.copy(fontSize = 40.sp, lineHeight = 40.sp), color = a.accent)
            SText("${h.highLabel} ${h.high}   ${h.lowLabel} ${h.low}   ${h.feelsLabel} ${h.feels}", style = type.bodyStrong)
            if (h.nowcast != null) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                SGlyph(if (h.wet) Glyph.Umbrella else Glyph.Check, size = 21.dp, tint = a.accent, emphasis = 1f)
                Spacer(Modifier.width(9.dp))
                SText(h.nowcast, style = type.body)
            }
            if (h.narrative != null) {
                Spacer(Modifier.height(8.dp))
                SText(listOfNotNull(h.narrative, h.versusYesterday).joinToString(" "), style = type.title.copy(fontSize = 27.sp, lineHeight = 28.sp, letterSpacing = 0.sp))
            }
        }
    }
}

/** A well of colour in a paint box: the fuller the reading, the further it has spread. */
@Composable
internal fun WashWell(c: Condition) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val seen = LocalReveal.current
    val moving = Sereno.motion.ambientEnabled
    val i = c.reading.ordinal
    val colour = c.colour ?: PIGMENTS[i % PIGMENTS.size]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).drawBehind {
            val t = if (moving) time.value else REST
            val spread = (0.34f + 0.30f * (c.fraction ?: 0.5f)) * seen.value.coerceIn(0f, 1f) * (1f + 0.025f * sin(t * 0.6f + i))
            val r = size.width * spread
            val at = Offset(size.width * 0.34f, size.height * 0.5f)
            wash(Pigment.blots[i % 4], colour, Rect(at.x - r, at.y - r * 0.78f, at.x + r, at.y + r * 0.78f), if (a.dark) 0.5f else 0.42f)
            if (c.direction != null) {
                val s = 13f * density
                val p = Offset(size.width * 0.74f, size.height * 0.5f)
                drawContext.transform.rotate(c.direction.toFloat() + 180f, p)
                drawLine(a.ink, p + Offset(0f, s), p - Offset(0f, s), 1.7f * density, StrokeCap.Round)
                drawLine(a.ink, p - Offset(0f, s), p + Offset(-s * 0.5f, -s * 0.35f), 1.7f * density, StrokeCap.Round)
                drawLine(a.ink, p - Offset(0f, s), p + Offset(s * 0.5f, -s * 0.35f), 1.7f * density, StrokeCap.Round)
                drawContext.transform.rotate(-c.direction.toFloat() - 180f, p)
            }
        }.padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SText(c.label, style = Sereno.type.caption, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom) {
                SText(c.value, style = Sereno.type.title.copy(fontSize = 40.sp, lineHeight = 38.sp), maxLines = 1)
                if (c.unit.isNotEmpty()) SText(" ${c.unit}", Modifier.padding(bottom = 3.dp), style = Sereno.type.caption, maxLines = 1)
            }
            SText(c.detail ?: " ", style = Sereno.type.caption, emphasis = 0.7f, maxLines = 1)
        }
    }
}

@Composable
internal fun WashNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    val x by animateFloatAsState(selected.toFloat(), Sereno.motion.settle(), label = "brush")
    Row(
        modifier.fillMaxWidth()
            .drawWithCache {
                val lip = 14f * density
                onDrawBehind {
                    drawRect(a.panel, Offset(0f, 2f * density), size)
                    clipRect(0f, -lip, size.width, lip) { for (i in 0..1) wash(Pigment.ridges[i + 1], a.panel, Rect(-30f, -lip * (1f - 0.3f * i), size.width + 30f, lip * 7), 1f) }
                    val slot = size.width / items.size
                    val c = slot * (x + 0.5f)
                    // The brush lifts slightly while it travels.
                    val travel = 1f - 0.5f * abs(x - x.roundToInt()) * 2f
                    wash(Pigment.blots[0], PIGMENTS[(x.roundToInt()).coerceIn(0, 3)], Rect(c - slot * 0.52f, -4f * density, c + slot * 0.52f, 62f * density), (if (a.dark) 0.62f else 0.5f) * travel)
                }
            }
            .navigationBarsPadding().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            Item(item, on, { onSelect(i) }, Modifier.weight(1f).fillMaxHeight()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SGlyph(item.glyph, size = 21.dp, tint = a.ink, emphasis = if (on) 1f else 0.6f)
                    SText(item.label, style = Sereno.type.label.copy(fontSize = 20.sp, lineHeight = 21.sp), emphasis = if (on) 1f else 0.7f, maxLines = 1)
                }
            }
        }
    }
}
