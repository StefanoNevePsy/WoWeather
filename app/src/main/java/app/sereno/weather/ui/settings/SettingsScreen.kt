package app.sereno.weather.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Pressable
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.SerenoTheme
import app.sereno.weather.design.ThemeMode
import app.sereno.weather.design.Touch
import app.sereno.weather.design.scene.Scene
import app.sereno.weather.domain.model.PrecipUnit
import app.sereno.weather.domain.model.PressureUnit
import app.sereno.weather.domain.model.SpeedUnit
import app.sereno.weather.domain.model.TemperatureUnit
import app.sereno.weather.i18n.Copy
import app.sereno.weather.i18n.Lang
import app.sereno.weather.notify.Notifier
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.UpdatePanel
import app.sereno.weather.ui.components.ActionButton
import app.sereno.weather.ui.components.IconAction
import app.sereno.weather.ui.components.ScreenHeader
import app.sereno.weather.ui.components.SegmentedControl
import app.sereno.weather.ui.components.ToggleRow
import app.sereno.weather.ui.skin.Page
import app.sereno.weather.ui.skin.Rule
import app.sereno.weather.ui.skin.Section
import app.sereno.weather.update.UpdateState

class SettingsActions(
    val style: (Offset, DesignStyle) -> Unit = { _, _ -> },
    val theme: (ThemeMode) -> Unit = {},
    val temperature: (TemperatureUnit) -> Unit = {},
    val speed: (SpeedUnit) -> Unit = {},
    val precipitation: (PrecipUnit) -> Unit = {},
    val pressure: (PressureUnit) -> Unit = {},
    val language: (Lang?) -> Unit = {},
    val reduceMotion: (Boolean?) -> Unit = {},
    val rainNotifications: (Boolean) -> Unit = {},
    val severeNotifications: (Boolean) -> Unit = {},
    val chartAxes: (Boolean) -> Unit = {},
    val developerMode: (Boolean) -> Unit = {},
    val autoUpdate: (Boolean) -> Unit = {},
    val checkUpdate: () -> Unit = {},
    val installUpdate: () -> Unit = {},
    val openDebug: () -> Unit = {},
)

