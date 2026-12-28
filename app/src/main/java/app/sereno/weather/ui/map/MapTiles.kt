package app.sereno.weather.ui.map

import android.graphics.BitmapFactory
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.sereno.weather.data.net.Http
import app.sereno.weather.domain.model.Coordinates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** The Web Mercator projection, in the usual 256px-tile form. */
object Mercator {

    const val TILE_SIZE = 256.0

    fun worldSize(zoom: Double): Double = TILE_SIZE * 2.0.pow(zoom)

    fun worldX(longitude: Double, zoom: Double): Double =
        (longitude + 180.0) / 360.0 * worldSize(zoom)

    fun worldY(latitude: Double, zoom: Double): Double {
        // Clamped to the Mercator limit; beyond it the projection diverges.
        val clamped = latitude.coerceIn(-85.05112878, 85.05112878)
        val radians = Math.toRadians(clamped)
        val y = ln(tan(radians) + 1.0 / cos(radians))
        return (1.0 - y / PI) / 2.0 * worldSize(zoom)
    }

    fun longitudeAt(worldX: Double, zoom: Double): Double =
        worldX / worldSize(zoom) * 360.0 - 180.0

    fun latitudeAt(worldY: Double, zoom: Double): Double {
        val n = PI - 2.0 * PI * worldY / worldSize(zoom)
        return Math.toDegrees(atan(sinh(n)))
    }
}

/** Where the map is looking. */
@Immutable
data class MapCamera(
    val center: Coordinates,
    val zoom: Double,
) {
    fun clampedZoom(): MapCamera = copy(zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM))

    /** Screen position of a coordinate, given a viewport size in pixels. */
    fun project(coordinates: Coordinates, viewportWidth: Float, viewportHeight: Float): Offset {
        val centreX = Mercator.worldX(center.longitude, zoom)
        val centreY = Mercator.worldY(center.latitude, zoom)
        val x = Mercator.worldX(coordinates.longitude, zoom)
        val y = Mercator.worldY(coordinates.latitude, zoom)
        return Offset(
            (x - centreX + viewportWidth / 2.0).toFloat(),
            (y - centreY + viewportHeight / 2.0).toFloat(),
        )
    }

    /** The coordinate under a screen position. */
    fun unproject(position: Offset, viewportWidth: Float, viewportHeight: Float): Coordinates {
        val centreX = Mercator.worldX(center.longitude, zoom)
        val centreY = Mercator.worldY(center.latitude, zoom)
        val worldX = centreX + (position.x - viewportWidth / 2.0)
        val worldY = centreY + (position.y - viewportHeight / 2.0)
        return Coordinates(
            latitude = Mercator.latitudeAt(worldY, zoom),
            longitude = Mercator.longitudeAt(worldX, zoom),
        )
    }

    /** Pans by a screen-space delta. */
    fun panBy(delta: Offset): MapCamera {
        val centreX = Mercator.worldX(center.longitude, zoom) - delta.x
        val centreY = Mercator.worldY(center.latitude, zoom) - delta.y
        return copy(
            center = Coordinates(
                latitude = Mercator.latitudeAt(centreY, zoom).coerceIn(-84.0, 84.0),
                longitude = wrapLongitude(Mercator.longitudeAt(centreX, zoom)),
            ),
        )
    }

    /** Zooms around [focus], so what is under the fingers stays under them. */
    fun zoomBy(factor: Float, focus: Offset, viewportWidth: Float, viewportHeight: Float): MapCamera {
        val held = unproject(focus, viewportWidth, viewportHeight)
        val zoomed = copy(zoom = zoom + ln(factor.toDouble()) / ln(2.0)).clampedZoom()
        val now = zoomed.project(held, viewportWidth, viewportHeight)
        return zoomed.panBy(focus - now)
    }

    /** The geographic bounds currently visible. */
    fun bounds(viewportWidth: Float, viewportHeight: Float): GeoBounds {
        val topLeft = unproject(Offset(0f, 0f), viewportWidth, viewportHeight)
        val bottomRight = unproject(Offset(viewportWidth, viewportHeight), viewportWidth, viewportHeight)
        return GeoBounds(
            south = bottomRight.latitude,
            west = topLeft.longitude,
            north = topLeft.latitude,
            east = bottomRight.longitude,
        )
    }

    companion object {
        const val MIN_ZOOM = 4.0
        const val MAX_ZOOM = 14.0
    }
}

