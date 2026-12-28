package app.sereno.weather.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sereno.weather.R
import app.sereno.weather.domain.model.Condition
import app.sereno.weather.domain.model.WeatherCodes

/**
 * Sereno's iconography: Lucide (ISC licence) throughout, on one 24-unit grid.
 * Interface icons are tinted drawables; weather icons are the same family taken
 * apart into moving pieces, see [GlyphParts].
 */

/** Interface icons. */
enum class Glyph(val res: Int) {
    ChevronRight(R.drawable.ic_chevron_right),
    ChevronLeft(R.drawable.ic_chevron_left),
    ChevronDown(R.drawable.ic_chevron_down),
    Search(R.drawable.ic_search),
    Pin(R.drawable.ic_map_pin),
    Locate(R.drawable.ic_locate_fixed),
    Plus(R.drawable.ic_plus),
    Close(R.drawable.ic_x),
    Gear(R.drawable.ic_sliders_horizontal),
    Play(R.drawable.ic_play),
    Pause(R.drawable.ic_pause),
    Layers(R.drawable.ic_layers),
    Drag(R.drawable.ic_grip_horizontal),
    Sun(R.drawable.ic_sun),
    Droplet(R.drawable.ic_droplet),
    Wind(R.drawable.ic_wind),
    Eye(R.drawable.ic_eye),
    Gauge(R.drawable.ic_gauge),
    Check(R.drawable.ic_check),
    Info(R.drawable.ic_info),
    Warning(R.drawable.ic_triangle_alert),
    Refresh(R.drawable.ic_refresh_cw),
    Download(R.drawable.ic_download),
    Update(R.drawable.ic_circle_arrow_up),
    Palette(R.drawable.ic_palette),
    Share(R.drawable.ic_share_2),
    Flower(R.drawable.ic_flower_2),
    Sunrise(R.drawable.ic_sunrise),
    Sunset(R.drawable.ic_sunset),
    External(R.drawable.ic_external_link),
    Radar(R.drawable.ic_radar),
    Satellite(R.drawable.ic_satellite),
    Lightning(R.drawable.ic_zap),
    Bell(R.drawable.ic_bell),
    Shirt(R.drawable.ic_shirt),
    Umbrella(R.drawable.ic_umbrella),
    Walk(R.drawable.ic_footprints),
    Days(R.drawable.ic_calendar_days),
    Chart(R.drawable.ic_chart_spline),
    MapTab(R.drawable.ic_map),
    Home(R.drawable.ic_house),
    Thermometer(R.drawable.ic_thermometer),
    Droplets(R.drawable.ic_droplets),
    Leaf(R.drawable.ic_leaf),
    Offline(R.drawable.ic_wifi_off),
}

@Composable
fun SGlyph(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = Color.Unspecified,
    emphasis: Float = Emphasis.secondary,
    contentDescription: String? = null,
) {
    val atmosphere = Sereno.atmosphere
    val base = if (tint != Color.Unspecified) tint else atmosphere.ink
    val painter = rememberVectorPainter(ImageVector.vectorResource(glyph.res))

    if (atmosphere.style == DesignStyle.Pixel) return Spacer(
        modifier.size(size).then(if (contentDescription == null) Modifier.clearAndSetSemantics { } else Modifier.semantics { this.contentDescription = contentDescription })
            .drawWithCache {
                val side = 22
                val image = ImageBitmap(side, side)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(side.toFloat(), side.toFloat())) {
                    with(painter) { draw(Size(side.toFloat(), side.toFloat())) }
                }
                // Hard edges: a cell is on or off.
                val pixels = IntArray(side * side)
                image.asAndroidBitmap().run {
                    getPixels(pixels, 0, side, 0, 0, side, side)
                    setPixels(IntArray(pixels.size) { if (pixels[it] ushr 24 > 96) -1 else 0 }, 0, side, 0, 0, side, side)
                }
                onDrawBehind {
                    drawImage(image, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None, colorFilter = ColorFilter.tint(base.copy(alpha = base.alpha * (emphasis + (1f - emphasis) * 0.3f))))
                }
            },
    )
    Image(
        painter = painter,
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(base.copy(alpha = base.alpha * (emphasis + (1f - emphasis) * 0.3f))),
        modifier = modifier
            .size(size)
            .then(if (contentDescription == null) Modifier.clearAndSetSemantics { } else Modifier),
    )
}

// ---------------------------------------------------------------------------
// Weather
// ---------------------------------------------------------------------------

/**
 * Maps a WMO code onto a glyph.
 *
 * Intensity is folded in where the set supports it — heavy rain gets the
 * wind-blown mark, light rain the drizzle one — and left alone where it does
 * not, rather than inventing a distinction the icon cannot carry.
 */
