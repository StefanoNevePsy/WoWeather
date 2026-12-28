package app.sereno.weather.ui.map

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.sereno.weather.data.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

/** What the map paints. */
enum class FieldMetric(val apiField: String) {
    Precipitation("precipitation"),
    Cloud("cloud_cover"),
    Wind("wind_gusts_10m"),
}

/**
 * A gridded forecast field over a geographic box, through time.
 *
 * Values are stored flat, indexed `hour * width * height + row * width + column`,
 * with row 0 at the *north* edge so the layout matches screen space directly.
 */
class WeatherField(
    val bounds: GeoBounds,
    val width: Int,
    val height: Int,
    val startEpoch: Long,
    val hourCount: Int,
    private val values: FloatArray,
    val metric: FieldMetric,
) {
    fun valueAt(hour: Int, column: Int, row: Int): Float {
        val h = hour.coerceIn(0, hourCount - 1)
        val c = column.coerceIn(0, width - 1)
        val r = row.coerceIn(0, height - 1)
        return values[h * width * height + r * width + c]
    }

    /** Bilinear sample in normalised grid space, for rendering between nodes. */
    fun sample(hour: Int, u: Float, v: Float): Float {
        val x = (u * (width - 1)).coerceIn(0f, (width - 1).toFloat())
        val y = (v * (height - 1)).coerceIn(0f, (height - 1).toFloat())
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = (x0 + 1).coerceAtMost(width - 1)
        val y1 = (y0 + 1).coerceAtMost(height - 1)
        val fx = x - x0
        val fy = y - y0

        val top = valueAt(hour, x0, y0) * (1 - fx) + valueAt(hour, x1, y0) * fx
        val bottom = valueAt(hour, x0, y1) * (1 - fx) + valueAt(hour, x1, y1) * fx
        return top * (1 - fy) + bottom * fy
    }

    val isEmpty: Boolean get() = values.all { it <= 0.001f }
}

/**
 * Samples the forecast on a grid to build a map layer.
 *
 * This is a genuinely different thing from a radar image and is labelled as
 * such in the UI: it is what the *models* expect, sampled at grid points and
 * interpolated, which means it extends hours into the future — something radar
 * fundamentally cannot do — while being coarser than radar in the present.
 *
 * One request brings every quantity for an area larger than the screen, because
 * the service counts each grid point as a call: small pans and switching between
 * rain, cloud and wind are then free.
 */
class WeatherFieldSource(private val http: Http) {

    suspend fun fetch(bounds: GeoBounds): Map<FieldMetric, WeatherField>? = withContext(Dispatchers.IO) {
        val points = (0 until GRID * GRID).map { i ->
            // Row 0 is the north edge so the grid indexes like the screen.
            (bounds.north - bounds.latitudeSpan * (i / GRID) / (GRID - 1)) to (bounds.west + bounds.longitudeSpan * (i % GRID) / (GRID - 1))
        }
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=" + points.joinToString(",") { fmt(it.first) } +
            "&longitude=" + points.joinToString(",") { fmt(it.second) } +
            "&hourly=" + FieldMetric.entries.joinToString(",") { it.apiField } +
            "&forecast_hours=36&timeformat=unixtime&wind_speed_unit=kmh&precipitation_unit=mm"
        try {
            parse(http.json.parseToJsonElement(http.get(url).body), bounds)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun fmt(value: Double) = "%.3f".format(Locale.US, value)

    companion object {
        /** Dense enough to show structure, small enough for one URL and a fair share of the quota. */
        const val GRID = 10

        /** Several locations come back as an array with one object each, in the order asked. */
        fun parse(root: JsonElement, bounds: GeoBounds): Map<FieldMetric, WeatherField>? {
            val hourly = (root as? JsonArray)?.map { it.jsonObject["hourly"]?.jsonObject ?: return null } ?: return null
            if (hourly.size != GRID * GRID) return null
            val times = hourly.first()["time"]?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull }.orEmpty()
            if (times.isEmpty()) return null
            return FieldMetric.entries.associateWith { metric ->
                val values = FloatArray(times.size * GRID * GRID)
                hourly.forEachIndexed { point, h ->
                    h[metric.apiField]?.jsonArray?.forEachIndexed { hour, v ->
                        if (hour < times.size) values[hour * GRID * GRID + point] = (v.jsonPrimitive.doubleOrNull ?: 0.0).toFloat()
                    }
                }
                WeatherField(bounds, GRID, GRID, times.first(), times.size, values, metric)
            }
        }
    }
}

/**
 * Colour ramps for the map layers.
 *
 * The precipitation ramp climbs in lightness as well as hue, so heavier rain
 * reads as heavier even in greyscale, and starts fully transparent so a dry map
 * shows the basemap rather than a uniform blue wash.
 */
object FieldPalette {

