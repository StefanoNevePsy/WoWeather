package app.sereno.weather.ui.skin

import app.sereno.weather.design.scene.LocalScene
import app.sereno.weather.design.Mood
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.design.fract
import app.sereno.weather.design.scene.cut
import kotlin.math.sin

/** Everything the top of the Today screen says, already in words. */
data class HeroContent(
    val temperature: String,
    val celsius: Double?,
    val minCelsius: Double?,
    val maxCelsius: Double?,
    val condition: String,
    val code: Int?,
    val isDay: Boolean,
    val high: String,
    val low: String,
    val feels: String,
    /** "3° in più di ieri", or null. */
    val versusYesterday: String?,
    val nowcast: String?,
    val wet: Boolean,
    val narrative: String?,
    val highLabel: String,
    val lowLabel: String,
    val feelsLabel: String,
    /** Converts °C to the user's unit, for dials that draw their own scale. */
    val toUnit: (Float) -> Float,
    val rain: Boolean,
    val storm: Boolean,
    val wind: Boolean,
    val ice: Boolean,
    /** Names of the four warning lamps: rain, storm, wind, ice. */
    val lamps: List<String>,
)

/** The headline. Eight layouts that have nothing in common but the facts. */
@Composable
fun Hero(content: HeroContent) {
    when (Sereno.style) {
        DesignStyle.Sky -> SkyHero(content)
        DesignStyle.Papercut -> PaperHero(content)
        DesignStyle.Poster -> PosterHero(content)
        DesignStyle.Dials -> DialHero(content)
        DesignStyle.Phosphor -> PhosphorHero(content)
        DesignStyle.Watercolour -> WashHero(content)
        DesignStyle.Neon -> NeonHero(content)
        DesignStyle.Pixel -> PixelHero(content)
    }
}

@Composable
internal fun screenFraction(f: Float) = (LocalConfiguration.current.screenHeightDp * f).dp

// --- Sky -------------------------------------------------------------------------

@Composable
private fun SkyHero(h: HeroContent) {
    val type = Sereno.type
    Column(
        Modifier.fillMaxWidth().heightIn(min = screenFraction(0.60f)).padding(horizontal = 22.dp).padding(bottom = 26.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Spacer(Modifier.height(96.dp))
        if (h.nowcast != null) NowcastPill(h)
        Spacer(Modifier.height(6.dp))
        RollingNumber(h.temperature, giant(136, 130, h.temperature))
        SText(h.condition, style = type.title)
        Spacer(Modifier.height(8.dp))
        SText("${h.highLabel} ${h.high}   ${h.lowLabel} ${h.low}   ·   ${h.feelsLabel} ${h.feels}", style = type.data)
        if (h.narrative != null) {
            Spacer(Modifier.height(16.dp))
            SText(listOfNotNull(h.narrative, h.versusYesterday).joinToString(" "), style = type.narrative.copy(fontSize = 21.sp, lineHeight = 28.sp))
        }
    }
}

@Composable
private fun NowcastPill(h: HeroContent) {
    val a = Sereno.atmosphere
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(a.skyTop.copy(alpha = 0.62f))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(start = 11.dp, end = 15.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pulse(if (h.wet) a.second else Color(0xFF9BE7B4))
        Spacer(Modifier.width(9.dp))
        SText(h.nowcast.orEmpty(), style = Sereno.type.bodyStrong, maxLines = 2)
    }
}

/** A live dot with a ring leaving it: this line is about right now. */
@Composable
fun Pulse(colour: Color, modifier: Modifier = Modifier) {
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    Canvas(modifier.size(14.dp).clearAndSetSemantics { }) {
        val r = size.minDimension * 0.24f
        if (moving) {
            val p = fract(time.value * 0.7f)
            drawCircle(colour, r + size.minDimension * 0.28f * p, alpha = (1f - p) * 0.7f, style = Stroke(1.5f * density))
        }
        drawCircle(colour, r)
    }
}

/** Skies so light that white card would vanish against them. */
private val PaleMoods = setOf(Mood.Snow, Mood.Fog, Mood.Overcast)

// --- Papercut ----------------------------------------------------------------------

@Composable
private fun PaperHero(h: HeroContent) {
    val type = Sereno.type
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    Column(
        Modifier.fillMaxWidth().heightIn(min = screenFraction(0.62f)).padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(screenFraction(0.145f) - 12.dp))
        // Digits cut from card: the same shape three times, falling away.
        // Kept as one picture: four sets of giant digits are costly to draw and seldom change.
        Box(Modifier.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.padding(12.dp)) {
            val big = giant(148, 150, h.temperature)
            listOf(9f, 6f, 3f).forEach { drop ->
                Box(Modifier.offset(x = (drop * 0.45f).dp, y = drop.dp).clearAndSetSemantics { }) {
                    RollingNumber(h.temperature, big, color = Color(0xFF14101F).copy(alpha = 0.13f))
                }
            }
            RollingNumber(h.temperature, big, color = if (a.dark) Color(0xFFFFF1CF) else if (LocalScene.current.mood in PaleMoods) Color(0xFF2B5C78) else Color(0xFFFFFDF7))
        }
        Box(
            Modifier
                .graphicsLayer { rotationZ = -2f + sin(time.value * 0.9f) * 0.7f }
                .drawWithCache {
                    val ribbon = androidx.compose.ui.graphics.Path().apply {
                        val n = 13f * density
                        moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width - n, size.height / 2); lineTo(size.width, size.height)
                        lineTo(0f, size.height); lineTo(n, size.height / 2); close()
                    }
                    val piece = app.sereno.weather.design.scene.Cutout(ribbon, if (a.dark) Color(0xFFD9822B) else a.accent, 5f)
                    onDrawBehind { cut(piece) }
                }
                .padding(horizontal = 34.dp, vertical = 9.dp),
        ) { SText(h.condition, style = type.title.copy(fontSize = 23.sp), color = Color(0xFFFFFDF5), textAlign = TextAlign.Center) }
        Spacer(Modifier.weight(1f, fill = false).height(screenFraction(0.075f)))
        Section(null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Figure(h.highLabel, h.high); Figure(h.lowLabel, h.low); Figure(h.feelsLabel, h.feels)
            }
            if (h.nowcast != null) {
                Spacer(Modifier.height(14.dp)); Rule(); Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SGlyph(if (h.wet) Glyph.Umbrella else Glyph.Check, size = 24.dp, tint = Sereno.atmosphere.accent, emphasis = 1f)
                    Spacer(Modifier.width(12.dp))
                    SText(h.nowcast, style = type.bodyStrong)
                }
            }
            if (h.narrative != null) {
                Spacer(Modifier.height(10.dp))
                SText(listOfNotNull(h.narrative, h.versusYesterday).joinToString(" "), style = type.narrative)
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    SText(value, style = Sereno.type.dataLarge)
    SText(label, style = Sereno.type.caption, emphasis = 0.6f)
}