private fun wrapLongitude(longitude: Double): Double {
    var value = longitude
    while (value > 180.0) value -= 360.0
    while (value < -180.0) value += 360.0
    return value
}

@Immutable
data class GeoBounds(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
) {
    val latitudeSpan: Double get() = north - south
    val longitudeSpan: Double get() = east - west

    /** The same area with a margin on every side. */
    fun padded(share: Double) = GeoBounds(
        south - latitudeSpan * share, west - longitudeSpan * share, north + latitudeSpan * share, east + longitudeSpan * share,
    )

    /** Whether data fetched for [this] still serves a view of [view]: inside it, and not so small that the grid shows. */
    fun serves(view: GeoBounds): Boolean =
        view.south >= south && view.north <= north && view.west >= west && view.east <= east && view.latitudeSpan > latitudeSpan * 0.28
}

data class TileKey(val zoom: Int, val x: Int, val y: Int)

/**
 * Where tiles come from.
 *
 * Kept swappable after a hard lesson: the first release used a public basemap
 * that one day started stamping "API KEY REQUIRED" across every tile. Anything
 * here can change its terms overnight, so replacing one is a single line and
 * running without one stays survivable.
 */
object TileUrls {
    /** Esri's Gray Canvas, made to sit behind data: almost colourless, no labels. Row before column. */
    fun basemap(key: TileKey, dark: Boolean): String {
        val layer = if (dark) "World_Dark_Gray_Base" else "World_Light_Gray_Base"
        return "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/$layer/MapServer/tile/${key.zoom}/${key.y}/${key.x}"
    }

    /** Meteosat Third Generation imagery, through EUMETSAT's public map service. */
    fun eumetsat(layer: String, epochSeconds: Long, key: TileKey, transparent: Boolean = false): String {
        val half = 20_037_508.342789244
        val span = 2 * half / (1 shl key.zoom)
        val west = -half + key.x * span
        val north = half - key.y * span
        val time = java.time.Instant.ofEpochSecond(epochSeconds).toString()
        return "https://view.eumetsat.int/geoserver/wms?service=WMS&version=1.3.0&request=GetMap&layers=$layer&styles=&crs=EPSG:3857" +
            "&bbox=${fixed(west)},${fixed(north - span)},${fixed(west + span)},${fixed(north)}" +
            "&width=512&height=512&format=${if (transparent) "image/png&transparent=true" else "image/jpeg"}&TIME=$time"
    }

    private fun fixed(v: Double) = "%.2f".format(java.util.Locale.US, v)
}

enum class LayerHealth { Loading, Ok, Failing }

/**
 * A layer of raster tiles, held in memory over the shared disk cache.
 *
 * Loads are capped so that a fast pan cannot open fifty sockets, and failures are
 * counted, so the map can say a layer is missing instead of just looking empty.
 *
 * What is on screen is never thrown away. A fixed limit once was, and on a tall
 * phone it was smaller than the screen: the map evicted the tiles it was showing,
 * asked for them again, and flickered for ever.
 */
