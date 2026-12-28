package app.sereno.weather

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sereno.weather.core.Container
import app.sereno.weather.design.AmbientClock
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.LocalChartAxes
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.SerenoTheme
import app.sereno.weather.design.scene.LocalScene
import app.sereno.weather.design.scene.PhosphorGlass
import app.sereno.weather.design.scene.Scene
import app.sereno.weather.i18n.Lang
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.Navigator
import app.sereno.weather.ui.Overlay
import app.sereno.weather.ui.OverlayHost
import app.sereno.weather.ui.SerenoViewModel
import app.sereno.weather.ui.Tab
import app.sereno.weather.ui.TabHost
import app.sereno.weather.ui.daydetail.DayDetailScreen
import app.sereno.weather.ui.days.DaysScreen
import app.sereno.weather.ui.debug.DebugScreen
import app.sereno.weather.ui.lab.LabScreen
import app.sereno.weather.ui.map.MapScreen
import app.sereno.weather.ui.places.PlacesScreen
import app.sereno.weather.ui.rememberNavigator
import app.sereno.weather.ui.settings.SettingsActions
import app.sereno.weather.ui.settings.SettingsScreen
import app.sereno.weather.ui.skin.LocalBarInk
import app.sereno.weather.ui.skin.NavBar
import app.sereno.weather.ui.skin.NavItem
import app.sereno.weather.ui.skin.StyleSwitchHost
import app.sereno.weather.ui.today.TodayScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val container = (application as SerenoApplication).container
        setContent { SerenoApp(container) }
    }
}

/**
 * The app shell.
 *
 * One backdrop behind everything, tabs that cross-fade over it, and overlays
 * that rise on top. The backdrop lives here rather than inside each screen so
 * that switching tabs does not rebuild the sky — the atmosphere is continuous,
 * which is a large part of why the app feels like one place rather than five.
 */
