package app.sereno.weather.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.Pressable
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Touch
import app.sereno.weather.design.scene.Pigment
import app.sereno.weather.design.scene.cut
import app.sereno.weather.design.scene.glow
import app.sereno.weather.design.scene.wash
import app.sereno.weather.ui.skin.pixelFrame
import app.sereno.weather.ui.skin.tube
import androidx.compose.ui.graphics.drawscope.clipRect
import app.sereno.weather.ui.skin.handCut
import app.sereno.weather.ui.skin.luminance

/** Text that stays readable on a solid patch of [on]. */
internal fun inkOn(on: Color): Color = if (luminance(on) > 0.42f) Color(0xFF14110F) else Color(0xFFFFFDF7)

/** One choice out of a few, with a marker that travels to the new one. */
@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    if (options.isEmpty()) return
    val a = Sereno.atmosphere
    val style = Sereno.style
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(modifier.fillMaxWidth().drawBehind { track(a) }.padding(if (style == DesignStyle.Poster || style == DesignStyle.Phosphor) 0.dp else 4.dp)) {
        val slot = maxWidth / options.size
        val x by animateDpAsState(slot * index, Sereno.motion.settle(), label = "segment")
        Box(Modifier.offset(x = x).width(slot).height(height).drawWithCache {
            val paper = if (style == DesignStyle.Papercut) app.sereno.weather.design.scene.Cutout(handCut(size, density, 41, 1.2f), a.accent, 3f) else null
            onDrawBehind { marker(a, paper) }
        })
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, option ->
                val on = i == index
                val text = label(option)
                Pressable(
                    { onSelect(option) },
                    Modifier.weight(1f).height(height).semantics { contentDescription = text; this.selected = on; role = Role.RadioButton },
                    contentAlignment = Alignment.Center, pressScale = 0.98f,
                ) {
                    val colour = when (style) {
                        DesignStyle.Poster, DesignStyle.Phosphor -> if (on) a.skyMid else a.ink
                        DesignStyle.Neon -> if (on) app.sereno.weather.design.lerpColor(a.accent, Color.White, 0.5f) else a.ink
                        DesignStyle.Pixel -> if (on) app.sereno.weather.ui.skin.PixelLine else a.ink
                        DesignStyle.Papercut -> if (on) inkOn(a.accent) else a.ink
                        else -> a.ink
                    }
                    SText(
                        if (style == DesignStyle.Dials) text.uppercase() else text,
                        style = Sereno.type.dataSmall, color = colour, emphasis = if (on || style == DesignStyle.Poster) 1f else 0.6f, maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun DrawScope.track(a: Atmosphere) {
    val d = density
    when (a.style) {
        DesignStyle.Sky -> drawRoundRect(a.ink, cornerRadius = CornerRadius(size.height / 2), alpha = if (a.dark) 0.09f else 0.06f)
        DesignStyle.Papercut -> drawRoundRect(a.ink, cornerRadius = CornerRadius(6f * d), alpha = 0.09f)
        DesignStyle.Poster -> drawRect(a.ink, style = Stroke(2f * d))
        DesignStyle.Dials -> {
            drawRoundRect(if (a.dark) Color(0xFF0B0C0D) else Color(0xFFBDB7A9), cornerRadius = CornerRadius(7f * d))
            drawRoundRect(Color.Black, cornerRadius = CornerRadius(7f * d), alpha = 0.3f, style = Stroke(1f * d))
        }
        DesignStyle.Phosphor -> drawRect(a.ink, style = Stroke(1.3f * d), alpha = 0.7f)
        DesignStyle.Watercolour -> drawLine(a.ink, Offset(0f, size.height - 2f * d), Offset(size.width, size.height - 2f * d), 1.3f * d, alpha = 0.35f)
        DesignStyle.Neon -> { drawRoundRect(Color.Black, cornerRadius = CornerRadius(13f * d), alpha = 0.5f); drawRoundRect(a.ink, cornerRadius = CornerRadius(13f * d), alpha = 0.2f, style = Stroke(1f * d)) }
        DesignStyle.Pixel -> pixelFrame(if (a.dark) Color(0xFF18163F) else Color(0xFFE4D2AC), app.sereno.weather.ui.skin.PixelLine, Color.Transparent)
    }
}

private fun DrawScope.marker(a: Atmosphere, paper: app.sereno.weather.design.scene.Cutout?) {
    val d = density
    when (a.style) {
        DesignStyle.Sky -> {
            drawRoundRect(Color.Black, Offset(0f, 1.5f * d), size, CornerRadius(size.height / 2), alpha = 0.10f)
            drawRoundRect(if (a.dark) Color(0xFF33425A) else Color.White, cornerRadius = CornerRadius(size.height / 2))
        }
        DesignStyle.Papercut -> cut(paper!!)
        DesignStyle.Poster, DesignStyle.Phosphor -> drawRect(a.ink)
        DesignStyle.Watercolour -> wash(Pigment.strokes[2], a.accent, androidx.compose.ui.geometry.Rect(-4f * d, size.height * 0.08f, size.width + 4f * d, size.height), 0.42f)
        DesignStyle.Neon -> { drawRoundRect(a.accent, cornerRadius = CornerRadius(10f * d), alpha = 0.16f); tube(a.accent, Offset(1.5f * d, 1.5f * d), Size(size.width - 3f * d, size.height - 3f * d), 9f * d) }
        DesignStyle.Pixel -> pixelFrame(Color(0xFFFFD63A), app.sereno.weather.ui.skin.PixelLine, Color(0xFFFFF4B0))
        DesignStyle.Dials -> {
            val face = if (a.dark) listOf(Color(0xFF4A4F53), Color(0xFF2B2E31)) else listOf(Color(0xFFFFFFFF), Color(0xFFE2DDD1))
            drawRoundRect(Brush.verticalGradient(face), cornerRadius = CornerRadius(5f * d))
            drawRect(a.accent, Offset(size.width / 2 - 8f * d, size.height - 5f * d), Size(16f * d, 2f * d))
        }
    }
}

/** A setting that is on or off. The whole row is the target. */
@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Touch.min)
            .toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SText(label, style = Sereno.type.bodyStrong)
            if (detail != null) SText(detail, style = Sereno.type.caption, emphasis = 0.55f)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked)
    }
}

