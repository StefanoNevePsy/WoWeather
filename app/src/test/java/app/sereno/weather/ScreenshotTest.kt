package app.sereno.weather

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sereno.weather.data.ForecastResource
import app.sereno.weather.data.prefs.SerenoSettings
import app.sereno.weather.design.AmbientClock
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.SerenoTheme
import app.sereno.weather.design.ThemeMode
import app.sereno.weather.design.scene.LocalScene
import app.sereno.weather.design.scene.PhosphorGlass
import app.sereno.weather.design.scene.Scene
import app.sereno.weather.domain.mock.MockWeather
import app.sereno.weather.domain.model.AirQuality
import app.sereno.weather.domain.model.EnsembleDay
import app.sereno.weather.domain.radar.RadarOutlook
import app.sereno.weather.i18n.Copy
import app.sereno.weather.i18n.Lang
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.LocationPermissionState
import app.sereno.weather.ui.Tab
import app.sereno.weather.ui.daydetail.DayDetailScreen
import app.sereno.weather.ui.days.DaysScreen
import app.sereno.weather.ui.lab.LabScreen
import app.sereno.weather.ui.places.PlacesScreen
import app.sereno.weather.ui.settings.SettingsActions
import app.sereno.weather.ui.settings.SettingsScreen
import app.sereno.weather.ui.skin.NavBar
import app.sereno.weather.ui.skin.NavItem
import app.sereno.weather.ui.today.TodayScreen
import app.sereno.weather.update.Release
import app.sereno.weather.update.UpdateState
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real screens to PNGs so the design can be looked at.
 *
 * Nothing fails on a pixel; a crash while composing or drawing does fail. Set
 * SHOTS to a regular expression to render only some. `setContent` works once per
 * rule, so the screen is swapped through a piece of state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Shots {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outputDir = File("build/screenshots").apply { mkdirs() }
    private val now = 1_757_840_400L

    class Shot(val name: String, val style: DesignStyle, val state: AppState, val theme: ThemeMode = ThemeMode.Light, val tab: Tab? = Tab.Today, val content: @Composable () -> Unit)

    protected fun stateFor(mock: MockWeather.State, language: Lang = Lang.It): AppState {
        val copy = Copy(language)
        val raw = MockWeather.bundle(mock, MockWeather.correggio, now, copy)
        val bundle = raw.copy(
            ensemble = raw.days.mapIndexed { i, d ->
                val hi = d.temperatureMax ?: 20.0
                val lo = d.temperatureMin ?: 10.0
                val w = 0.5 + i * 0.42
                EnsembleDay(d.epochSeconds, hi - w, hi, hi + w, lo - w, lo, lo + w, 0.5, 4.0 + i, (d.precipitationProbabilityMax ?: 0.0).toInt() * 51 / 100, 51)
            },
            airQuality = AirQuality(now, 47, 12.0, 20.0, 60.0, 12.0, 2.0, pollenGrass = 9.0),
        )
        return AppState(
            settings = SerenoSettings(language = language, reduceMotion = true, mockState = mock.key), copy = copy,
            places = listOf(MockWeather.correggio, MockWeather.correggio.copy(id = "b", name = "Reggio Emilia")), selectedPlaceId = MockWeather.correggio.id,
            forecast = ForecastResource.Data(bundle, refreshing = false), locationState = LocationPermissionState.Denied,
            placeSummaries = mapOf(MockWeather.correggio.id to bundle, "b" to bundle),
            radarOutlook = RadarOutlook(now - 300, listOf(0 to 0f), 42.0, 80.0, 0.8f, 38.0, 285.0),
        )
    }

    private fun AppState.formatter() = Formatter(settings, copy, bundle?.utcOffsetSeconds ?: 7200)

    protected fun shots(): List<Shot> = buildList {
        val rain = stateFor(MockWeather.State.Rain)
        val clear = stateFor(MockWeather.State.ClearDay)
        val night = stateFor(MockWeather.State.ClearNight)
        val storm = stateFor(MockWeather.State.Storm)
        val snow = stateFor(MockWeather.State.Snow)
        val fog = stateFor(MockWeather.State.Fog)
        val overcast = stateFor(MockWeather.State.Overcast)
        val partly = stateFor(MockWeather.State.PartlyCloudy)
        DesignStyle.entries.forEach { s ->
            val n = s.name.lowercase()
            add(Shot("$n-today-partly", s, partly) { today(partly) })
            add(Shot("$n-today-rain", s, rain) { today(rain) })
            add(Shot("$n-today-clear", s, clear) { today(clear) })
            add(Shot("$n-today-night", s, night) { today(night) })
            add(Shot("$n-today-storm", s, storm, ThemeMode.Dark) { today(storm) })
            add(Shot("$n-today-snow", s, snow) { today(snow) })
            add(Shot("$n-today-fog", s, fog) { today(fog) })
            add(Shot("$n-today-overcast", s, overcast) { today(overcast) })
            add(Shot("$n-dark", s, partly, ThemeMode.Dark) { today(partly) })
            add(Shot("$n-days", s, partly, tab = Tab.Days) { DaysScreen(partly, partly.formatter(), now, rememberScrollState(), {}, {}) })
            add(Shot("$n-lab", s, partly, tab = Tab.Models) { LabScreen(partly, partly.formatter(), now, rememberScrollState()) })
            add(Shot("$n-detail", s, rain, tab = null) { DayDetailScreen(rain.bundle, rain.bundle!!.days[1].epochSeconds, rain.formatter(), rain.copy, now, {}) })
            add(Shot("$n-places", s, partly, tab = null) { PlacesScreen(partly, partly.formatter(), {}, {}, {}, {}, {}, { _, _ -> }, {}) })
            add(Shot("$n-settings", s, partly.copy(settings = partly.settings.copy(style = s)), tab = null) {
                SettingsScreen(partly.copy(settings = partly.settings.copy(style = s)), UpdateState.Available(Release("2.1", "- Radar più veloce\n- Nuovo stile", "", 1, null)), "2.0", SettingsActions(), {})
            })
            val empty = AppState(copy = partly.copy, locationState = LocationPermissionState.Denied)
            add(Shot("$n-welcome", s, empty) { today(empty) })
            val failed = partly.copy(forecast = ForecastResource.Failed(null, java.io.IOException("x")))
            add(Shot("$n-failed", s, failed) { today(failed) })
            val loading = partly.copy(forecast = ForecastResource.Loading)
            add(Shot("$n-loading", s, loading) { today(loading) })
        }
    }

    protected fun render(prefix: String, shots: List<Shot>) {
        val only = System.getenv("SHOTS")?.toRegex() ?: Regex("today-(rain|clear)|days|settings")
        val wanted = shots.filter { only.containsMatchIn(it.name) }
        if (wanted.isEmpty()) return
        var index by mutableIntStateOf(0)
        compose.setContent {
            val shot = wanted[index]
            key(index) {
                SerenoTheme(shot.state.mood, shot.theme, shot.style, reduceMotionOverride = true) {
                    CompositionLocalProvider(LocalScene provides shot.state.scene(now)) {
                        Box(Modifier.fillMaxSize()) {
                            Scene()
                            shot.content()
                            if (shot.tab != null) NavBar(Tab.entries.map { NavItem(it.label(shot.state.copy), it.glyph) }, shot.tab.ordinal, {}, Modifier.align(Alignment.BottomCenter))
                            if (shot.style == DesignStyle.Phosphor) PhosphorGlass(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        wanted.forEachIndexed { i, shot ->
            index = i
            compose.waitForIdle()
            val view: View = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            File(outputDir, "$prefix${shot.name}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Frames of the first seconds with every animation running. */
    protected fun film(state: AppState, atMillis: List<Long>) {
        val styles = DesignStyle.entries
        var index by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(index) {
                SerenoTheme(state.mood, ThemeMode.Light, styles[index], reduceMotionOverride = false) {
                    CompositionLocalProvider(LocalScene provides state.scene(now)) {
                        AmbientClock {
                            Box(Modifier.fillMaxSize()) {
                                Scene(); today(state)
                                if (styles[index] == DesignStyle.Phosphor) PhosphorGlass(Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        styles.forEachIndexed { i, style ->
            index = i
            var clock = 0L
            atMillis.forEach { t ->
                while (clock < t) { compose.mainClock.advanceTimeBy(48); clock += 48 }
                val view: View = compose.activity.window.decorView
                val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(image))
                File(outputDir, "film-${style.name.lowercase()}-$t.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** Shapes and time per frame of the scene alone, once everything has settled. */
    protected fun measure(states: List<AppState>, report: (DesignStyle, AppState, Int, Double) -> Unit) {
        val cases = DesignStyle.entries.flatMap { s -> states.map { s to it } }
        var index by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(index) {
                val (style, state) = cases[index]
                SerenoTheme(state.mood, ThemeMode.Light, style, reduceMotionOverride = false) {
                    CompositionLocalProvider(LocalScene provides state.scene(now)) { AmbientClock { Box(Modifier.fillMaxSize()) { Scene() } } }
                }
            }
        }
        cases.forEachIndexed { i, (style, state) ->
            index = i
            repeat(6) { compose.mainClock.advanceTimeBy(48) }
            val view: View = compose.activity.window.decorView
            val canvas = CountingCanvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888))
            repeat(3) { compose.mainClock.advanceTimeBy(48); view.draw(canvas) }
            canvas.paths = 0
            var nanos = 0L
            repeat(8) { compose.mainClock.advanceTimeBy(48); val t = System.nanoTime(); view.draw(canvas); nanos += System.nanoTime() - t }
            report(style, state, canvas.paths / 8, nanos / 8e6)
        }
    }

    @Composable
    private fun today(state: AppState) = TodayScreen(
        state = state, formatter = state.formatter(), nowEpoch = now, scrollState = rememberScrollState(),
        onOpenPlaces = {}, onOpenSettings = {}, onOpenDay = {}, onOpenMap = {}, onRefresh = {}, onRequestLocation = {}, onSwipePlace = {},
    )
}

/** What a phone shows before scrolling. */
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PhoneShots : Shots() {
    @Test fun phone() = render("", shots())
}

/** Whole pages at once, on an impossibly tall screen. */
@Config(sdk = [35], qualifiers = "w411dp-h3900dp-hdpi")
class PageShots : Shots() {
    @Test fun page() = render("page-", shots())
}

/** Large text, small phone. */
@Config(sdk = [35], qualifiers = "w340dp-h2600dp-hdpi", fontScale = 1.35f)
class LargeTextShots : Shots() {
    @Test fun largeText() = render("large-", shots())
}

/** The same screen a few moments apart, to see that things move and then settle. */
@Config(sdk = [35], qualifiers = "w411dp-h1500dp-hdpi")
class MotionShots : Shots() {
    @Test fun motion() = film(stateFor(MockWeather.State.Rain), listOf(200, 700, 1600, 6000))
}
