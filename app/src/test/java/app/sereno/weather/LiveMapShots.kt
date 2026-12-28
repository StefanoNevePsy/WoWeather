package app.sereno.weather

import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import app.sereno.weather.data.net.Http
import app.sereno.weather.data.prefs.SerenoSettings
import app.sereno.weather.data.provider.RadarDpcProvider
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.SerenoTheme
import app.sereno.weather.design.ThemeMode
import app.sereno.weather.design.scene.LocalScene
import app.sereno.weather.domain.mock.MockWeather
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.i18n.Copy
import app.sereno.weather.i18n.Lang
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.Tab
import app.sereno.weather.ui.map.MapScreen
import app.sereno.weather.ui.skin.NavBar
import app.sereno.weather.ui.skin.NavItem
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The map against the real services, rendered to PNGs. Skipped unless MAP is set,
 * because it needs the network: MAP="Sky:Radar Poster:Satellite".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xxhdpi")
class LiveMapShots {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun map() {
        val wanted = System.getenv("MAP").orEmpty().split(' ').filter { ':' in it }
        assumeTrue(wanted.isNotEmpty())
        val now = System.currentTimeMillis() / 1000
        val copy = Copy(Lang.It)
        // MAP_AT="51.5,-0.12" looks somewhere else, beyond the reach of the Italian radar.
        val at = System.getenv("MAP_AT")?.split(',')?.map { it.toDouble() }
        val place = if (at == null) MockWeather.correggio else MockWeather.correggio.copy(name = "Altrove", coordinates = Coordinates(at[0], at[1]))
        val state = AppState(settings = SerenoSettings(language = Lang.It), copy = copy, places = listOf(place), selectedPlaceId = place.id)
        val cache = File("build/tmp/live-map").apply { mkdirs() }
        val http = Http(cache)
        val radar = RadarDpcProvider(http, cache)
        var index by mutableIntStateOf(0)
        compose.setContent {
            key(index) {
                val style = DesignStyle.valueOf(wanted[index].substringBefore(':'))
                SerenoTheme(state.mood, if (wanted[index].endsWith("Dark")) ThemeMode.Dark else ThemeMode.Light, style, reduceMotionOverride = true) {
                    CompositionLocalProvider(LocalScene provides state.scene(now)) {
                        Box(Modifier.fillMaxSize()) {
                            MapScreen(state, Formatter(state.settings, copy, 3600), http, radar, now)
                            NavBar(Tab.entries.map { NavItem(it.label(copy), it.glyph) }, 3, {}, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        wanted.forEachIndexed { i, name ->
            index = i
            compose.waitForIdle()
            val layer = name.substringAfter(':').removeSuffix("Dark")
            if (layer != "Radar") compose.onAllNodes(hasText(layer, ignoreCase = true))[0].performSemanticsAction(SemanticsActions.OnClick)
            // Real time, for real downloads.
            val pixel = android.graphics.Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
            repeat(System.getenv("MAP_WAIT")?.toInt() ?: 300) { n ->
                // Nothing draws by itself here, and tiles are requested by drawing.
                if (n % 10 == 0) compose.activity.window.decorView.draw(pixel)
                Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            val view: View = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            File("build/screenshots").mkdirs()
            File("build/screenshots/map-${name.replace(':', '-')}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
