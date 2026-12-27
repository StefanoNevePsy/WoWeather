package app.sereno.weather.domain.astro

import app.sereno.weather.domain.model.Coordinates
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Where the sun and moon are, worked out on the device.
 *
 * Low-precision series from the Astronomical Almanac: good to about 0.01° for
 * the sun and to a few hours for the instant of a lunar phase, which is far finer
 * than anything the app draws or says with them.
 */
object Astro {

    private const val RAD = PI / 180

    private fun daysSinceJ2000(epoch: Long): Double = epoch / 86_400.0 + 2_440_587.5 - 2_451_545.0

    private class Sun(val longitude: Double, val declination: Double, val rightAscension: Double)

    private fun sun(d: Double): Sun {
        val g = (357.529 + 0.98560028 * d) * RAD
        val q = 280.459 + 0.98564736 * d
        val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * RAD
        val e = (23.439 - 0.00000036 * d) * RAD
        return Sun(l, asin(sin(e) * sin(l)), atan2(cos(e) * sin(l), cos(l)))
    }

    /** Degrees above the horizon; negative after sunset. */
    fun sunAltitude(epoch: Long, at: Coordinates): Double = position(epoch, at).first

    /** Altitude and azimuth (from north, clockwise), in degrees. */
    fun position(epoch: Long, at: Coordinates): Pair<Double, Double> {
        val d = daysSinceJ2000(epoch)
        val s = sun(d)
        val sidereal = (280.46061837 + 360.98564736629 * d + at.longitude) * RAD
        val h = sidereal - s.rightAscension
        val lat = at.latitude * RAD
        val altitude = asin(sin(lat) * sin(s.declination) + cos(lat) * cos(s.declination) * cos(h))
        val azimuth = atan2(-sin(h), cos(lat) * kotlin.math.tan(s.declination) - sin(lat) * cos(h))
        return altitude / RAD to ((azimuth / RAD) + 360) % 360
    }

    data class Moon(
        /** 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
        val phase: Double,
        /** Lit fraction of the disc, 0..1. */
        val illumination: Double,
        val nextFullEpoch: Long,
        val nextNewEpoch: Long,
    ) {
        /** Index into the eight traditional names. */
        val octant: Int get() = floor(phase * 8 + 0.5).toInt() % 8
    }

    /** Angle from sun to moon along the ecliptic, as a fraction of a turn. */
    private fun elongation(epoch: Long): Double {
        val d = daysSinceJ2000(epoch)
        val m = (134.963 + 13.064993 * d) * RAD
        val f = (218.316 + 13.176396 * d)
        val elong = (297.850 + 12.190749 * d) * RAD
        val sunAnomaly = (357.529 + 0.98560028 * d) * RAD
        val moon = f + 6.289 * sin(m) + 1.274 * sin(2 * elong - m) + 0.658 * sin(2 * elong) - 0.186 * sin(sunAnomaly)
        val turns = (moon - sun(d).longitude / RAD) / 360
        return turns - floor(turns)
    }

    fun moon(epoch: Long): Moon {
        val phase = elongation(epoch)
        return Moon(phase, (1 - cos(phase * 2 * PI)) / 2, next(epoch, 0.5), next(epoch, 0.0))
    }

    private fun next(epoch: Long, target: Double): Long {
        // Step to within an hour, then stop: nobody plans around a phase minute.
        var t = epoch
        var last = fractionTo(t, target)
        while (t < epoch + 31L * 86_400) {
            val step = t + 3600
            val now = fractionTo(step, target)
            if (now > last) return step
            last = now
            t = step
        }
        return t
    }

    private fun fractionTo(epoch: Long, target: Double): Double {
        val x = target - elongation(epoch)
        return x - floor(x)
    }
}