/** Settings, with the one people come here for at the top. */
@Composable
fun SettingsScreen(
    state: AppState,
    update: UpdateState,
    installedVersion: String,
    actions: SettingsActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = state.copy
    val settings = state.settings
    var taps by remember { mutableIntStateOf(0) }

    Page(rememberScrollState(), modifier, header = { ScreenHeader(copy.settings, actions = { IconAction(Glyph.Close, copy.close, onClose) }) }) {
        Section(copy.designTitle) {
            StylePicker(settings.style, state.mood, settings.themeMode, copy, actions.style)
            Spacer(Modifier.height(20.dp))
            Labelled(copy.lightingTitle) {
                SegmentedControl(
                    ThemeMode.entries, settings.themeMode,
                    { when (it) { ThemeMode.System -> copy.themeSystem; ThemeMode.Light -> copy.themeLight; ThemeMode.Dark -> copy.themeDark } },
                    actions.theme,
                )
            }
            SText(copy.t("Di notte i colori restano scuri comunque.", "At night the colours stay dark regardless."), style = Sereno.type.caption, emphasis = 0.6f)
        }
        Section(copy.updates) {
            UpdatePanel(update, installedVersion, copy, actions.checkUpdate, actions.installUpdate)
            Spacer(Modifier.height(8.dp)); Rule()
            ToggleRow(copy.autoUpdate, settings.autoUpdate, actions.autoUpdate, detail = copy.autoUpdateDetail)
        }
        Notifications(state, actions)
        Section(copy.units) {
            Labelled(copy.temperature) { SegmentedControl(TemperatureUnit.entries, settings.temperatureUnit, { if (it == TemperatureUnit.Celsius) "°C" else "°F" }, actions.temperature) }
            Labelled(copy.wind) { SegmentedControl(SpeedUnit.entries, settings.speedUnit, { it.symbol }, actions.speed) }
            Labelled(copy.precipitation) { SegmentedControl(PrecipUnit.entries, settings.precipUnit, { it.symbol }, actions.precipitation) }
            Labelled(copy.pressure) { SegmentedControl(PressureUnit.entries, settings.pressureUnit, { it.symbol }, actions.pressure) }
        }
        Section(copy.t("Lettura", "Reading")) {
            Labelled(copy.language) {
                SegmentedControl(
                    listOf(null, Lang.It, Lang.En), settings.language,
                    { when (it) { null -> copy.themeSystem; Lang.It -> "Italiano"; Lang.En -> "English" } }, actions.language,
                )
            }
            ToggleRow(copy.chartAxes, settings.chartAxes, actions.chartAxes, detail = copy.chartAxesDetail)
            Rule()
            ToggleRow(
                copy.reduceMotion, settings.reduceMotion == true, { actions.reduceMotion(if (it) true else null) },
                detail = copy.t("Ferma cieli, icone e transizioni. Succede già da solo con il risparmio energetico.", "Stills skies, icons and transitions. Battery saver already does this."),
            )
        }
        Section(copy.privacy) { SText(copy.privacyBody, style = Sereno.type.body) }
        Section(copy.dataSources) { Sources(copy) }
        Section(null) {
            Pressable({ if (++taps >= 5 && !settings.developerMode) actions.developerMode(true) }, Modifier.fillMaxWidth(), pressScale = 1f) {
                Row(Modifier.fillMaxWidth().heightIn(min = Touch.min), verticalAlignment = Alignment.CenterVertically) {
                    SText("Sereno", Modifier.weight(1f), style = Sereno.type.bodyStrong)
                    SText(installedVersion, style = Sereno.type.data, emphasis = 0.6f)
                }
            }
            if (settings.developerMode) {
                Rule()
                Pressable(actions.openDebug, Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = Touch.min), verticalAlignment = Alignment.CenterVertically) {
                        SText(copy.developer, Modifier.weight(1f), style = Sereno.type.body)
                        SGlyph(Glyph.ChevronRight, size = 18.dp, emphasis = 0.6f)
                    }
                }
            }
        }
    }
}

