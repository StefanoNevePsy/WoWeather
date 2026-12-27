package app.sereno.weather.domain.radar

import app.sereno.weather.domain.model.Confidence
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.domain.model.Nowcast
import app.sereno.weather.domain.model.NowcastKind
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the radar says about the next hour at one place. */
data class RadarOutlook(
    val observedEpoch: Long,
    /** Minutes from the observation to mm/h, every five minutes out to an hour. */
    val samples: List<Pair<Int, Float>>,
    /** Rain motion; null when there is too little rain to measure one. */
    val speedKmh: Double?,
    /** Bearing the rain is moving towards, in degrees. */
    val headingDegrees: Double?,
    /** 0..1, how well the last frames explain each other as pure motion. */
    val coherence: Float,
    /** Nearest rain and the direction it lies in; null when none within range. */
    val nearestKm: Double?,
    val nearestBearing: Double?,
) {
    val rainingNow: Boolean get() = (samples.firstOrNull()?.second ?: 0f) >= RadarNowcaster.WET
}

/**
 * Nowcasting from observation instead of from a model.
 *
 * The method is classical: find the displacement that best maps the previous
 * radar frame onto the current one, then assume the rain keeps moving that way.
 * It knows nothing about cells growing or collapsing, which is why it stops at an
 * hour and why [RadarOutlook.coherence] is carried along — for those sixty
 * minutes it still beats every numerical model.
 */
object RadarNowcaster {

    const val WET = 0.2f
    private const val CELL = 4          // km per matching cell
    private const val HALF = 38         // matching window half-size, in cells
    private const val MAX_KMH = 110.0
    private const val RANGE_KM = 120

    fun outlook(frames: List<RadarGrid>, place: Coordinates): RadarOutlook? {
        val ordered = frames.sortedBy { it.epochSeconds }
        val latest = ordered.lastOrNull() ?: return null
        if (!latest.covers(place)) return null
        val (column, row) = latest.cellOf(place)

        val motions = ordered.zipWithNext().mapNotNull { (a, b) -> motion(a, b, column, row) }
        val usable = motions.filter { it.score > 0.35 }
        val weight = usable.sumOf { it.score }
        val east = if (weight > 0) usable.sumOf { it.east * it.score } / weight else null
        val south = if (weight > 0) usable.sumOf { it.south * it.score } / weight else null
        // Two vectors pointing different ways are not one confident vector.
        val steadiness = if (usable.size < 2 || east == null || south == null) 0.75 else {
            val scatter = usable.map { hypot(it.east - east, it.south - south) }.average()
            (1.0 - scatter / 30.0).coerceIn(0.2, 1.0)
        }
        val coherence = if (weight > 0) (weight / usable.size * steadiness).toFloat().coerceIn(0f, 1f) else 0f

        val samples = (0..60 step 5).map { minute ->
            val hours = minute / 60.0
            val c = column - (east ?: 0.0) * hours
            val r = row - (south ?: 0.0) * hours
            // Look at a wider patch the further out we go: position error grows.
            minute to (latest.meanAround(c, r, 1.5 + minute / 12.0) ?: 0f)
        }
        val nearest = nearestRain(latest, column, row)
        return RadarOutlook(
            observedEpoch = latest.epochSeconds,
            samples = samples,
            speedKmh = if (east != null && south != null) hypot(east, south) else null,
            headingDegrees = if (east != null && south != null && hypot(east, south) > 3) {
                (Math.toDegrees(atan2(east, -south)) + 360) % 360
            } else null,
            coherence = coherence,
            nearestKm = nearest?.first,
            nearestBearing = nearest?.second,
        )
    }

    /**
     * Turns an outlook into the app's nowcast, or null when the radar has
     * nothing to add to what the models say: rain nowhere near, or motion too
     * incoherent to extrapolate.
     */
    fun toNowcast(outlook: RadarOutlook, nowEpoch: Long, model: Nowcast?, snow: Boolean): Nowcast? {
        val age = ((nowEpoch - outlook.observedEpoch) / 60).toInt()
        if (age > 35) return null
        val ahead = outlook.samples.map { (it.first - age) to it.second }.filter { it.first >= -4 }
        if (ahead.size < 4) return null
        val wetNow = ahead.first().second >= WET
        val score = (0.5f + outlook.coherence * 0.45f).coerceAtMost(0.93f)
        val confidence = Confidence(score, Confidence.bandFor(score), 1)
        val slack = if (outlook.coherence > 0.7f) 5 else 10
        val peak = ahead.maxOf { it.second }.toDouble()

        if (wetNow) {
            val stop = ahead.firstOrNull { it.second < WET }?.first
            return if (stop == null || outlook.coherence < 0.35f) Nowcast(
                NowcastKind.Ongoing, peakIntensityMmH = peak, isSnow = snow, confidence = confidence, horizonHours = 1,
            ) else Nowcast(
                NowcastKind.Stopping,
                endMinutesLow = (stop - slack).coerceAtLeast(5), endMinutesHigh = (stop + slack).coerceAtLeast(10),
                peakIntensityMmH = peak, isSnow = snow, confidence = confidence, horizonHours = 1,
            )
        }
        val start = ahead.firstOrNull { it.second >= WET }?.first
        if (start != null && outlook.coherence >= 0.35f) return Nowcast(
            NowcastKind.StartingSoon,
            startMinutesLow = (start - slack).coerceAtLeast(5), startMinutesHigh = (start + slack).coerceAtLeast(10),
            peakIntensityMmH = peak, isSnow = snow, confidence = confidence, horizonHours = 1,
        )
        // Radar sees nothing coming within the hour. If the model claimed it is
        // raining right now, observation wins; otherwise leave the model's
        // longer view alone.
        return if (model?.kind == NowcastKind.Ongoing || model?.kind == NowcastKind.Stopping) {
            Nowcast(NowcastKind.Dry, confidence = confidence, horizonHours = 1)
        } else null
    }

