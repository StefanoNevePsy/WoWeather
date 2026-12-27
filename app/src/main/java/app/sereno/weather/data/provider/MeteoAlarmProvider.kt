package app.sereno.weather.data.provider

import app.sereno.weather.data.net.Http
import app.sereno.weather.domain.model.AlertKind
import app.sereno.weather.domain.model.AlertSeverity
import app.sereno.weather.domain.model.Place
import app.sereno.weather.domain.model.WeatherAlert
import java.text.Normalizer
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Issued warnings, from the Italian Air Force met service through MeteoAlarm.
 *
 * Coverage is deliberately limited to Italy. The feed identifies areas by name,
 * and only for Italian regions can a name be matched to a place with certainty —
 * attaching another district's warning to someone's town would be worse than
 * showing none.
 *
 * MeteoAlarm itself points out that these are meteorological warnings and not
 * the civil-protection alerts issued by the DPC; the UI repeats that.
 */
class MeteoAlarmProvider(private val http: Http) : AlertProvider {

    override val id = "meteoalarm"
    override val displayName = "MeteoAlarm"
    override val attribution = "Aeronautica Militare / EUMETNET MeteoAlarm"

    private var cached: Pair<Long, String>? = null

    override suspend fun fetch(place: Place, italian: Boolean, nowEpoch: Long): List<WeatherAlert> {
        if (!place.countryCode.equals("IT", ignoreCase = true)) return emptyList()
        val region = regionKey(place.admin) ?: return emptyList()
        val body = cached?.takeIf { nowEpoch - it.first < 1200 }?.second
            ?: http.get(FEED).body.also { cached = nowEpoch to it }
        return withContext(Dispatchers.Default) { parse(body, region, italian, nowEpoch) }
    }

    companion object {
        private const val FEED = "https://feeds.meteoalarm.org/api/v1/warnings/feeds-italy"

        /** English region names, for devices that report them that way. */
        private val ENGLISH = mapOf(
            "lombardy" to "lombar", "piedmont" to "piemon", "tuscany" to "toscan", "apulia" to "puglia",
            "sicily" to "sicili", "sardinia" to "sardeg", "aostavalley" to "valled", "latium" to "lazio",
            "themarches" to "marche",
        )

        /**
         * Six letters identify every Italian region uniquely, and survive the
         * different spellings in circulation: "Emilia-Romagna" against "Emilia e
         * Romagna", "Trentino-Alto Adige/Südtirol" against "Trentino Alto Adige".
         */
        internal fun regionKey(name: String?): String? {
            if (name.isNullOrBlank()) return null
            val letters = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).filter { it in 'a'..'z' }
            ENGLISH[letters]?.let { return it }
            return letters.take(6).ifBlank { null }
        }

        internal fun parse(body: String, region: String, italian: Boolean, nowEpoch: Long): List<WeatherAlert> {
            val warnings = Json.parseToJsonElement(body).jsonObject["warnings"]?.jsonArray ?: return emptyList()
            return warnings.mapNotNull { entry ->
                val alert = entry.jsonObject["alert"]?.jsonObject ?: return@mapNotNull null
                if (alert.text("status") != "Actual" || alert.text("msgType") == "Cancel") return@mapNotNull null
                val infos = alert["info"]?.jsonArray?.map { it.jsonObject }.orEmpty()
                val info = infos.firstOrNull { it.text("language").orEmpty().startsWith(if (italian) "it" else "en") }
                    ?: infos.firstOrNull() ?: return@mapNotNull null
                val areas = info["area"]?.jsonArray?.mapNotNull { it.jsonObject.text("areaDesc") }.orEmpty()
                if (areas.none { regionKey(it) == region }) return@mapNotNull null

                val parameters = info["parameter"]?.jsonArray?.associate {
                    it.jsonObject.text("valueName") to it.jsonObject.text("value").orEmpty()
                }.orEmpty()
                val severity = when (parameters["awareness_level"]?.firstOrNull()) {
                    '2' -> AlertSeverity.Watch
                    '3' -> AlertSeverity.Warning
                    '4' -> AlertSeverity.Severe
                    else -> return@mapNotNull null
                }
                val start = epoch(info.text("onset") ?: info.text("effective")) ?: return@mapNotNull null
                val end = epoch(info.text("expires")) ?: return@mapNotNull null
                if (end <= nowEpoch) return@mapNotNull null
                val kind = when (parameters["awareness_type"]?.substringBefore(";")?.trim()) {
                    "1" -> AlertKind.Wind
                    "2" -> AlertKind.Snow
                    "3" -> AlertKind.Thunderstorm
                    "4" -> AlertKind.Fog
                    "5" -> AlertKind.Heat
                    "6" -> AlertKind.Cold
                    "10", "13" -> AlertKind.Rain
                    else -> AlertKind.Other
                }
                WeatherAlert(
                    id = alert.text("identifier") ?: "meteoalarm-$start-$kind",
                    kind = kind,
                    severity = severity,
                    headline = info.text("event").orEmpty(),
                    detail = info.text("description").orEmpty()
                        .substringBefore("(DISCLAIMER").replace(Regex("\\s+"), " ").trim(),
                    startEpoch = start,
                    endEpoch = end,
                    issuer = info.text("senderName") ?: "MeteoAlarm",
                    derived = false,
                )
            }
                // The feed re-issues the same event as it is updated.
                .distinctBy { listOf(it.kind, it.severity, it.startEpoch, it.endEpoch, it.detail) }
                .sortedWith(compareByDescending<WeatherAlert> { it.severity }.thenBy { it.startEpoch })
        }

        private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNullSafe()

        private fun epoch(value: String?): Long? =
            value?.let { runCatching { OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() }
    }
}
