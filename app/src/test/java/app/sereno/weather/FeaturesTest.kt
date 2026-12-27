package app.sereno.weather

import app.sereno.weather.domain.advice.Advisor
import app.sereno.weather.domain.astro.Astro
import app.sereno.weather.domain.mock.MockWeather
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.i18n.Copy
import app.sereno.weather.i18n.Lang
import app.sereno.weather.domain.story.Narrator
import app.sereno.weather.ui.map.FieldMetric
import app.sereno.weather.ui.map.GeoBounds
import app.sereno.weather.ui.map.MapCamera
import app.sereno.weather.ui.map.WeatherFieldSource
import app.sereno.weather.ui.map.sharpLevel
import app.sereno.weather.update.Updater
import app.sereno.weather.update.Versions
import androidx.compose.ui.geometry.Offset
import java.time.Instant
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {
    private fun at(iso: String) = Instant.parse(iso).epochSecond
    private val rome = Coordinates(41.9, 12.5)
    private val now = 1_757_840_400L
    private val italian = Copy(Lang.It)

    // --- Sky, against published almanac values ---

    @Test fun `noon at the solstice is as high as it should be`() =
        assertEquals(71.5, Astro.sunAltitude(at("2026-06-21T11:12:00Z"), rome), 0.5)

    @Test fun `the sun is on the horizon at sunrise`() =
        assertEquals(-0.8, Astro.sunAltitude(at("2026-12-21T06:34:00Z"), rome), 0.7)

    @Test fun `the next full and new moon match the almanac`() {
        val moon = Astro.moon(at("2026-12-10T00:00:00Z"))
        assertTrue(abs(moon.nextFullEpoch - at("2026-12-24T01:28:00Z")) < 3 * 3600)
        val later = Astro.moon(at("2026-12-27T00:00:00Z"))
        assertTrue(abs(later.nextNewEpoch - at("2027-01-07T20:24:00Z")) < 3 * 3600)
        assertTrue(Astro.moon(at("2026-12-24T01:28:00Z")).illumination > 0.99)
    }

    // --- Advice ---

    private fun advice(state: MockWeather.State) =
        Advisor.advise(MockWeather.bundle(state, MockWeather.correggio, now, italian).hours, now, 7200)

    @Test fun `rain asks for an umbrella and a clear day does not`() {
        assertTrue(advice(MockWeather.State.Rain).umbrella)
        assertFalse(advice(MockWeather.State.ClearDay).umbrella)
    }

    @Test fun `snow asks for a coat`() = assertEquals(Advisor.Layer.Coat, advice(MockWeather.State.Snow).layer)

    @Test fun `the best time out is ahead and ordered`() {
        val a = advice(MockWeather.State.ClearDay)
        assertNotNull(a.bestFrom)
        assertTrue(a.bestTo!! > a.bestFrom!! && a.bestTo!! > now)
    }

    @Test fun `no data gives no advice rather than a guess`() {
        val a = Advisor.advise(emptyList(), now, 7200)
        assertNull(a.bestFrom); assertNull(a.layer); assertFalse(a.umbrella)
    }

    @Test fun `snow is never narrated as rain`() {
        val hours = MockWeather.bundle(MockWeather.State.Snow, MockWeather.correggio, now, italian).hours
        val story = Narrator.dayNarrative(hours.take(24), 7200, italian).orEmpty()
        assertFalse(story, "piogg" in story || "piovos" in story)
    }

    // --- Updates ---

    @Test fun `versions compare as numbers`() {
        assertTrue(Versions.isNewer("2.10", "2.9"))
        assertTrue(Versions.isNewer("v2.0.1", "2.0"))
        assertFalse(Versions.isNewer("2.0", "2.0.0"))
        assertFalse(Versions.isNewer("1.9", "2.0"))
        assertFalse(Versions.isNewer("latest", "2.0"))
    }

    private fun release(host: String, draft: Boolean = false, asset: String = "sereno-2.1.apk") = Json.parseToJsonElement(
        """{"tag_name":"v2.1","draft":$draft,"prerelease":false,"body":"Novità","assets":[{"name":"$asset","size":12,"state":"uploaded",
        "digest":"sha256:${"ab".repeat(32)}","browser_download_url":"$host/v2.1/$asset"}]}""",
    ).jsonObject

    private val home = "https://github.com/${Updater.REPOSITORY}/releases/download"

    @Test fun `a release is read with its digest`() {
        val r = Updater.parse(release(home))!!
        assertEquals("2.1", r.version)
        assertEquals("ab".repeat(32), r.sha256)
    }

    @Test fun `anything that is not our published apk is refused`() {
        assertNull(Updater.parse(release("https://example.com/releases/download")))
        assertNull(Updater.parse(release(home, draft = true)))
        assertNull(Updater.parse(release(home, asset = "notes.txt")))
    }

    // --- Map ---

    @Test fun `zooming keeps the point under the fingers still`() {
        val camera = MapCamera(rome, 7.0)
        val focus = Offset(300f, 900f)
        val before = camera.unproject(focus, 1000f, 2000f)
        val after = camera.zoomBy(1.7f, focus, 1000f, 2000f).unproject(focus, 1000f, 2000f)
        assertEquals(before.latitude, after.latitude, 0.01)
        assertEquals(before.longitude, after.longitude, 0.01)
    }

    @Test fun `tiles are never stretched much beyond their pixels`() {
        for (z in 40..140) {
            val zoom = z / 10.0
            assertTrue(Math.pow(2.0, zoom - sharpLevel(MapCamera(rome, zoom))) <= 1.4)
        }
    }

    @Test fun `the forecast grid lands each value where it belongs`() {
        val n = WeatherFieldSource.GRID
        val body = (0 until n * n).joinToString(",", "[", "]") {
            """{"hourly":{"time":[100,3700],"${FieldMetric.Precipitation.apiField}":[$it,null],"${FieldMetric.Cloud.apiField}":[50,60],"${FieldMetric.Wind.apiField}":[1,2]}}"""
        }
        val fields = WeatherFieldSource.parse(Json.parseToJsonElement(body), GeoBounds(40.0, 9.0, 45.0, 14.0))!!
        val rain = fields.getValue(FieldMetric.Precipitation)
        assertEquals(2, rain.hourCount)
        assertEquals((3 * n + 4).toFloat(), rain.valueAt(0, 4, 3), 0f)
        assertEquals(60f, fields.getValue(FieldMetric.Cloud).valueAt(1, 0, 0), 0f)
        assertNull(WeatherFieldSource.parse(Json.parseToJsonElement("""{"error":true}"""), GeoBounds(0.0, 0.0, 1.0, 1.0)))
    }

    @Test fun `a small pan needs no new forecast`() {
        val view = GeoBounds(43.0, 9.0, 46.0, 12.0)
        val fetched = view.padded(0.3)
        assertTrue(fetched.serves(GeoBounds(43.5, 9.5, 46.5, 12.5)))
        assertFalse(fetched.serves(GeoBounds(46.0, 12.0, 49.0, 15.0)))
        assertFalse(fetched.serves(GeoBounds(44.0, 10.0, 44.5, 10.5)))
    }
}