fun weatherIconRes(code: Int?, isDay: Boolean): Int {
    val condition = WeatherCodes.condition(code)
    val intensity = WeatherCodes.intensity(code)
    return when (condition) {
        Condition.Clear -> if (isDay) R.drawable.ic_sun else R.drawable.ic_moon
        Condition.MainlyClear,
        Condition.PartlyCloudy,
        -> if (isDay) R.drawable.ic_cloud_sun else R.drawable.ic_cloud_moon
        Condition.Overcast -> R.drawable.ic_cloudy
        Condition.Fog, Condition.RimeFog -> R.drawable.ic_cloud_fog
        Condition.Drizzle, Condition.FreezingDrizzle -> R.drawable.ic_cloud_drizzle
        Condition.Rain, Condition.FreezingRain ->
            if (intensity >= 2) R.drawable.ic_cloud_rain_wind else R.drawable.ic_cloud_rain
        Condition.RainShowers -> R.drawable.ic_cloud_rain_wind
        Condition.Snow, Condition.SnowShowers -> R.drawable.ic_cloud_snow
        Condition.SnowGrains -> R.drawable.ic_snowflake
        Condition.Thunderstorm -> R.drawable.ic_cloud_lightning
        Condition.ThunderstormHail -> R.drawable.ic_cloud_hail
        Condition.Unknown -> R.drawable.ic_cloud
    }
}

/** The inks an icon is drawn in: at most three, all from the current atmosphere. */
@Composable
internal fun glyphInk(tint: Color = Color.Unspecified, emphasis: Float = 1f): GlyphInk {
    val a = Sereno.atmosphere
    val data = Sereno.data
    val ink = (if (tint != Color.Unspecified) tint else a.ink).let { it.copy(alpha = it.alpha * emphasis) }
    fun part(colour: Color) = if (tint != Color.Unspecified) ink else colour.copy(alpha = colour.alpha * emphasis)
    return remember(a, tint, emphasis) {
        GlyphInk(
            style = a.style,
            ink = ink,
            sun = part(if (a.style == DesignStyle.Pixel) (if (a.dark) Color(0xFFFFD63A) else Color(0xFFF08A1C)) else if (a.style == DesignStyle.Neon) Color(0xFFFFB13B) else if (a.style == DesignStyle.Papercut) a.second else if (a.isPanel) data.uv else a.accent),
            drop = part(if (a.style == DesignStyle.Poster) a.ink else if (a.isPanel) data.precip else if (a.style == DesignStyle.Neon) Color(0xFF35E0FF) else if (a.style == DesignStyle.Pixel) Color(0xFF8FD4FF) else if (a.style == DesignStyle.Papercut) (if (a.dark) Color(0xFF9CC9F0) else Color(0xFF2F7FB5)) else a.second),
            bolt = part(if (a.isPanel && a.style == DesignStyle.Sky) data.uv else a.accent),
            cloudFill = if (a.style == DesignStyle.Watercolour) (if (a.dark) Color(0xFF5F7FB4) else Color(0xFF8FB2CC))
            else if (a.style == DesignStyle.Pixel) (if (a.dark) Color(0xFF6E78B8) else Color(0xFFFFFFFF))
            else if (a.style == DesignStyle.Papercut) {
                if (a.isPanel && !a.dark) Color(0xFFB9D4DE) else Color(0xFFFFFFFF)
            } else a.panel,
            shadow = Color(0xFF1A1420).copy(alpha = 0.28f),
        )
    }
}

/**
 * A weather icon that moves the way its weather does.
 *
 * [animated] costs a redraw per tick, so long lists may switch it off; the icon
 * still writes itself in when its row is revealed.
 */
@Composable
fun WeatherGlyph(
    code: Int?,
    isDay: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color = Color.Unspecified,
    emphasis: Float = Emphasis.primary,
    animated: Boolean = true,
    contentDescription: String? = null,
) {
    val parts = remember(code, isDay) { GlyphParts.forCode(code, isDay) }
    val ink = glyphInk(tint, emphasis)
    val moving = animated && Sereno.motion.ambientEnabled
    val time = LocalAmbient.current
    val reveal = LocalReveal.current
    Canvas(
        modifier
            .size(size)
            .then(
                if (contentDescription == null) Modifier.clearAndSetSemantics { }
                else Modifier.semantics { this.contentDescription = contentDescription },
            ),
    ) {
        drawGlyph(parts, this.size.minDimension, if (moving) time.value else REST, reveal.value.coerceIn(0f, 1f), ink, moving)
    }
}
