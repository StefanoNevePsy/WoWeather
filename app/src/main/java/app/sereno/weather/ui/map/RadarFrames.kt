package app.sereno.weather.ui.map

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.sereno.weather.data.net.Http
import app.sereno.weather.data.provider.RadarDpcProvider
import app.sereno.weather.domain.radar.RadarWarp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The last ninety minutes of Italy's national radar, as ready-to-draw pictures.
 *
 * The newest frame is loaded first and shown at once; the ones that make it an
 * animation follow behind it, newest to oldest.
 */
class NationalRadar(private val provider: RadarDpcProvider) {
    var epochs by mutableStateOf<List<Long>>(emptyList())
        private set
    var failed by mutableStateOf(false)
        private set
    private val pictures = mutableStateMapOf<Long, ImageBitmap>()
    /** Which palette each picture was painted with. */
    private val painted = mutableMapOf<Long, Any>()
    private val wet = mutableMapOf<Long, BooleanArray>()
    private var warp: RadarWarp? = null

    var bounds by mutableStateOf<GeoBounds?>(null)
        private set

    fun picture(epoch: Long): ImageBitmap? = pictures[epoch]

    /** The picture for [epoch], or while it is on its way the closest one in time. */
    fun nearest(epoch: Long): ImageBitmap? = pictures[epoch] ?: pictures.keys.minByOrNull { kotlin.math.abs(it - epoch) }?.let { pictures[it] }

    /** Whether the radar sees any rain inside [view] at [epoch]. Null when that picture is not here. */
    fun rainIn(view: GeoBounds, epoch: Long): Boolean? {
        pictures[epoch] ?: return null
        val b = bounds ?: return null
        val cells = wet[epoch] ?: return null
        fun column(lon: Double) = ((lon - b.west) / b.longitudeSpan * COARSE).toInt()
        fun row(lat: Double) = ((Mercator.worldY(lat, 0.0) - Mercator.worldY(b.north, 0.0)) / (Mercator.worldY(b.south, 0.0) - Mercator.worldY(b.north, 0.0)) * COARSE).toInt()
        val rows = row(view.north).coerceAtLeast(0)..row(view.south).coerceAtMost(COARSE - 1)
        val columns = column(view.west).coerceAtLeast(0)..column(view.east).coerceAtMost(COARSE - 1)
        return rows.any { r -> columns.any { c -> cells[r * COARSE + c] } }
    }

    private fun wetness(pixels: IntArray, width: Int, height: Int): BooleanArray {
        val cells = BooleanArray(COARSE * COARSE)
        for (y in 0 until height) for (x in 0 until width) if (pixels[y * width + x] ushr 24 != 0) cells[y * COARSE / height * COARSE + x * COARSE / width] = true
        return cells
    }

    /**
     * Brings the timeline up to date. What is on screen stays there until its
     * replacement is ready: refreshing must never blank the map. [palette]
     * identifies the colours, so changing theme repaints what is already here.
     */
    suspend fun load(palette: Any, colour: (Float) -> Int) {
        try {
            failed = false
            val latest = provider.latestEpoch()
            val wanted = (FRAMES - 1 downTo 0).map { latest - it * STEP }
            if (pictures.isEmpty()) epochs = wanted
            val missing = mutableSetOf<Long>()
            wanted.reversed().forEach { epoch ->
                if (pictures[epoch] == null || painted[epoch] != palette) {
                    val picture = provider.frame(epoch)?.let { grid ->
                        withContext(Dispatchers.Default) {
                            val table = warp ?: RadarWarp(grid)
                            val pixels = table.render(grid, colour)
                            Triple(table, wetness(pixels, table.width, table.height), Bitmap.createBitmap(pixels, table.width, table.height, Bitmap.Config.ARGB_8888).asImageBitmap())
                        }
                    }
                    if (picture != null) {
                        warp = picture.first
                        bounds = picture.first.let { GeoBounds(it.south, it.west, it.north, it.east) }
                        wet[epoch] = picture.second
                        pictures[epoch] = picture.third
                        painted[epoch] = palette
                    } else missing += epoch
                }
                // A composite that was never published leaves the timeline.
                if (pictures.isNotEmpty()) epochs = wanted - missing
            }
            (pictures.keys - wanted.toSet()).forEach { pictures.remove(it); painted.remove(it); wet.remove(it) }
            failed = pictures.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = pictures.isEmpty()
        }
    }

    companion object {
        private const val COARSE = 64
        private const val FRAMES = 10
        private const val STEP = 600L
    }
}

/** RainViewer's worldwide composite, used outside Italy. It stops at zoom 7 and two hours back. */
class WorldRadar(private val http: Http, private val scope: CoroutineScope) {
    var frames by mutableStateOf<List<Pair<Long, TileSource>>>(emptyList())
        private set
    var failed by mutableStateOf(false)
        private set
    private val gate = Semaphore(6)

    suspend fun load() {
        try {
            failed = false
            val root = http.json.parseToJsonElement(http.get("https://api.rainviewer.com/public/weather-maps.json").body).jsonObject
            val host = root["host"]?.jsonPrimitive?.content ?: "https://tilecache.rainviewer.com"
            val known = frames.toMap()
            frames = root["radar"]?.jsonObject?.get("past")?.jsonArray.orEmpty().takeLast(10).mapNotNull {
                val time = it.jsonObject["time"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val path = it.jsonObject["path"]?.jsonPrimitive?.content ?: return@mapNotNull null
                time to (known[time] ?: TileSource(http, scope, gate) { k -> "$host$path/512/${k.zoom}/${k.x}/${k.y}/2/1_1.png" })
            }
            failed = frames.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = frames.isEmpty()
        }
    }

    companion object { const val MAX_ZOOM = 7 }
}