// --- Poster ----------------------------------------------------------------------------

@Composable
private fun PosterHero(h: HeroContent) {
    val type = Sereno.type
    val a = Sereno.atmosphere
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(screenFraction(0.27f)))
        // Set solid and hung off the left edge, as wood type would be.
        RollingNumber(
            h.temperature,
            giant(268, 226, h.temperature),
            Modifier.offset(x = (-9).dp),
        )
        Row(Modifier.fillMaxWidth().background(a.ink).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SText(h.condition, Modifier.weight(1f).padding(end = 12.dp), style = type.title.copy(fontSize = 34.sp, lineHeight = 35.sp), color = a.skyMid, maxLines = 2)
            Column(horizontalAlignment = Alignment.End) {
                SText("${h.highLabel} ${h.high}", style = type.data, color = a.skyMid)
                SText("${h.lowLabel} ${h.low}", style = type.data, color = a.skyMid)
            }
        }
        Spacer(Modifier.height(16.dp))
        if (h.nowcast != null) SText(h.nowcast, style = type.headline.copy(fontSize = 24.sp, lineHeight = 28.sp))
        if (h.narrative != null) {
            Spacer(Modifier.height(8.dp))
            SText(listOfNotNull(h.narrative, h.versusYesterday).joinToString(" "), style = type.body)
        }
        Spacer(Modifier.height(30.dp))
    }
}

// --- Dials --------------------------------------------------------------------------------

@Composable
private fun DialHero(h: HeroContent) {
    val a = Sereno.atmosphere
    val data = Sereno.data
    val type = Sereno.type
    Spacer(Modifier.height(10.dp))
    Section(null) {
        val metric = h.toUnit(45f) < 60f
        val face = Face(
            min = if (metric) -20f else 0f, max = if (metric) 45f else 110f, major = if (metric) 10f else 20f, minor = if (metric) 5 else 4,
            zones = listOf(
                Triple(if (metric) -20f else 0f, h.toUnit(0f), data.cool),
                Triple(h.toUnit(32f), if (metric) 45f else 110f, data.severe),
            ),
            caption = "Temp", unit = if (metric) "°C" else "°F",
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(312.dp), contentAlignment = Alignment.Center) {
                Gauge(
                    h.celsius?.let { h.toUnit(it.toFloat()).toDouble() }, face, Modifier.fillMaxWidth(), large = true,
                    bugs = listOfNotNull(
                        h.minCelsius?.let { h.toUnit(it.toFloat()) to data.cool },
                        h.maxCelsius?.let { h.toUnit(it.toFloat()) to data.warm },
                    ),
                )
                // The digital read-out, sunk into the lower face.
                Box(Modifier.offset(y = 82.dp)) { Lcd { RollingNumber(h.temperature, type.dataLarge.copy(fontSize = 30.sp), color = lcdInk(a.dark)) } }
            }
        }
        Spacer(Modifier.height(14.dp))
        CapTextSize(if (LocalConfiguration.current.screenWidthDp < 380) 0.9f else 1f) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val m = Modifier.weight(1f)
            Lamp(h.lamps[0], h.rain, data.precip, m); Lamp(h.lamps[1], h.storm, data.severe, m)
            Lamp(h.lamps[2], h.wind, data.caution, m); Lamp(h.lamps[3], h.ice, data.cool, m)
        } }
        Spacer(Modifier.height(12.dp))
        Lcd(Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherGlyph(h.code, h.isDay, size = 24.dp, tint = lcdInk(a.dark))
                    Spacer(Modifier.width(8.dp))
                    SText(h.condition.uppercase(), Modifier.weight(1f), style = type.data, color = lcdInk(a.dark), maxLines = 2)
                    SText("${h.high} / ${h.low}", style = type.dataSmall, color = lcdInk(a.dark))
                }
                Spacer(Modifier.height(6.dp))
                Marquee(listOfNotNull(h.nowcast, h.narrative, h.versusYesterday).joinToString("   +++   "), type.dataSmall, lcdInk(a.dark))
            }
        }
    }
}