class TileSource internal constructor(
    private val scope: CoroutineScope,
    private val gate: Semaphore,
    private val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val fetch: suspend (TileKey) -> ImageBitmap?,
) {
    /** [opaque] images need half the memory. */
    constructor(http: Http, scope: CoroutineScope, gate: Semaphore = Semaphore(6), opaque: Boolean = false, url: (TileKey) -> String) :
        this(scope, gate, fetch = { key -> download(http, url(key), opaque) })

    private val tiles = mutableStateMapOf<TileKey, ImageBitmap>()
    private val inFlight = mutableSetOf<TileKey>()
    /** When a tile that failed may be asked for again. */
    private val retryAt = mutableMapOf<TileKey, Long>()
    private val used = mutableMapOf<TileKey, Long>()
    private var tick = 0L

    /** What the last drawing needed. Requests for places already left behind are dropped, not queued. */
    var visible: Set<TileKey> = emptySet()

    private var loaded by mutableIntStateOf(0)
    private var failures by mutableIntStateOf(0)
    /** Read while drawing, so that the map asks again for what failed even when nothing else moves. */
    private var retries by mutableIntStateOf(0)

    val health: LayerHealth
        get() = if (loaded > 0) LayerHealth.Ok else if (failures >= 3) LayerHealth.Failing else LayerHealth.Loading

    /** The tile, or null while it is on its way. */
    fun tile(key: TileKey): ImageBitmap? {
        peek(key)?.let { return it }
        retries
        if (key in inFlight || (retryAt[key] ?: 0) > clock()) return null
        inFlight += key
        scope.launch {
            try {
                gate.withPermit {
                    if (key !in visible) return@withPermit
                    val bitmap = fetch(key)
                    if (bitmap != null) { retryAt -= key; tiles[key] = bitmap; used[key] = ++tick; loaded += 1; trim() }
                    else {
                        retryAt[key] = clock() + RETRY_MS
                        failures += 1
                        scope.launch { kotlinx.coroutines.delay(RETRY_MS + 50); retries += 1 }
                    }
                }
            } finally { inFlight -= key }
        }
        return null
    }

    /** What is already here, without asking for it. */
    fun peek(key: TileKey): ImageBitmap? = tiles[key]?.also { used[key] = ++tick }

    /** Whether every tile in [keys] is here. */
    fun holds(keys: Collection<TileKey>): Boolean = keys.all { it in tiles }

    val size: Int get() = tiles.size

    /** Drops the tiles unseen for longest, never one that is on screen. */
    private fun trim() {
        val limit = maxOf(MIN_TILES, visible.size * 2)
        if (tiles.size <= limit) return
        tiles.keys.filter { it !in visible }.sortedBy { used[it] ?: 0 }.take(tiles.size - limit * 3 / 4).forEach { tiles.remove(it); used.remove(it) }
    }

    private companion object {
        const val MIN_TILES = 96
        const val RETRY_MS = 8_000L

        suspend fun download(http: Http, url: String, opaque: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
            try {
                val bytes = http.getBytes(url)
                val options = BitmapFactory.Options().apply { if (opaque) inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * The zoom level whose tiles are closest to one image pixel per screen pixel.
 *
 * On dense screens a pixel is too small to see, so tiles may be drawn larger:
 * a quarter of the downloads for a map that looks the same in the hand.
 */
fun sharpLevel(camera: MapCamera, tilePixels: Int = 256, max: Int = 15, density: Float = 1f): Int {
    val slack = (ln(density / 2.0) / ln(2.0)).coerceIn(0.0, 1.0)
    return kotlin.math.ceil(camera.zoom - ln(tilePixels / 256.0) / ln(2.0) - 0.4 - slack).toInt().coerceIn(2, max)
}

/** Which tiles cover the viewport at this camera. */
fun visibleTiles(camera: MapCamera, viewportWidth: Float, viewportHeight: Float, zoomLevel: Int): List<Pair<TileKey, Offset>> {
    val tileCount = 1 shl zoomLevel

    // Tiles are drawn at an integer zoom and scaled to the fractional one, so
    // pinching is continuous rather than snapping between levels.
    val scale = 2.0.pow(camera.zoom - zoomLevel)

    val centreX = Mercator.worldX(camera.center.longitude, zoomLevel.toDouble())
    val centreY = Mercator.worldY(camera.center.latitude, zoomLevel.toDouble())

    val halfWidth = viewportWidth / 2.0 / scale
    val halfHeight = viewportHeight / 2.0 / scale

    val minTileX = floor((centreX - halfWidth) / Mercator.TILE_SIZE).toInt()
    val maxTileX = floor((centreX + halfWidth) / Mercator.TILE_SIZE).toInt()
    val minTileY = floor((centreY - halfHeight) / Mercator.TILE_SIZE).toInt().coerceAtLeast(0)
    val maxTileY = floor((centreY + halfHeight) / Mercator.TILE_SIZE).toInt().coerceAtMost(tileCount - 1)

    val result = mutableListOf<Pair<TileKey, Offset>>()
    for (tileY in minTileY..maxTileY) {
        for (tileX in minTileX..maxTileX) {
            // Wrap horizontally so panning across the antimeridian keeps working.
            val wrappedX = ((tileX % tileCount) + tileCount) % tileCount
            val screenX = ((tileX * Mercator.TILE_SIZE - centreX) * scale + viewportWidth / 2.0).toFloat()
            val screenY = ((tileY * Mercator.TILE_SIZE - centreY) * scale + viewportHeight / 2.0).toFloat()
            result += TileKey(zoomLevel, wrappedX, tileY) to Offset(screenX, screenY)
        }
    }
    return result
}

/** Screen size of one tile of [zoomLevel] at the camera's fractional zoom. */
fun tileScreenSize(camera: MapCamera, zoomLevel: Int): Float =
    (Mercator.TILE_SIZE * 2.0.pow(camera.zoom - zoomLevel)).toFloat()
