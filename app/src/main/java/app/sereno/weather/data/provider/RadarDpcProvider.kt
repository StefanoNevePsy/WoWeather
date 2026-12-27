package app.sereno.weather.data.provider

import app.sereno.weather.data.net.Http
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.domain.radar.GeoTiff
import app.sereno.weather.domain.radar.RadarGrid
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Italy's national radar mosaic, from the Dipartimento della Protezione Civile.
 *
 * Every five minutes the DPC publishes a GeoTIFF of rainfall intensity over the
 * whole country at 1 km. Fetching one is a two-step affair: ask the API for a
 * product, get back a short-lived signed URL, download that. The files never
 * change once published, so each is kept on disk until it is too old to matter.
 */
class RadarDpcProvider(private val http: Http, cacheDir: File) : RadarProvider {

    override val id = "radar-dpc"
    override val displayName = "Radar Protezione Civile"
    override val attribution = "Radar-DPC, Dipartimento della Protezione Civile (CC BY-SA 4.0)"

    private val directory = File(cacheDir, "radar")
    private val gate = Semaphore(3)

    override suspend fun status(coordinates: Coordinates): RadarStatus {
        if (!covers(coordinates)) return RadarStatus.OutOfCoverage("Il radar DPC copre il territorio italiano")
        return runCatching {
            val latest = latestEpoch()
            RadarStatus.Available(listOf(RadarFrame(latest, PRODUCT)), latest)
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            RadarStatus.Unavailable(it.message ?: "Servizio radar non raggiungibile")
        }
    }

    suspend fun latestEpoch(): Long {
        val body = http.get("$BASE/findLastProductByType?type=$PRODUCT").body
        val millis = http.json.parseToJsonElement(body).jsonObject["lastProducts"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("time")?.jsonPrimitive?.longOrNull
            ?: throw IllegalStateException("Risposta radar non riconosciuta")
        return millis / 1000
    }

    /** One composite, from disk when we already have it. Null if it was never published. */
    suspend fun frame(epochSeconds: Long): RadarGrid? = withContext(Dispatchers.IO) {
        val file = File(directory, "$epochSeconds.tif")
        val bytes = if (file.exists()) file.readBytes() else gate.withPermit {
            runCatching {
                val reply = http.postJson(
                    "$BASE/downloadProduct",
                    """{"productType":"$PRODUCT","productDate":${epochSeconds * 1000}}""",
                )
                val url = http.json.parseToJsonElement(reply).jsonObject["url"]?.jsonPrimitive?.content
                    ?: return@runCatching null
                http.getBytes(url, cacheable = false)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
        } ?: return@withContext null

        val grid = withContext(Dispatchers.Default) {
            runCatching { GeoTiff.decode(bytes, epochSeconds) }.getOrNull()
        }
        if (grid == null) file.delete()
        else if (!file.exists()) runCatching {
            directory.mkdirs()
            File(directory, "$epochSeconds.tmp").let { it.writeBytes(bytes); it.renameTo(file) }
            prune(epochSeconds)
        }
        grid
    }

    /** The latest composites, oldest first, [stepMinutes] apart. Gaps are skipped. */
    suspend fun recent(count: Int, stepMinutes: Int): List<RadarGrid> = coroutineScope {
        val latest = latestEpoch()
        (count - 1 downTo 0).map { async { frame(latest - it * stepMinutes * 60L) } }.awaitAll().filterNotNull()
    }

    private fun prune(newest: Long) {
        directory.listFiles()?.forEach { file ->
            val epoch = file.nameWithoutExtension.toLongOrNull()
            if (epoch == null || epoch < newest - KEEP_SECONDS) file.delete()
        }
    }

    companion object {
        private const val BASE = "https://radar-api.protezionecivile.it"
        private const val PRODUCT = "SRI"
        private const val KEEP_SECONDS = 3 * 3600L

        fun covers(coordinates: Coordinates): Boolean =
            coordinates.latitude in 35.2..47.6 && coordinates.longitude in 6.0..19.2
    }
}