@Composable
private fun Marquee(text: String, style: androidx.compose.ui.text.TextStyle, colour: Color) {
    // With motion off the message wraps instead: a frozen ticker hides its end.
    if (Sereno.motion.reduceMotion) SText(text, style = style, color = colour)
    else SText(
        text, Modifier.basicMarquee(iterations = Int.MAX_VALUE, animationMode = MarqueeAnimationMode.Immediately, repeatDelayMillis = 1200, velocity = 42.dp),
        style = style, color = colour, maxLines = 1,
    )
}

internal fun lcdInk(dark: Boolean) = if (dark) Color(0xFFFFB25A) else Color(0xFF20281A)

/** A small recessed display. */
@Composable
internal fun Lcd(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dark = Sereno.atmosphere.dark
    Box(
        modifier
            .drawWithCache {
                onDrawBehind {
                    val r = CornerRadius(4f * density)
                    drawRoundRect(if (dark) Color(0xFF150D05) else Color(0xFFC3CDB0), cornerRadius = r)
                    drawRoundRect(Color.Black, cornerRadius = r, alpha = if (dark) 0.8f else 0.35f, style = Stroke(1.6f * density))
                    drawRect(Color.Black, Offset(0f, 0f), Size(size.width, 3f * density), alpha = 0.16f)
                }
            }
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) { content() }
}

/** An annunciator: dark until it has something to say, then it blinks once a second. */
@Composable
private fun Lamp(label: String, on: Boolean, colour: Color, modifier: Modifier) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val warm by animateFloatAsState(if (on) 1f else 0f, Sereno.motion.fade(500), label = "lamp")
    Box(
        modifier
            .height(30.dp)
            .drawWithCache {
                onDrawBehind {
                    val r = CornerRadius(3f * density)
                    val blink = if (moving) 0.72f + 0.28f * (if (fract(time.value * 0.8f) < 0.6f) 1f else 0f) else 1f
                    drawRoundRect(if (a.dark) Color(0xFF0B0C0D) else Color(0xFFCFCABE), cornerRadius = r)
                    drawRoundRect(colour, cornerRadius = r, alpha = warm * blink)
                    drawRoundRect(Color.Black, cornerRadius = r, style = Stroke(1.2f * density), alpha = 0.45f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        SText(label, style = Sereno.type.label, color = if (on) (if (a.dark) Color(0xFF14100A) else Color.White) else a.ink, emphasis = if (on) 1f else 0.1f)
    }
}

// --- Phosphor -----------------------------------------------------------------------------------

@Composable
private fun PhosphorHero(h: HeroContent) {
    val type = Sereno.type
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherGlyph(h.code, h.isDay, size = 172.dp, animated = true)
            Spacer(Modifier.width(10.dp))
            RollingNumber(h.temperature, giant(158, 130, h.temperature))
        }
        Spacer(Modifier.height(10.dp))
        Typed(
            listOfNotNull(
                "> ${h.condition.uppercase()}",
                "> ${h.highLabel.uppercase()} ${h.high}  ${h.lowLabel.uppercase()} ${h.low}  ${h.feelsLabel.uppercase()} ${h.feels}",
                h.nowcast?.let { "> $it" },
                h.narrative?.let { "> $it" },
                h.versusYesterday?.let { "> $it" },
            ).joinToString("\n"),
            type.body,
        )
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * The headline number's type. It ignores the system text size, being several
 * times larger than any setting would make it, and shrinks when a minus sign
 * or a third digit would push it off the screen.
 */
@Composable
internal fun giant(size: Int, line: Int, text: String): androidx.compose.ui.text.TextStyle {
    val scale = minOf(1f, 3.1f / text.length) * minOf(1f, LocalConfiguration.current.screenWidthDp / 400f) / LocalDensity.current.fontScale
    return Sereno.type.display.copy(fontSize = (size * scale).sp, lineHeight = (line * scale).sp)
}