@Composable
fun SerenoApp(container: Container) {
    // Read through LocalConfiguration rather than Context.resources: the
    // Compose local recomposes on a locale change, the Context field does not.
    val configuration = LocalConfiguration.current
    val deviceLanguage = remember(configuration) {
        Lang.fromTag(configuration.locales[0]?.language ?: "en")
    }

    val viewModel: SerenoViewModel = viewModel(
        factory = SerenoViewModel.factory(container, deviceLanguage),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = rememberNavigator()

    // A single clock for the whole UI. Ticking once a minute keeps "updated 3
    // minutes ago" and the now-marker honest without recomposing constantly.
    var nowEpoch by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowEpoch = System.currentTimeMillis() / 1000
        }
    }

    // Asked right after location, once: a severe-weather warning that Android
    // silently discards is worse than none, because people rely on it.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        viewModel.resolveLocation()
        if (granted.values.any { it } && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val askLocation: () -> Unit = {
        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    val update by container.updater.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onForeground()
        onPauseOrDispose { }
    }

    val scene = remember(state, nowEpoch) { state.scene(nowEpoch) }
    val formatter = remember(state.settings, state.copy, state.bundle?.utcOffsetSeconds) {
        Formatter(state.settings, state.copy, state.bundle?.utcOffsetSeconds ?: 0)
    }
    BackHandler(enabled = navigator.overlays.isNotEmpty() || navigator.tab != Tab.Today) {
        if (!navigator.pop()) navigator.select(Tab.Today)
    }
    val scrolls = Tab.entries.associateWith { rememberScrollState() }
    val covered = remember { mutableStateOf(false) }

    SerenoTheme(state.mood, state.settings.themeMode, state.settings.style, state.settings.reduceMotion) {
        AmbientClock {
            CompositionLocalProvider(LocalChartAxes provides state.settings.chartAxes, LocalScene provides scene) {
                StyleSwitchHost { switch ->
                    BarIcons(navigator)
                    Box(
                        // A screen fully hidden by another has no reason to draw.
                        Modifier.fillMaxSize().drawWithContent { if (!covered.value) drawContent() },
                    ) {
                        // The map covers the scene completely, so once it is in place the scene rests.
                        val mapped = remember { mutableStateOf(false) }
                        LaunchedEffect(navigator.tab) { mapped.value = false; if (navigator.tab == Tab.Map) { delay(1200); mapped.value = true } }
                        Scene(Modifier.drawWithContent { if (!mapped.value) drawContent() }, scroll = { scrolls.getValue(navigator.tab).value.toFloat() })
                        TabHost(navigator.tab) { tab ->
                            val scroll = scrolls.getValue(tab)
                            val openDay = { epoch: Long -> navigator.push(Overlay.DayDetail(epoch)) }
                            when (tab) {
                                Tab.Today -> TodayScreen(
                                    state = state, formatter = formatter, nowEpoch = nowEpoch, scrollState = scroll,
                                    update = update.takeIf { it.pending != null && it.pending?.version != state.settings.skippedVersion },
                                    installedVersion = container.updater.installedVersion,
                                    onInstallUpdate = { viewModel.installUpdate() },
                                    onSkipUpdate = { viewModel.skipUpdate() },
                                    onOpenPlaces = { navigator.push(Overlay.Places) },
                                    onOpenSettings = { navigator.push(Overlay.Settings) },
                                    onOpenDay = openDay,
                                    onOpenMap = { navigator.select(Tab.Map) },
                                    onRefresh = viewModel::refresh,
                                    onRequestLocation = askLocation,
                                    onSwipePlace = viewModel::stepPlace,
                                )
                                Tab.Days -> DaysScreen(state, formatter, nowEpoch, scroll, openDay, viewModel::refresh)
                                Tab.Models -> LabScreen(state, formatter, nowEpoch, scroll)
                                Tab.Map -> MapScreen(state, formatter, container.http, container.radarProvider, nowEpoch)
                            }
                        }
                        NavBar(
                            Tab.entries.map { NavItem(it.label(state.copy), it.glyph) }, navigator.tab.ordinal,
                            { navigator.select(Tab.entries[it]) }, Modifier.align(Alignment.BottomCenter),
                        )
                    }
                    OverlayHost(navigator.current, onCovered = { covered.value = it }) { overlay ->
                        Box(
                            Modifier.fillMaxSize()
                                // Taps on empty paper must not reach the tab beneath.
                                .pointerInput(Unit) { detectTapGestures { } },
                        ) {
                            Scene()
                            val close: () -> Unit = { navigator.pop() }
                            when (overlay) {
                                is Overlay.DayDetail -> DayDetailScreen(state.bundle, overlay.dayEpoch, formatter, state.copy, nowEpoch, close)
                                Overlay.Places -> PlacesScreen(
                                    state = state, formatter = formatter, onClose = close, onSearch = viewModel::search,
                                    onSelect = { viewModel.selectPlace(it); navigator.pop() },
                                    onAdd = { viewModel.addPlace(it); navigator.pop() },
                                    onRemove = viewModel::removePlace, onMove = viewModel::movePlace, onRequestLocation = askLocation,
                                )
                                Overlay.Settings -> SettingsScreen(
                                    state, update, container.updater.installedVersion,
                                    remember(viewModel) {
                                        SettingsActions(
                                            style = { at, style -> switch(at) { viewModel.setStyle(style) } },
                                            theme = { viewModel.setTheme(it) }, temperature = { viewModel.setTemperatureUnit(it) },
                                            speed = { viewModel.setSpeedUnit(it) }, precipitation = { viewModel.setPrecipUnit(it) },
                                            pressure = { viewModel.setPressureUnit(it) }, language = { viewModel.setLanguage(it) },
                                            reduceMotion = { viewModel.setReduceMotion(it) },
                                            rainNotifications = { viewModel.setRainNotifications(it) },
                                            severeNotifications = { viewModel.setSevereNotifications(it) },
                                            chartAxes = { viewModel.setChartAxes(it) }, developerMode = { viewModel.setDeveloperMode(it) },
                                            autoUpdate = { viewModel.setAutoUpdate(it) }, checkUpdate = { viewModel.checkForUpdate() },
                                            installUpdate = { viewModel.installUpdate() }, openDebug = { navigator.push(Overlay.Debug) },
                                        )
                                    },
                                    close,
                                )
                                Overlay.Debug -> DebugScreen(
                                    state = state, formatter = formatter, nowEpoch = nowEpoch, onClose = close,
                                    onMockState = viewModel::setMockState, onClearCache = viewModel::clearCache,
                                    onRefresh = viewModel::refresh, cacheSize = { container.repository.cacheSizeBytes() },
                                )
                            }
                        }
                    }
                    if (Sereno.style == DesignStyle.Phosphor) PhosphorGlass(Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** Dark or light system icons, by what is actually behind them rather than by the system theme. */
@Composable
private fun BarIcons(navigator: Navigator) {
    val a = Sereno.atmosphere
    val view = LocalView.current
    val onSheet by LocalBarInk.current
    val dark = if (onSheet || navigator.tab == Tab.Map && navigator.current == null) a.panelDark else a.dark
    val navDark = when (a.style) {
        DesignStyle.Poster -> !a.dark
        else -> a.panelDark
    }
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !navDark
        }
    }
}