/** Small live screens, of which only those in sight are running. Each one is the real scene in its real typeface, not a picture of it. */
@Composable
private fun StylePicker(current: DesignStyle, mood: Mood, mode: ThemeMode, copy: Copy, onPick: (Offset, DesignStyle) -> Unit) {
    val accent = Sereno.atmosphere.accent
    val reduced = Sereno.motion.reduceMotion
    val list = rememberLazyListState((current.ordinal - 1).coerceAtLeast(0))
    LazyRow(Modifier.fillMaxWidth(), list, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(DesignStyle.entries, key = { it.name }) { style ->
            val chosen = style == current
            var middle by remember { mutableStateOf(Offset.Zero) }
            Column(
                Modifier
                    .width(118.dp)
                    .onGloballyPositioned { middle = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }
                    .semantics { contentDescription = copy.styleName(style); selected = chosen }
                    .clickable { if (!chosen) onPick(middle, style) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(178.dp)
                        .border(if (chosen) 3.dp else 0.dp, if (chosen) accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(16.dp))
                        .padding(5.dp).clip(RoundedCornerShape(12.dp)).clearAndSetSemantics { },
                ) {
                    SerenoTheme(mood, mode, style, reduced) {
                        Scene(Modifier.fillMaxSize())
                        SText("21°", Modifier.align(if (style == DesignStyle.Neon) Alignment.BottomCenter else if (style == DesignStyle.Poster) Alignment.BottomStart else Alignment.TopStart).offset(if (style == DesignStyle.Neon) 0.dp else 9.dp, if (style == DesignStyle.Poster) 0.dp else 10.dp), style = Sereno.type.display.copy(fontSize = if (style == DesignStyle.Poster) 60.sp else 42.sp, lineHeight = 60.sp), maxLines = 1)
                    }
                }
                Spacer(Modifier.height(7.dp))
                SText(copy.styleName(style), style = Sereno.type.bodyStrong, color = if (chosen) accent else androidx.compose.ui.graphics.Color.Unspecified, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Notifications(state: AppState, actions: SettingsActions) {
    val copy = state.copy
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Notifier(context).allowed()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Notifier(context).allowed() }
    fun request() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    Section(copy.t("Notifiche", "Notifications")) {
        ToggleRow(
            copy.rainAlerts, state.settings.rainNotifications, { actions.rainNotifications(it); if (it && !allowed) request() },
            detail = copy.t("Avvisa quando sta per piovere.", "Tells you when rain is about to start."),
        )
        Rule()
        ToggleRow(
            copy.severeAlerts, state.settings.severeNotifications, { actions.severeNotifications(it); if (it && !allowed) request() },
            detail = copy.t("Temporali, vento forte, neve, gelo.", "Storms, strong wind, snow, ice."),
        )
        if (!allowed && (state.settings.rainNotifications || state.settings.severeNotifications)) {
            Rule(); Spacer(Modifier.height(12.dp))
            SText(copy.t("Android sta bloccando le notifiche di Sereno, quindi non ti arriverà nulla.", "Android is blocking Sereno's notifications, so none will reach you."), style = Sereno.type.body)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionButton(copy.t("Consenti", "Allow"), ::request, glyph = Glyph.Bell)
                ActionButton(copy.openSettings, {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                }, primary = false)
            }
        }
    }
}

@Composable
private fun Sources(copy: Copy) = listOf(
    "Open-Meteo (CC BY 4.0)" to copy.t("Previsioni dei modelli, qualità dell'aria, pollini, ricerca località.", "Model forecasts, air quality, pollen, place search."),
    "ItaliaMeteo ARPAE" to copy.t("ICON-2I, 2,2 km sull'Italia.", "ICON-2I, 2.2 km over Italy."),
    "MeteoSwiss, DWD, Météo-France" to copy.t("ICON-CH2, ICON-D2, ICON-EU e AROME.", "ICON-CH2, ICON-D2, ICON-EU and AROME."),
    "ECMWF, Met Office, NOAA" to copy.t("IFS a 9 km, AIFS, ensemble a 51 membri, UKMO, GFS.", "IFS at 9 km, AIFS, 51-member ensemble, UKMO, GFS."),
    "Radar-DPC (CC BY-SA 4.0)" to copy.t("Mosaico radar nazionale del Dipartimento della Protezione Civile. Colori e proiezione rielaborati.", "Italy's national radar mosaic by the Civil Protection Department. Colours and projection reworked."),
    "MeteoAlarm" to copy.t("Avvisi meteorologici dei servizi nazionali europei.", "Weather warnings from Europe's national services."),
    "RainViewer" to copy.t("Radar fuori dall'Italia.", "Radar outside Italy."),
    "EUMETSAT" to copy.t("Immagini e fulmini dal satellite Meteosat di terza generazione.", "Images and lightning from Meteosat Third Generation."),
    "Esri, OpenStreetMap" to copy.t("Mappa di base.", "Base map."),
    "Lucide (ISC), Google Fonts (OFL)" to copy.t("Icone e caratteri.", "Icons and typefaces."),
).forEachIndexed { i, (name, what) ->
    if (i > 0) Rule()
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        SText(name, style = Sereno.type.bodyStrong)
        SText(what, style = Sereno.type.caption, emphasis = 0.6f)
    }
}

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        SText(label, style = Sereno.type.caption, emphasis = 0.65f)
        Spacer(Modifier.height(6.dp))
        content()
    }
}
