package app.sereno.weather

import app.sereno.weather.data.provider.EnsembleProvider
import app.sereno.weather.data.provider.MeteoAlarmProvider
import app.sereno.weather.data.provider.OpenMeteoProvider
import app.sereno.weather.data.net.Http
import app.sereno.weather.domain.model.AlertKind
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.domain.model.Nowcast
import app.sereno.weather.domain.model.NowcastKind
import app.sereno.weather.domain.model.WeatherModel
import app.sereno.weather.domain.radar.GeoTiff
import app.sereno.weather.domain.radar.ItalyProjection
import app.sereno.weather.domain.radar.RadarGrid
import app.sereno.weather.domain.radar.RadarNowcaster
import app.sereno.weather.domain.synthesis.ConfidenceEngine
import app.sereno.weather.domain.synthesis.Synthesizer
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parsers checked against responses captured from the real services on 27 December 2026. */
class LiveDataTest {

    private fun fixture(name: String): ByteArray =
        GZIPInputStream(javaClass.getResourceAsStream("/fixtures/$name.gz")!!).readBytes()

    private val now = 1_798_411_200L // 23:40 in Correggio

    private val forecast by lazy {
        OpenMeteoProvider(Http(File(System.getProperty("java.io.tmpdir")!!, "sereno-http-test")))
            .parseMultiModel(String(fixture("multi.json")), WeatherModel.requested, 0)
    }

    @Test
    fun `every requested model answers for the Po valley`() {
        val missing = forecast.availability.filterNot { it.available }.map { it.model }
        assertTrue("missing: $missing", missing.isEmpty())
        assertEquals(WeatherModel.entries.size, forecast.series.size)
    }

    @Test
    fun `the real response blends into a plausible winter forecast`() {
        val result = Synthesizer.synthesize(forecast.series, now)
        val ahead = result.hours.filter { it.epochSeconds >= now }
        assertTrue(ahead.size > 300)
        ahead.take(240).forEach { hour ->
            assertTrue("t=${hour.temperature}", hour.temperature!! in -15.0..20.0)
            assertTrue(hour.contributors.isNotEmpty())
        }
        val tomorrow = result.days.first { it.epochSeconds > now }
        assertTrue(tomorrow.temperatureMax!! > tomorrow.temperatureMin!!)
        // Sunrise in late December is a bit before eight, local time.
        val sunriseHour = ((tomorrow.sunriseEpoch!! + forecast.utcOffsetSeconds) % 86_400) / 3600
        assertEquals(7L, sunriseHour)
    }

    @Test
    fun `models sharing a core do not count as independent evidence`() {
        val family = listOf(WeatherModel.Icon2I, WeatherModel.IconD2, WeatherModel.IconEu, WeatherModel.IconGlobal)
        val mixed = listOf(WeatherModel.Icon2I, WeatherModel.EcmwfIfs, WeatherModel.Gfs, WeatherModel.Ukmo)
        assertTrue(ConfidenceEngine.independentCount(family) < 2.1f)
        assertEquals(4f, ConfidenceEngine.independentCount(mixed), 0.001f)
    }

    @Test
    fun `ensemble percentiles are ordered and count all members`() {
        val days = EnsembleProvider.parse(String(fixture("ensemble.json")))
        assertTrue("days=${days.size}", days.size >= 13)
        days.forEach {
            assertTrue(it.maxP10 <= it.maxP50 && it.maxP50 <= it.maxP90)
            assertTrue(it.wetMembers in 0..it.members)
            assertEquals(51, it.members)
        }
        assertTrue("spread should grow", days.last().run { maxP90 - maxP10 } > days.first().run { maxP90 - maxP10 })
    }

    @Test
    fun `official warnings are matched to the right region`() {
        val body = String(fixture("meteoalarm.json"))
        val piedmont = MeteoAlarmProvider.parse(body, MeteoAlarmProvider.regionKey("Piemonte")!!, true, now)
        assertTrue(piedmont.any { it.kind == AlertKind.Fog })
        assertTrue(piedmont.none { it.derived || "DISCLAIMER" in it.detail })
        assertEquals("emilia", MeteoAlarmProvider.regionKey("Emilia-Romagna"))
        assertEquals("emilia", MeteoAlarmProvider.regionKey("Emilia e Romagna"))
        assertEquals("valled", MeteoAlarmProvider.regionKey("Valle d’Aosta/Vallée d'Aoste"))
        assertEquals("puglia", MeteoAlarmProvider.regionKey("Apulia"))
        assertNull(MeteoAlarmProvider.regionKey(null))
    }

    // ---- radar -------------------------------------------------------------

