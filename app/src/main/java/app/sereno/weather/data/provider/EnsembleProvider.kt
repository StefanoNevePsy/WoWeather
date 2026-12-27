package app.sereno.weather.data.provider

import app.sereno.weather.data.net.Http
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.domain.model.EnsembleDay
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * The 51-member ECMWF ensemble, by day.
 *
 * Only daily values are requested. Hourly members would be fifty times the
 * download for detail nobody can read off a phone at a two-week range.
 */
class EnsembleProvider(private val http: Http) : WeatherProviderInfo {

    override val id = "ecmwf-ens"
    override val displayName = "ECMWF ENS"
    override val attribution = "ECMWF ensemble via Open-Meteo (CC BY 4.0)"

    suspend fun fetch(coordinates: Coordinates): List<EnsembleDay> {
        val url = "https://ensemble-api.open-meteo.com/v1/ensemble" +
            "?latitude=%.4f&longitude=%.4f".format(Locale.US, coordinates.latitude, coordinates.longitude) +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&models=ecmwf_ifs025" +
            "&forecast_days=15&timezone=auto&timeformat=unixtime"
        return parse(http.get(url).body)
    }

    companion object {
        internal fun parse(body: String): List<EnsembleDay> {
            val daily = Json.parseToJsonElement(body).jsonObject["daily"]?.jsonObject ?: return emptyList()
            val times = daily.longs("time") ?: return emptyList()
            fun members(prefix: String) = daily.keys
                .filter { it == prefix || it.startsWith("${prefix}_member") }
                .mapNotNull { daily.doubles(it) }
            val maxima = members("temperature_2m_max")
            val minima = members("temperature_2m_min")
            val rain = members("precipitation_sum")

            return times.mapIndexedNotNull { i, epoch ->
                val hi = maxima.mapNotNull { it.at(i) }.sorted()
                val lo = minima.mapNotNull { it.at(i) }.sorted()
                val wet = rain.mapNotNull { it.at(i) }.sorted()
                // The last day is often incomplete; a percentile over a handful
                // of members would be a number without a meaning.
                if (hi.size < 20 || lo.size < 20 || wet.size < 20) return@mapIndexedNotNull null
                EnsembleDay(
                    epochSeconds = epoch,
                    maxP10 = hi.quantile(0.1), maxP50 = hi.quantile(0.5), maxP90 = hi.quantile(0.9),
                    minP10 = lo.quantile(0.1), minP50 = lo.quantile(0.5), minP90 = lo.quantile(0.9),
                    precipP50 = wet.quantile(0.5), precipP90 = wet.quantile(0.9),
                    wetMembers = wet.count { it >= 1.0 }, members = wet.size,
                )
            }
        }

        private fun List<Double>.quantile(q: Double): Double {
            val at = q * (size - 1)
            val low = at.toInt()
            val high = (low + 1).coerceAtMost(lastIndex)
            return this[low] + (this[high] - this[low]) * (at - low)
        }
    }
}