@Composable
private fun Switch(on: Boolean) {
    val a = Sereno.atmosphere
    val p by animateFloatAsState(if (on) 1f else 0f, Sereno.motion.settle(), label = "switch")
    if (Sereno.style == DesignStyle.Phosphor) { SText(if (on) "[X]" else "[ ]", style = Sereno.type.bodyStrong); return }
    Canvas(Modifier.width(52.dp).height(30.dp)) {
        val d = density
        val r = size.height / 2
        when (a.style) {
            DesignStyle.Poster -> {
                drawRect(a.ink, style = Stroke(2.5f * d))
                val s = size.height - 10f * d
                drawRect(if (on) a.accent else a.ink, Offset(5f * d + p * (size.width - s - 10f * d), 5f * d), Size(s, s))
            }
            DesignStyle.Dials -> {
                // A toggle lever, seen from the front.
                drawRoundRect(if (a.dark) Color(0xFF0B0C0D) else Color(0xFFBDB7A9), cornerRadius = CornerRadius(r))
                val hinge = Offset(size.width / 2, r)
                val tip = Offset(size.width * (0.2f + 0.6f * p), r)
                drawLine(Color(0xFF8F9498), hinge, tip, 7f * d, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8C9094)), tip - Offset(3f * d, 3f * d), 11f * d), 9f * d, tip)
                drawCircle(a.accent, 2.5f * d, Offset(size.width - 6f * d, 5f * d), alpha = p.coerceIn(0.15f, 1f))
            }
            DesignStyle.Pixel -> {
                pixelFrame(if (on) Color(0xFF3C9C40) else a.ink.copy(alpha = 0.35f), app.sereno.weather.ui.skin.PixelLine, Color.White.copy(alpha = 0.4f))
                pixelFrame(Color.White, app.sereno.weather.ui.skin.PixelLine, Color.White, at = Offset(p * (size.width - size.height), 0f), box = Size(size.height, size.height))
            }
            DesignStyle.Neon -> {
                val colour = app.sereno.weather.design.lerpColor(a.ink.copy(alpha = 0.35f), a.accent, p)
                tube(colour, Offset(2f * d, 2f * d), Size(size.width - 4f * d, size.height - 4f * d), r, 0.35f + 0.65f * p.coerceIn(0f, 1f))
                val at = Offset(r + p * (size.width - size.height), r)
                glow(a.accent, at, r * 1.3f, alpha = p)
                drawCircle(Color.White, r - 8f * d, at, alpha = 0.5f + 0.5f * p.coerceIn(0f, 1f))
            }
            DesignStyle.Watercolour -> {
                // An outline in pen; switching on fills it with colour from the left.
                clipRect(right = size.width * (0.5f + 0.5f * p.coerceIn(0f, 1f))) { wash(Pigment.blots[0], a.accent, androidx.compose.ui.geometry.Rect(-10f * d, -8f * d, size.width + 10f * d, size.height + 8f * d), p.coerceIn(0f, 1f) * 0.8f) }
                drawRoundRect(a.ink, Offset(d, d), Size(size.width - 2f * d, size.height - 2f * d), CornerRadius(r), Stroke(1.5f * d))
                val at = Offset(r + p * (size.width - size.height), r)
                drawCircle(a.panel, r - 6f * d, at); drawCircle(a.ink, r - 6f * d, at, style = Stroke(1.5f * d))
            }
            else -> {
                val off = a.ink.copy(alpha = if (a.dark) 0.25f else 0.2f)
                drawRoundRect(app.sereno.weather.design.lerpColor(off, a.accent, p), cornerRadius = CornerRadius(r))
                val at = Offset(r + p * (size.width - size.height), r)
                drawCircle(Color.Black, r - 3f * d, at + Offset(0f, 1.5f * d), alpha = 0.22f)
                drawCircle(Color.White, r - 3.5f * d, at)
            }
        }
    }
}

