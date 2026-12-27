package app.sereno.weather.domain.radar

import app.sereno.weather.domain.model.Coordinates
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * One national radar composite: surface rainfall in mm/h on a 1 km grid.
 *
 * Values are held as hundredths of a millimetre in shorts. A float grid would be
 * 6.7 MB per frame, and an hour of animation is a dozen frames.
 */
class RadarGrid(
    val epochSeconds: Long,
    val width: Int,
    val height: Int,
    /** Projected coordinates of the outer corner of the top-left cell, in metres. */
    private val originX: Double,
    private val originY: Double,
    private val cellSize: Double,
    private val cells: ShortArray,
) {
    /** mm/h, or null outside radar coverage. */
    fun at(column: Int, row: Int): Float? {
        if (column !in 0 until width || row !in 0 until height) return null
        val raw = cells[row * width + column]
        return if (raw < 0) null else raw / 100f
    }

    fun indexOf(column: Int, row: Int): Int = row * width + column

    fun valueAtIndex(index: Int): Float {
        if (index < 0) return NO_DATA
        val raw = cells[index]
        return if (raw < 0) NO_DATA else raw / 100f
    }

    /** Fractional column/row of a coordinate. */
    fun cellOf(coordinates: Coordinates): Pair<Double, Double> {
        val (x, y) = ItalyProjection.forward(coordinates.latitude, coordinates.longitude)
        return (x - originX) / cellSize to (originY - y) / cellSize
    }

    fun covers(coordinates: Coordinates): Boolean {
        val (c, r) = cellOf(coordinates)
        return at(floor(c).toInt(), floor(r).toInt()) != null
    }

    /** Mean rate within [radius] cells of a point; null when mostly uncovered. */
    fun meanAround(column: Double, row: Double, radius: Double): Float? {
        var sum = 0.0
        var count = 0
        var seen = 0
        val reach = radius.toInt() + 1
        val c0 = floor(column).toInt()
        val r0 = floor(row).toInt()
        for (dr in -reach..reach) for (dc in -reach..reach) {
            if (dr * dr + dc * dc > radius * radius) continue
            seen++
            at(c0 + dc, r0 + dr)?.let { sum += it; count++ }
        }
        if (seen == 0 || count * 2 < seen) return null
        return (sum / count).toFloat()
    }

    companion object {
        const val NO_DATA = -1f
        fun quantise(mmPerHour: Float): Short =
            if (mmPerHour < 0f || mmPerHour.isNaN()) -1
            else (mmPerHour * 100f).roundToInt().coerceAtMost(Short.MAX_VALUE.toInt()).toShort()
    }
}

/**
 * The transverse Mercator projection the DPC composite is published in,
 * centred on 42°N 12.5°E (WGS84). Forward only: the app always asks "which cell
 * is this place in", never the reverse.
 */
object ItalyProjection {
    private const val A = 6378137.0
    private const val F = 1 / 298.257223563
    private const val E2 = F * (2 - F)
    private const val EP2 = E2 / (1 - E2)
    private val LAT0 = Math.toRadians(42.0)
    private val LON0 = Math.toRadians(12.5)

    private fun meridian(lat: Double): Double {
        val e4 = E2 * E2
        val e6 = e4 * E2
        return A * (
            (1 - E2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * lat -
                (3 * E2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * sin(2 * lat) +
                (15 * e4 / 256 + 45 * e6 / 1024) * sin(4 * lat) -
                (35 * e6 / 3072) * sin(6 * lat)
            )
    }

    private val M0 = meridian(LAT0)

    fun forward(latitude: Double, longitude: Double): Pair<Double, Double> {
        val lat = Math.toRadians(latitude)
        val n = A / sqrt(1 - E2 * sin(lat) * sin(lat))
        val t = tan(lat) * tan(lat)
        val c = EP2 * cos(lat) * cos(lat)
        val a = (Math.toRadians(longitude) - LON0) * cos(lat)
        val a2 = a * a
        val x = n * (a + (1 - t + c) * a2 * a / 6 +
            (5 - 18 * t + t * t + 72 * c - 58 * EP2) * a2 * a2 * a / 120)
        val y = meridian(lat) - M0 + n * tan(lat) * (a2 / 2 +
            (5 - t + 9 * c + 4 * c * c) * a2 * a2 / 24 +
            (61 - 58 * t + t * t + 600 * c - 330 * EP2) * a2 * a2 * a2 / 720)
        return x to y
    }
}

/**
 * Lookup table from a Web Mercator raster to radar cells.
 *
 * The composite is in its own projection, so it cannot simply be stretched over
 * the map: at the edges of Italy that would misplace rain by tens of kilometres.
 * The table is the same for every frame, so it is built once.
 */
class RadarWarp(grid: RadarGrid, val width: Int = 960, val height: Int = 1100) {
    val north = 47.9
    val south = 35.0
    val west = 4.4
    val east = 20.6
    private val lookup = IntArray(width * height)

    init {
        val top = mercatorY(north)
        val bottom = mercatorY(south)
        for (row in 0 until height) {
            val latitude = latitudeOf(top + (bottom - top) * (row + 0.5) / height)
            for (column in 0 until width) {
                val longitude = west + (east - west) * (column + 0.5) / width
                val (c, r) = grid.cellOf(Coordinates(latitude, longitude))
                val ci = floor(c).toInt()
                val ri = floor(r).toInt()
                lookup[row * width + column] =
                    if (ci in 0 until grid.width && ri in 0 until grid.height) grid.indexOf(ci, ri) else -1
            }
        }
    }

    /** ARGB pixels for [grid]; [colour] maps mm/h, transparent for no data. */
    fun render(grid: RadarGrid, colour: (Float) -> Int): IntArray {
        // Quantised palette: calling the ramp a million times per frame is what
        // would make scrubbing stutter.
        val palette = IntArray(1024) { colour(it * PALETTE_STEP) }
        return IntArray(lookup.size) { i ->
            val value = grid.valueAtIndex(lookup[i])
            if (value <= 0f) 0 else palette[(value / PALETTE_STEP).toInt().coerceAtMost(1023)]
        }
    }

    private fun mercatorY(latitude: Double) = ln(tan(PI / 4 + Math.toRadians(latitude) / 2))
    private fun latitudeOf(y: Double) = Math.toDegrees(atan(sinh(y)))

    private companion object { const val PALETTE_STEP = 0.1f }
}