    private data class Stop(val value: Float, val color: Int)

    private val precipitation = listOf(
        Stop(0.00f, 0x00000000),
        Stop(0.08f, 0x665AA9E6.toInt()),
        Stop(0.40f, 0xA63D8FE0.toInt()),
        Stop(1.20f, 0xCC2563D0.toInt()),
        Stop(3.00f, 0xD91E9E82.toInt()),
        Stop(6.00f, 0xE6E0B020.toInt()),
        Stop(12.0f, 0xE6E0552B.toInt()),
        Stop(25.0f, 0xEBB02A78.toInt()),
    )

    private val cloud = listOf(
        Stop(0f, 0x00000000),
        Stop(25f, 0x1A9AA6B2),
        Stop(55f, 0x5593A0AE.toInt()),
        Stop(80f, 0x8C8593A2.toInt()),
        Stop(100f, 0xB8738292.toInt()),
    )

    private val wind = listOf(
        Stop(0f, 0x00000000),
        Stop(20f, 0x262F8F86),
        Stop(40f, 0x66339E93),
        Stop(60f, 0x99C9A227.toInt()),
        Stop(85f, 0xBFD4552F.toInt()),
        Stop(120f, 0xD9A03060.toInt()),
    )

    /** Rainfall for the terminal: brightness of one colour, in steps, as its screens did it. */
    fun mono(value: Float, ink: Int): Int {
        val alpha = when { value < 0.1f -> 0; value < 1f -> 90; value < 3f -> 140; value < 8f -> 195; else -> 255 }
        return (alpha shl 24) or (ink and 0xFFFFFF)
    }

    fun colorFor(metric: FieldMetric, value: Float): Int {
        val stops = when (metric) {
            FieldMetric.Precipitation -> precipitation
            FieldMetric.Cloud -> cloud
            FieldMetric.Wind -> wind
        }
        if (value <= stops.first().value) return stops.first().color
        if (value >= stops.last().value) return stops.last().color
        for (i in 0 until stops.size - 1) {
            val low = stops[i]
            val high = stops[i + 1]
            if (value in low.value..high.value) {
                val fraction = (value - low.value) / (high.value - low.value)
                return blend(low.color, high.color, fraction)
            }
        }
        return stops.last().color
    }

    /** The legend stops, for the scale shown under the map. */
    fun legend(metric: FieldMetric): List<Pair<Float, Int>> = when (metric) {
        FieldMetric.Precipitation -> listOf(0.1f, 0.5f, 2f, 5f, 10f, 20f)
        FieldMetric.Cloud -> listOf(20f, 40f, 60f, 80f, 100f)
        FieldMetric.Wind -> listOf(20f, 40f, 60f, 80f, 110f)
    }.map { it to colorFor(metric, it) }

    private fun blend(a: Int, b: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val low = (a shr shift) and 0xFF
            val high = (b shr shift) and 0xFF
            return (low + (high - low) * f).toInt().coerceIn(0, 255)
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}

/**
 * Renders one hour of a field into a bitmap.
 *
 * The grid is only 11x11, so it is resampled here to [resolution] with bilinear
 * interpolation and then drawn scaled across the viewport, letting the GPU
 * smooth it the rest of the way. Interpolating in code first — rather than
 * relying purely on hardware filtering of an 11px image — is what keeps the
 * result looking like a weather field instead of a chequerboard.
 */
fun renderField(
    field: WeatherField,
    hour: Int,
    resolution: Int = 160,
): ImageBitmap? = runCatching {
    val pixels = IntArray(resolution * resolution)
    for (y in 0 until resolution) {
        val v = y / (resolution - 1).toFloat()
        for (x in 0 until resolution) {
            val u = x / (resolution - 1).toFloat()
            val value = field.sample(hour, u, v)
            pixels[y * resolution + x] = FieldPalette.colorFor(field.metric, value)
        }
    }
    Bitmap.createBitmap(pixels, resolution, resolution, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()