/** The one button shape of each language. */
@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val a = Sereno.atmosphere
    val style = Sereno.style
    val fill = when {
        style == DesignStyle.Dials -> if (a.dark) Color(0xFF3A3E42) else Color(0xFFF7F4EC)
        primary -> if (style == DesignStyle.Poster || style == DesignStyle.Phosphor) a.ink else a.accent
        else -> Color.Transparent
    }
    val ink = if (style == DesignStyle.Watercolour || style == DesignStyle.Neon) a.ink else if (style == DesignStyle.Pixel) (if (primary) app.sereno.weather.ui.skin.PixelLine else a.ink) else if (fill == Color.Transparent) a.ink else if (style == DesignStyle.Poster || style == DesignStyle.Phosphor) a.skyMid else inkOn(fill)
    Pressable(onClick, modifier.heightIn(min = Touch.min).graphicsLayer { if (!enabled) alpha = 0.45f }, enabled = enabled, contentAlignment = Alignment.Center, onClickLabel = label) {
        Row(
            Modifier
                .drawWithCache {
                    val sheet = if (style == DesignStyle.Papercut) app.sereno.weather.design.scene.Cutout(handCut(size, density, label.length + 50, 1.2f), if (primary) fill else a.panel, if (primary) 4f else 3f) else null
                    onDrawBehind {
                        val d = density
                        when (style) {
                            DesignStyle.Watercolour -> wash(Pigment.strokes[label.length % 3], if (primary) a.accent else a.second, androidx.compose.ui.geometry.Rect(-10f * d, -5f * d, size.width + 10f * d, size.height + 5f * d), if (primary) 0.55f else 0.28f)
                            DesignStyle.Neon -> { drawRoundRect(a.accent, cornerRadius = CornerRadius(12f * d), alpha = if (primary) 0.2f else 0f); tube(if (primary) a.accent else a.ink, Offset.Zero, size, 12f * d, if (primary) 1f else 0.45f) }
                            DesignStyle.Pixel -> pixelFrame(if (primary) Color(0xFFFFD63A) else a.panel, app.sereno.weather.ui.skin.PixelLine, if (primary) Color(0xFFFFF4B0) else Color.White.copy(alpha = 0.5f))
                            DesignStyle.Sky -> if (primary) drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
                            else drawRoundRect(a.ink, cornerRadius = CornerRadius(size.height / 2), alpha = 0.09f)
                            DesignStyle.Papercut -> cut(sheet!!)
                            DesignStyle.Poster, DesignStyle.Phosphor -> if (primary) drawRect(fill) else drawRect(a.ink, style = Stroke(2f * d))
                            DesignStyle.Dials -> {
                                drawRoundRect(Color.Black, Offset(0f, 3f * d), size, CornerRadius(6f * d), alpha = 0.4f)
                                drawRoundRect(Brush.verticalGradient(listOf(app.sereno.weather.design.lerpColor(fill, Color.White, 0.14f), fill)), cornerRadius = CornerRadius(6f * d))
                                if (primary) drawRect(a.accent, Offset(0f, size.height * 0.28f), Size(3f * d, size.height * 0.44f))
                            }
                        }
                    }
                }
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) { SGlyph(glyph, size = 18.dp, tint = ink, emphasis = 1f); Spacer(Modifier.width(9.dp)) }
            SText(if (style == DesignStyle.Phosphor || style == DesignStyle.Dials) label.uppercase() else label, style = Sereno.type.bodyStrong, color = ink, maxLines = 1)
        }
    }
}

/** A thin track showing how far something has got. */
@Composable
fun ProgressTrack(fraction: Float, modifier: Modifier = Modifier) {
    val a = Sereno.atmosphere
    val p by animateFloatAsState(fraction.coerceIn(0f, 1f), Sereno.motion.fade(300), label = "progress")
    Canvas(modifier.fillMaxWidth().height(if (a.style == DesignStyle.Poster) 14.dp else 8.dp)) {
        val r = if (!a.style.blocky && a.style != DesignStyle.Dials) CornerRadius(size.height / 2) else CornerRadius.Zero
        drawRoundRect(a.ink, cornerRadius = r, alpha = 0.16f)
        if (a.style == DesignStyle.Phosphor || a.style == DesignStyle.Dials || a.style == DesignStyle.Pixel) {
            val n = 28
            for (i in 0 until (n * p).toInt()) drawRect(a.accent, Offset(i * size.width / n, 0f), Size(size.width / n * 0.74f, size.height))
        } else drawRoundRect(a.accent, size = Size(size.width * p, size.height), cornerRadius = r)
    }
}
