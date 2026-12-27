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
    private var warp: RadarWarp? = null

    val bounds: GeoBounds? get() = warp?.let { GeoBounds(it.south, it.west, it.north, it.east) }

    fun picture(epoch: Long): ImageBitmap? = pictures[epoch]

    suspend fun load(colour: (Float) -> Int) {
        try {
            failed = false
            val latest = provider.latestEpoch()
            val wanted = (FRAMES - 1 downTo 0).map { latest - it * STEP }
            pictures.clear()
            epochs = wanted
            wanted.reversed().forEach { epoch ->
                val picture = provider.frame(epoch)?.let { grid ->
                    withContext(Dispatchers.Default) {
                        val table = warp ?: RadarWarp(grid).also { warp = it }
                        Bitmap.createBitmap(table.render(grid, colour), table.width, table.height, Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                }
                // A composite that was never published leaves the timeline.
                if (picture != null) pictures[epoch] = picture else epochs = epochs - epoch
            }
            failed = pictures.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = pictures.isEmpty()
        }
    }

    companion object {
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
            frames = root["radar"]?.jsonObject?.get("past")?.jsonArray.orEmpty().takeLast(10).mapNotNull {
                val time = it.jsonObject["time"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val path = it.jsonObject["path"]?.jsonPrimitive?.content ?: return@mapNotNull null
                time to TileSource(http, scope, gate) { k -> "$host$path/512/${k.zoom}/${k.x}/${k.y}/2/1_1.png" }
            }
            failed = frames.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    companion object { const val MAX_ZOOM = 7 }
}