    @Test
    fun `projection agrees with PROJ to within a few metres`() {
        // Reference values from pyproj, +proj=tmerc +lat_0=42 +lon_0=12.5.
        listOf(
            Triple(44.7706, 10.7803, -136133.06 to 309253.41),
            Triple(40.35, 18.17, 481829.93 to -167781.10),
            Triple(38.11, 13.36, 75423.63 to -431579.77),
            Triple(45.74, 7.32, -403121.17 to 428618.77),
        ).forEach { (latitude, longitude, expected) ->
            val (x, y) = ItalyProjection.forward(latitude, longitude)
            assertTrue("x off by ${x - expected.first}", abs(x - expected.first) < 5)
            assertTrue("y off by ${y - expected.second}", abs(y - expected.second) < 5)
        }
    }

    @Test
    fun `a real DPC composite decodes to the values the reference reader gives`() {
        val grid = GeoTiff.decode(fixture("sri.tif"), now)
        assertEquals(1200, grid.width)
        assertEquals(1400, grid.height)
        // Peak cell, as read by tifffile.
        assertEquals(11.455f, grid.at(521, 739)!!, 0.01f)
        assertEquals(0f, grid.at(700, 500)!!, 0f)
        var wet = 0
        var blind = 0
        for (r in 0 until 1400) for (c in 0 until 1200) { val v = grid.at(c, r); if (v == null) blind++ else if (v > 0.1f) wet++ }
        assertEquals(771_273, blind)
        assertTrue("wet=$wet", abs(wet - 25_696) < 300)
        assertTrue(grid.covers(Coordinates(44.77, 10.78)))
    }

    /** A rain band centred [eastKm] east and [southKm] south of the place. */
    private fun band(epoch: Long, place: Coordinates, eastKm: Double, southKm: Double): RadarGrid {
        val shape = RadarGrid(epoch, 1200, 1400, -600_000.0, 650_000.0, 1000.0, ShortArray(1200 * 1400))
        val (c0, r0) = shape.cellOf(place)
        val cells = ShortArray(1200 * 1400) { i ->
            val dx = (i % 1200) - (c0 + eastKm)
            val dy = (i / 1200) - (r0 + southKm)
            val v = 9.0 * kotlin.math.exp(-(dx * dx / 220.0 + dy * dy / 700.0)) - 0.3
            RadarGrid.quantise(v.coerceAtLeast(0.0).toFloat())
        }
        return RadarGrid(epoch, 1200, 1400, -600_000.0, 650_000.0, 1000.0, cells)
    }

    @Test
    fun `rain approaching from the west is tracked and timed`() {
        val place = Coordinates(44.77, 10.78)
        // 48 km/h eastwards: 12 km every quarter hour; the core is 40 km away.
        val frames = listOf(
            band(now - 1800, place, -64.0, 0.0), band(now - 900, place, -52.0, 0.0), band(now, place, -40.0, 0.0),
        )
        val outlook = RadarNowcaster.outlook(frames, place)!!
        assertEquals(48.0, outlook.speedKmh!!, 6.0)
        assertTrue("heading ${outlook.headingDegrees}", abs(outlook.headingDegrees!! - 90) < 8)
        val nowcast = RadarNowcaster.toNowcast(outlook, now, null, snow = false)!!
        assertEquals(NowcastKind.StartingSoon, nowcast.kind)
        assertTrue("${nowcast.startMinutesLow}-${nowcast.startMinutesHigh}", nowcast.startMinutesLow!! in 5..35)
        assertTrue(nowcast.startMinutesHigh!! > nowcast.startMinutesLow!!)
    }

    @Test
    fun `rain moving away never produces a warning`() {
        val place = Coordinates(44.77, 10.78)
        val frames = listOf(
            band(now - 1800, place, 40.0, 0.0), band(now - 900, place, 52.0, 0.0), band(now, place, 64.0, 0.0),
        )
        val outlook = RadarNowcaster.outlook(frames, place)!!
        assertNull(RadarNowcaster.toNowcast(outlook, now, null, snow = false))
        // ...but it does overrule a model that thinks it is already raining.
        val model = Nowcast(NowcastKind.Ongoing)
        assertEquals(NowcastKind.Dry, RadarNowcaster.toNowcast(outlook, now, model, snow = false)!!.kind)
    }

    @Test
    fun `an old composite is not used`() {
        val place = Coordinates(44.77, 10.78)
        val outlook = RadarNowcaster.outlook(listOf(band(now, place, 0.0, 0.0)), place)
        assertNotNull(outlook)
        assertTrue(outlook!!.rainingNow)
        assertNull(RadarNowcaster.toNowcast(outlook, now + 3600, null, snow = false))
    }
}
