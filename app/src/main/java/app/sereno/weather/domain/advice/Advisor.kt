package app.sereno.weather.domain.advice

import app.sereno.weather.domain.model.BlendedHour
import kotlin.math.abs
import kotlin.math.max

/**
 * Turns the forecast into the decisions people open a weather app to make: when
 * to go out, whether to take an umbrella, what to wear.
 */
object Advisor {

    enum class Layer { Shirt, Jumper, Jacket, Coat }

    data class Advice(
        /** Best stretch of daylight to be outside; null when none is decent. */
        val bestFrom: Long?,
        val bestTo: Long?,
        /** 0..1, how pleasant that stretch is. */
        val bestScore: Float,
        val umbrella: Boolean,
        /** Hour the umbrella is first needed. */
        val wetFrom: Long?,
        val layer: Layer?,
        val coldestFeel: Double?,
        /** Hours with a UV index of 6 or more, when protection matters. */
        val strongSun: Boolean,
    )

    fun advise(hours: List<BlendedHour>, nowEpoch: Long, utcOffsetSeconds: Int): Advice {
        val ahead = hours.filter { it.epochSeconds > nowEpoch - 3600 && it.epochSeconds < nowEpoch + 24 * 3600 }
        val daylight = ahead.filter { it.isDay && it.epochSeconds >= nowEpoch - 1800 }

        var best: Pair<List<BlendedHour>, Float>? = null
        for (length in 3 downTo 2) {
            daylight.windowed(length).forEach { run ->
                if (run.last().epochSeconds - run.first().epochSeconds != (length - 1) * 3600L) return@forEach
                // Judged by its worst hour as much as its average: one downpour
                // ruins a walk however nice the other two hours were.
                val scores = run.map(::comfort)
                val score = scores.average().toFloat() * 0.5f + scores.min() * 0.5f + if (length == 3) 0.02f else 0f
                if (best == null || score > best!!.second) best = run to score
            }
        }
        val chosen = best?.takeIf { it.second >= 0.4f }

        val local = { epoch: Long -> Math.floorMod((epoch + utcOffsetSeconds) / 3600, 24L).toInt() }
        // "Today" for clothes and umbrellas ends at bedtime, not at midnight.
        val awake = ahead.takeWhile { local(it.epochSeconds) != 0 || it == ahead.first() }.ifEmpty { ahead }
        val wet = awake.firstOrNull { (it.precipitation ?: 0.0) >= 0.2 && (it.precipitationProbability ?: 100.0) >= 35 }
        val coldest = awake.mapNotNull { it.apparentTemperature ?: it.temperature }.minOrNull()

        return Advice(
            bestFrom = chosen?.first?.first()?.epochSeconds,
            bestTo = chosen?.first?.last()?.let { it.epochSeconds + 3600 },
            bestScore = chosen?.second ?: 0f,
            umbrella = wet != null,
            wetFrom = wet?.epochSeconds,
            layer = coldest?.let {
                when { it >= 21 -> Layer.Shirt; it >= 14 -> Layer.Jumper; it >= 7 -> Layer.Jacket; else -> Layer.Coat }
            },
            coldestFeel = coldest,
            strongSun = awake.any { (it.uvIndex ?: 0.0) >= 6 },
        )
    }

    /** How pleasant an hour outdoors is, 0..1. */
    internal fun comfort(hour: BlendedHour): Float {
        val feel = hour.apparentTemperature ?: hour.temperature ?: return 0f
        val warmth = 1.0 - (abs(feel - 20.0) - 4.0).coerceAtLeast(0.0) / 24.0
        val rain = max((hour.precipitation ?: 0.0) / 0.8, ((hour.precipitationProbability ?: 0.0) - 20) / 60).coerceIn(0.0, 1.0)
        val wind = (((hour.windGust ?: hour.windSpeed ?: 0.0) - 25) / 45).coerceIn(0.0, 1.0)
        val glare = (((hour.uvIndex ?: 0.0) - 6) / 6).coerceIn(0.0, 0.5)
        val murk = if ((hour.visibility ?: 9999.0) < 500) 0.25 else 0.0
        return (warmth * (1 - rain) * (1 - wind * 0.7) - glare - murk).coerceIn(0.0, 1.0).toFloat()
    }
}