    private class Motion(val east: Double, val south: Double, val score: Double)

    /** Displacement in km/h between two frames, by normalised cross-correlation. */
    private fun motion(a: RadarGrid, b: RadarGrid, column: Double, row: Double): Motion? {
        val hours = (b.epochSeconds - a.epochSeconds) / 3600.0
        if (hours <= 0 || hours > 0.6) return null
        val reach = (MAX_KMH * hours / CELL).roundToInt().coerceIn(1, 12)
        val size = HALF * 2 + 1
        val from = patch(a, column, row, HALF + reach)
        val to = patch(b, column, row, HALF)
        if (to.count { it > 0f } < 12 || from.count { it > 0f } < 12) return null
        val wide = (HALF + reach) * 2 + 1
        val scores = Array(reach * 2 + 1) { DoubleArray(reach * 2 + 1) }
        var best = -1.0
        var bestX = 0
        var bestY = 0
        val toEnergy = sqrt(to.sumOf { (it * it).toDouble() })
        for (dy in -reach..reach) for (dx in -reach..reach) {
            // Rain at p in the new frame came from p - d in the old one.
            var product = 0.0
            var energy = 0.0
            for (y in 0 until size) {
                val line = (y + reach - dy) * wide + reach - dx
                for (x in 0 until size) {
                    val old = from[line + x]
                    if (old == 0f) continue
                    energy += old * old
                    product += old * to[y * size + x]
                }
            }
            val score = if (energy > 0) product / (sqrt(energy) * toEnergy) else 0.0
            scores[dy + reach][dx + reach] = score
            if (score > best) { best = score; bestX = dx; bestY = dy }
        }
        fun refine(low: Double?, mid: Double, high: Double?): Double {
            if (low == null || high == null) return 0.0
            val curve = low - 2 * mid + high
            return if (curve >= -1e-9) 0.0 else (0.5 * (low - high) / curve).coerceIn(-0.5, 0.5)
        }
        val ix = bestX + reach
        val iy = bestY + reach
        val subX = refine(scores[iy].getOrNull(ix - 1), best, scores[iy].getOrNull(ix + 1))
        val subY = refine(scores.getOrNull(iy - 1)?.get(ix), best, scores.getOrNull(iy + 1)?.get(ix))
        return Motion((bestX + subX) * CELL / hours, (bestY + subY) * CELL / hours, best)
    }

    /** A coarse, log-compressed copy, so one violent core does not own the match. */
    private fun patch(grid: RadarGrid, column: Double, row: Double, half: Int): FloatArray {
        val size = half * 2 + 1
        val c0 = column.roundToInt() - half * CELL
        val r0 = row.roundToInt() - half * CELL
        return FloatArray(size * size) { i ->
            val c = c0 + (i % size) * CELL
            val r = r0 + (i / size) * CELL
            var sum = 0f
            for (dr in 0 until CELL step 2) for (dc in 0 until CELL step 2) sum += grid.at(c + dc, r + dr) ?: 0f
            val mean = sum / 4f
            if (mean < 0.1f) 0f else kotlin.math.ln(1f + mean * 4f)
        }
    }

    private fun nearestRain(grid: RadarGrid, column: Double, row: Double): Pair<Double, Double>? {
        var best = Double.MAX_VALUE
        var bearing = 0.0
        val c0 = column.roundToInt()
        val r0 = row.roundToInt()
        for (dr in -RANGE_KM..RANGE_KM) for (dc in -RANGE_KM..RANGE_KM) {
            val d = (dr * dr + dc * dc).toDouble()
            if (d >= best || d > RANGE_KM * RANGE_KM) continue
            if ((grid.at(c0 + dc, r0 + dr) ?: 0f) < 0.3f) continue
            // A lone pixel is usually clutter, not weather.
            if ((grid.meanAround((c0 + dc).toDouble(), (r0 + dr).toDouble(), 1.5) ?: 0f) < 0.2f) continue
            best = d
            bearing = (Math.toDegrees(atan2(dc.toDouble(), -dr.toDouble())) + 360) % 360
        }
        return if (best == Double.MAX_VALUE) null else sqrt(best) to bearing
    }
}
