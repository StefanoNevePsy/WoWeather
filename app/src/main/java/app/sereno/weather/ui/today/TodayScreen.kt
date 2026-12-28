package app.sereno.weather.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.sereno.weather.data.ForecastResource
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Skeleton
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.domain.advice.Advisor
import app.sereno.weather.domain.astro.Astro
import app.sereno.weather.domain.model.BlendedHour
import app.sereno.weather.domain.model.Condition as Sky
import app.sereno.weather.domain.model.ForecastBundle
import app.sereno.weather.domain.model.Nowcast
import app.sereno.weather.domain.model.NowcastKind
import app.sereno.weather.domain.model.WeatherCodes
import app.sereno.weather.domain.radar.RadarOutlook
import app.sereno.weather.domain.story.Narrator
import app.sereno.weather.domain.synthesis.ConfidenceEngine
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.LocationPermissionState
import app.sereno.weather.ui.UpdatePanel
import app.sereno.weather.update.UpdateState
import app.sereno.weather.ui.chart.HourlyChart
import app.sereno.weather.ui.components.ActionButton
import app.sereno.weather.ui.components.AlertRow
import app.sereno.weather.ui.components.ConfidenceMeter
import app.sereno.weather.ui.components.DailyRow
import app.sereno.weather.ui.components.IconAction
import app.sereno.weather.ui.components.MessageState
import app.sereno.weather.ui.components.ScreenHeader
import app.sereno.weather.ui.components.SegmentedControl
import app.sereno.weather.ui.components.TextButton
import app.sereno.weather.ui.skin.Condition
import app.sereno.weather.ui.skin.Conditions
import app.sereno.weather.ui.skin.Face
import app.sereno.weather.ui.skin.Hero
import app.sereno.weather.ui.skin.HeroContent
import app.sereno.weather.ui.skin.Page
import app.sereno.weather.ui.skin.Print
import app.sereno.weather.ui.skin.PullToRefresh
import app.sereno.weather.ui.skin.Reading
import app.sereno.weather.ui.skin.Rule
import app.sereno.weather.ui.skin.Section
import app.sereno.weather.ui.skin.Typed
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The first screen, in the order questions occur to people: what is it like, is
 * it about to rain, how should I plan, how will the day go, can I trust this —
 * and only then the instruments.
 */
@Composable
fun TodayScreen(
    state: AppState,
    formatter: Formatter,
    nowEpoch: Long,
    scrollState: ScrollState,
    onOpenPlaces: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDay: (Long) -> Unit,
    onOpenMap: () -> Unit,
    onRefresh: () -> Unit,
    onRequestLocation: () -> Unit,
    onSwipePlace: (Int) -> Unit,
    update: UpdateState? = null,
    installedVersion: String = "",
    onInstallUpdate: () -> Unit = {},
    onSkipUpdate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val copy = state.copy
    val bundle = state.bundle
    val place = state.selectedPlace

    val header: @Composable () -> Unit = {
        ScreenHeader(
            title = place?.name ?: "Sereno",
            subtitle = place?.subtitle,
            onTitleClick = onOpenPlaces,
            leading = if (place?.isCurrentLocation == true) { { SGlyph(Glyph.Locate, size = 18.dp, emphasis = 0.9f) } } else null,
            actions = { IconAction(Glyph.Gear, copy.settings, onOpenSettings) },
        )
    }

    PullToRefresh(state.refreshing, onRefresh, modifier) {
        when {
            bundle != null -> Page(
                scrollState, header = header,
                hero = {
                    Column(Modifier.swipes(state.allPlaces.size, onSwipePlace)) {
                        if (state.allPlaces.size > 1) PlaceDots(state)
                        Hero(remember(bundle, nowEpoch / 300, formatter, state.nowcast) { heroContent(bundle, state.nowcast, formatter, copy, nowEpoch) })
                    }
                },
            ) {
                if (update != null) Section(copy.updates, print = Print.Inverted) { UpdatePanel(update, installedVersion, copy, {}, onInstallUpdate, onSkipUpdate) }
                TodayContent(state, bundle, formatter, copy, nowEpoch, onOpenDay, onOpenMap, onRefresh)
            }

            place == null && state.locationState != LocationPermissionState.Unknown -> Page(scrollState, header = header) {
                Section(null) {
                    if (state.locationState == LocationPermissionState.Locating) MessageState(copy.locating, " ", glyph = Glyph.Locate)
                    else MessageState(copy.welcomeTitle, copy.welcomeBody, glyph = Glyph.Pin, actionLabel = copy.useCurrentLocation, onAction = onRequestLocation)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ActionButton(copy.searchInstead, onOpenPlaces, glyph = Glyph.Search, primary = false)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            state.forecast is ForecastResource.Failed -> Page(scrollState, header = header) {
                Section(null) { MessageState(copy.errorTitle, copy.errorBody, glyph = Glyph.Offline, actionLabel = copy.retry, onAction = onRefresh) }
            }

            else -> Page(scrollState, header = header) { Loading(copy) }
        }
    }
}

/** Swiping the headline moves between saved places. The charts below keep their own drags. */
private fun Modifier.swipes(count: Int, onSwipe: (Int) -> Unit): Modifier = if (count < 2) this else pointerInput(count) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = { if (abs(total) > size.width * 0.18f) onSwipe(if (total < 0) 1 else -1) },
    ) { change, by -> change.consume(); total += by }
}

@Composable
private fun PlaceDots(state: AppState) {
    val a = Sereno.atmosphere
    val current = state.allPlaces.indexOfFirst { it.id == state.selectedPlace?.id }
    Canvas(Modifier.padding(start = 22.dp, top = 6.dp).height(8.dp).width((state.allPlaces.size * 13).dp).clearAndSetSemantics { }) {
        state.allPlaces.indices.forEach { i ->
            val at = Offset((i * 13 + 4) * density, size.height / 2)
            if (a.style.blocky) drawRect(a.ink, at - Offset(3f * density, 3f * density), Size(6f * density, 6f * density), alpha = if (i == current) 1f else 0.35f)
            else drawCircle(a.ink, 3f * density, at, alpha = if (i == current) 1f else 0.38f)
        }
    }
}

@Composable
private fun Loading(copy: Copy) {
    if (Sereno.style == DesignStyle.Phosphor) Section(copy.loading) {
        Typed(
            listOf(
                // What is being asked for, never a claim about what has answered.
                "SERENO/2", "ICON-2I   2.2 KM ...", "ECMWF     9 KM .....", "ENSEMBLE  x51 ......", "RADAR DPC 1 KM .....",
            ).joinToString("\n"),
            Sereno.type.body, charactersPerSecond = 70,
        )
    } else Section(copy.loading) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherGlyph(2, true, size = 74.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Skeleton(Modifier.fillMaxWidth(0.8f).height(26.dp)); Skeleton(Modifier.fillMaxWidth(0.5f).height(16.dp))
            }
        }
        Spacer(Modifier.height(22.dp))
        Skeleton(Modifier.fillMaxWidth().height(170.dp))
        Spacer(Modifier.height(16.dp))
        repeat(3) { Skeleton(Modifier.fillMaxWidth().height(34.dp)); Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun TodayContent(
    state: AppState, bundle: ForecastBundle, formatter: Formatter, copy: Copy, nowEpoch: Long,
    onOpenDay: (Long) -> Unit, onOpenMap: () -> Unit, onRefresh: () -> Unit,
) {
    if (state.forecast is ForecastResource.Failed) Section(null, print = Print.Accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SGlyph(Glyph.Offline, size = 24.dp, emphasis = 1f)
            Spacer(Modifier.width(14.dp))
            SText("${copy.errorTitle}. ${copy.updatedAt} ${formatter.relativeAge(bundle.ageMinutes(nowEpoch))}.", Modifier.weight(1f), style = Sereno.type.body)
            TextButton(copy.retry, onRefresh)
        }
    }
    val alerts = bundle.alerts.filter { it.endEpoch > nowEpoch && it.startEpoch < nowEpoch + 48 * 3600 }
    if (alerts.isNotEmpty()) Section(copy.alertsTitle, print = Print.Accent) {
        alerts.take(3).forEachIndexed { i, alert -> if (i > 0) { Gap(12); Rule(); Gap(12) }; AlertRow(alert, copy, formatter) }
    }
    HourlySection(bundle, formatter, copy, nowEpoch)
    state.radarOutlook?.let { RadarSection(it, formatter, copy, nowEpoch, onOpenMap) }
    PlanSection(bundle, formatter, copy, nowEpoch)
    ConfidenceSection(bundle, copy, nowEpoch)
    DaysSection(bundle, formatter, copy, nowEpoch, onOpenDay)
    Section(copy.conditions) { Conditions(conditions(bundle, formatter, copy, nowEpoch)) }
    SkySection(bundle, formatter, copy, nowEpoch)
    Section(null) {
        SText(copy.modelsUsed(bundle.availableModels.size) + ": " + bundle.availableModels.joinToString(", ") { it.displayName }, style = Sereno.type.caption, emphasis = 0.55f)
        Gap(5)
        SText(
            "${copy.updatedAt} ${formatter.relativeAge(bundle.ageMinutes(nowEpoch))}. Open-Meteo, ItaliaMeteo ARPAE, ECMWF, DWD, MeteoSwiss, Météo-France, Met Office, NOAA, CAMS, Radar-DPC (CC BY-SA), MeteoAlarm.",
            style = Sereno.type.caption, emphasis = 0.55f,
        )
    }
}

@Composable private fun Gap(dp: Int) = Spacer(Modifier.height(dp.dp))

private fun heroContent(b: ForecastBundle, nowcast: Nowcast?, f: Formatter, copy: Copy, now: Long): HeroContent {
    val hour = b.hours.lastOrNull { it.epochSeconds <= now } ?: b.hours.firstOrNull()
    val fresh = b.current?.takeIf { now - it.epochSeconds < 5400 }
    val celsius = fresh?.temperature ?: hour?.temperature
    val code = fresh?.weatherCode ?: hour?.weatherCode
    val sky = WeatherCodes.condition(code)
    val today = b.today(now)
    val delta = b.yesterday?.temperatureNow?.let { y -> celsius?.let { (it - y) * f.settings.temperatureUnit.deltaPerCelsius } }?.roundToInt()
    val soon = b.hours.filter { it.epochSeconds in now - 3600..now + 6 * 3600 }
    return HeroContent(
        temperature = f.temperature(celsius), celsius = celsius, minCelsius = today?.temperatureMin, maxCelsius = today?.temperatureMax,
        condition = copy.conditionName(sky, WeatherCodes.intensity(code)), code = code, isDay = fresh?.isDay ?: hour?.isDay ?: true,
        high = f.temperature(today?.temperatureMax), low = f.temperature(today?.temperatureMin),
        feels = f.temperature(fresh?.apparentTemperature ?: hour?.apparentTemperature),
        versusYesterday = delta?.let(copy::versusYesterday),
        nowcast = nowcast?.let { nowcastText(it, copy) }, wet = nowcast != null && nowcast.kind != NowcastKind.Dry,
        narrative = Narrator.dayNarrative(b.hours.filter { it.epochSeconds in now - 1800..now + 20 * 3600 }, b.utcOffsetSeconds, copy),
        highLabel = copy.high, lowLabel = copy.low, feelsLabel = copy.feelsLike,
        toUnit = { f.settings.temperatureUnit.fromCelsius(it.toDouble()).toFloat() },
        rain = soon.any { (it.precipitation ?: 0.0) >= 0.3 }, storm = soon.any { WeatherCodes.condition(it.weatherCode).isThunder },
        wind = soon.any { (it.windGust ?: 0.0) >= 50 }, ice = soon.any { (it.temperature ?: 99.0) <= 0.5 || WeatherCodes.condition(it.weatherCode) in ICY },
        lamps = listOf(if (soon.any { it.isWet && WeatherCodes.condition(it.weatherCode).isFrozen }) copy.t("NEVE", "SNOW") else copy.t("PIOGGIA", "RAIN"), copy.t("TEMPORALE", "STORM"), copy.t("VENTO", "WIND"), copy.t("GELO", "ICE")),
    )
}

private val ICY = setOf(Sky.FreezingRain, Sky.FreezingDrizzle, Sky.RimeFog)

fun nowcastText(n: Nowcast, copy: Copy): String? = when (n.kind) {
    NowcastKind.Dry -> copy.noRainFor(n.horizonHours)
    NowcastKind.StartingSoon -> copy.rainStartingIn(n.startMinutesLow ?: 0, n.startMinutesHigh ?: 0, n.isSnow)
    NowcastKind.Stopping -> copy.rainStoppingIn(n.endMinutesLow ?: 0, n.endMinutesHigh ?: 0)
    NowcastKind.Ongoing -> if (n.isSnow) copy.snowingNow else copy.rainingNow
    NowcastKind.Intermittent -> copy.intermittentFor(n.horizonHours)
    NowcastKind.Unknown -> null
}

@Composable
private fun HourlySection(b: ForecastBundle, f: Formatter, copy: Copy, now: Long) {
    var span by remember { mutableStateOf(24) }
    var selected by remember(b, span) { mutableStateOf<Int?>(null) }
    val hours = remember(b, now / 3600, span) { b.hours.filter { it.epochSeconds > now - 3600 }.take(span) }
    Section(copy.nextHours) {
        val shown = hours.getOrNull(selected ?: 0) ?: return@Section
        // A fixed-height read-out: nothing below moves while a finger scrubs.
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            WeatherGlyph(shown.weatherCode, shown.isDay, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                SText(if (selected == null) copy.now else "${f.weekdayShort(shown.epochSeconds)} ${f.time(shown.epochSeconds)}", style = Sereno.type.caption, emphasis = 0.6f)
                SText(copy.conditionName(WeatherCodes.condition(shown.weatherCode), WeatherCodes.intensity(shown.weatherCode)), style = Sereno.type.bodyStrong, maxLines = 2)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                SText(f.temperature(shown.temperature), style = Sereno.type.dataLarge)
                SText(
                    if (shown.isWet) "${f.precipitation(shown.precipitation)} · ${f.percent(shown.precipitationProbability)}" else "${f.windDirection(shown.windDirection)} ${f.speed(shown.windSpeed)}",
                    style = Sereno.type.caption, emphasis = 0.6f, maxLines = 1,
                )
            }
        }
        Gap(12)
        HourlyChart(hours, now, f, selected, { selected = it }, description = chartDescription(hours, f, copy))
        Gap(14)
        SegmentedControl(listOf(24, 48), span, { "$it ${copy.t("ore", "hours")}" }, { span = it }, height = 38.dp)
    }
}

private fun chartDescription(hours: List<BlendedHour>, f: Formatter, copy: Copy): String {
    val hi = hours.maxByOrNull { it.temperature ?: -99.0 } ?: return copy.nextHours
    val lo = hours.minBy { it.temperature ?: 99.0 }
    val rain = hours.sumOf { it.precipitation ?: 0.0 }
    return copy.t(
        "Grafico orario. Massima ${f.temperature(hi.temperature)} alle ${f.time(hi.epochSeconds)}, minima ${f.temperature(lo.temperature)} alle ${f.time(lo.epochSeconds)}, pioggia ${f.precipitation(rain)}.",
        "Hourly chart. High ${f.temperature(hi.temperature)} at ${f.time(hi.epochSeconds)}, low ${f.temperature(lo.temperature)} at ${f.time(lo.epochSeconds)}, rain ${f.precipitation(rain)}.",
    )
}

/** What the national radar sees around this place, and where it is heading. */
@Composable
private fun RadarSection(r: RadarOutlook, f: Formatter, copy: Copy, now: Long, onOpenMap: () -> Unit) {
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    Section(copy.radarTitle) {
        // Read in here: the panel's ink is not the scene's.
        val a = Sereno.atmosphere
        val data = Sereno.data
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(104.dp).clearAndSetSemantics { }) {
                val c = center
                val full = size.minDimension / 2 - 2f * density
                listOf(1f, 0.66f, 0.33f).forEach { drawCircle(a.ink, full * it, c, style = Stroke(1.2f * density), alpha = 0.28f) }
                drawLine(a.ink, c - Offset(full, 0f), c + Offset(full, 0f), density, alpha = 0.2f)
                drawLine(a.ink, c - Offset(0f, full), c + Offset(0f, full), density, alpha = 0.2f)
                val sweep = if (moving) time.value * 62f % 360f else 40f
                for (i in 0 until 26) {
                    val ang = Math.toRadians((sweep - i * 2.4f).toDouble())
                    drawLine(data.precip, c, c + Offset(sin(ang).toFloat() * full, -cos(ang).toFloat() * full), 2.4f * density, alpha = 0.3f * (1f - i / 26f))
                }
                val km = r.nearestKm
                val bearing = r.nearestBearing
                if (km != null && bearing != null) {
                    val ang = Math.toRadians(bearing)
                    val d = (km / 120.0).toFloat().coerceIn(0f, 0.92f) * full
                    val at = c + Offset(sin(ang).toFloat() * d, -cos(ang).toFloat() * d)
                    // The echo brightens as the beam passes over it, then decays.
                    val since = (((sweep - bearing) % 360 + 360) % 360 / 360).toFloat()
                    drawCircle(data.precip, 9f * density, at, alpha = 0.35f)
                    drawCircle(data.precip, 5.5f * density, at, alpha = 1f - 0.65f * since)
                    r.headingDegrees?.let {
                        val h = Math.toRadians(it)
                        drawLine(data.precip, at, at + Offset(sin(h).toFloat(), -cos(h).toFloat()) * (17f * density), 2.4f * density)
                    }
                }
                drawCircle(a.panelAccent, 4f * density, c)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                val km = r.nearestKm
                SText(
                    when {
                        r.rainingNow -> copy.radarOver
                        km == null -> copy.radarClear
                        else -> copy.radarDistance(km.roundToInt().coerceAtLeast(1), copy.compass(r.nearestBearing ?: 0.0))
                    },
                    style = Sereno.type.body,
                )
                val heading = r.headingDegrees
                val speed = r.speedKmh
                if (km != null && heading != null && speed != null && r.coherence > 0.35f) {
                    Gap(4); SText(copy.radarMotion((speed / 5).roundToInt() * 5, copy.compass(heading)), style = Sereno.type.body)
                }
                Gap(4)
                SText("Radar-DPC, ${f.time(r.observedEpoch)}", style = Sereno.type.caption, emphasis = 0.55f)
                TextButton(copy.openMap, onOpenMap)
            }
        }
    }
}

@Composable
private fun PlanSection(b: ForecastBundle, f: Formatter, copy: Copy, now: Long) {
    val advice = remember(b, now / 1800) { Advisor.advise(b.hours, now, b.utcOffsetSeconds) }
    Section(copy.planTitle, print = Print.Inverted) {
        val rows = buildList {
            add(Glyph.Walk to if (advice.bestFrom != null && advice.bestTo != null) {
                val day = if (f.isToday(advice.bestFrom, now)) "" else copy.t("Domani: ", "Tomorrow: ")
                day + copy.bestTime(f.time(advice.bestFrom), f.time(advice.bestTo)).let { if (day.isEmpty()) it else it.replaceFirstChar(Char::lowercase) }
            } else copy.noBestTime)
            add(Glyph.Umbrella to (advice.wetFrom?.let { copy.umbrellaFrom(f.time(it)) } ?: copy.noUmbrella))
            advice.layer?.let { add(Glyph.Shirt to copy.wear(it, f.temperature(advice.coldestFeel))) }
            if (advice.strongSun) add(Glyph.Sun to copy.sunscreen)
        }
        rows.forEachIndexed { i, (glyph, text) ->
            if (i > 0) { Gap(12); Rule(); Gap(12) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SGlyph(glyph, size = 25.dp, tint = Sereno.atmosphere.accent, emphasis = 1f)
                Spacer(Modifier.width(16.dp))
                SText(text, style = Sereno.type.body)
            }
        }
    }
}

@Composable
private fun ConfidenceSection(b: ForecastBundle, copy: Copy, now: Long) {
    val confidence = remember(b, now / 3600) {
        ConfidenceEngine.aggregate(b.hours.filter { it.epochSeconds in now - 3600..now + 24 * 3600 }.map { it.confidence })
    }
    val why = remember(b, copy) { Narrator.confidenceExplanation(b, copy) }
    val wet = b.ensemble.firstOrNull { it.epochSeconds > now }?.let {
        copy.t("Domani: ", "Tomorrow: ") + copy.ensembleWet(it.wetMembers, it.members).replaceFirstChar(Char::lowercase)
    }
    Section(copy.forecastConfidence) { ConfidenceMeter(confidence, copy, why, wet) }
}

@Composable
private fun DaysSection(b: ForecastBundle, f: Formatter, copy: Copy, now: Long, onOpenDay: (Long) -> Unit) {
    val days = remember(b, now / 3600) { b.daysFrom(now).take(7) }
    if (days.isEmpty()) return
    val lo = days.mapNotNull { it.temperatureMin }.minOrNull() ?: 0.0
    val hi = days.mapNotNull { it.temperatureMax }.maxOrNull() ?: 1.0
    Section(copy.nextDays) {
        days.forEachIndexed { i, day ->
            if (i > 0) Rule()
            DailyRow(day, f.dayLabel(day.epochSeconds, now), f, copy, lo, hi, onClick = { onOpenDay(day.epochSeconds) })
        }
    }
}

@Composable
private fun conditions(b: ForecastBundle, f: Formatter, copy: Copy, now: Long): List<Condition> {
    val data = Sereno.data
    val c = b.current?.takeIf { now - it.epochSeconds < 5400 }
    val h = b.hours.lastOrNull { it.epochSeconds <= now } ?: b.hours.firstOrNull()

    fun split(text: String) = text.substringBefore(' ') to text.substringAfter(' ', "")
    return buildList {
        val wind = c?.windSpeed ?: h?.windSpeed
        val gust = c?.windGust ?: h?.windGust
        val from = c?.windDirection ?: h?.windDirection
        val (w, wu) = split(f.speed(wind))
        add(Condition(Reading.Wind, copy.wind, w, wu, "${f.windDirection(from)}, ${copy.gusts.lowercase()} ${f.speed(gust, false)}", wind, ((wind ?: 0.0) / 60).toFloat().coerceIn(0f, 1f), from))
        val humidity = c?.humidity ?: h?.humidity
        add(Condition(Reading.Humidity, copy.humidity, f.percent(humidity).removeSuffix("%"), "%", null, humidity, ((humidity ?: 0.0) / 100).toFloat(), face = Face(0f, 100f, 25f, 5, caption = "RH", unit = "%")))
        val uv = h?.uvIndex
        add(Condition(Reading.Uv, copy.uvIndex, f.uv(uv), "", f.uvDescription(uv), uv, ((uv ?: 0.0) / 11).toFloat().coerceIn(0f, 1f), face = Face(0f, 12f, 3f, 3, caption = "UV", zones = listOf(Triple(0f, 3f, data.positive), Triple(3f, 6f, data.caution), Triple(6f, 8f, data.warning), Triple(8f, 12f, data.severe)))))
        val hpa = c?.pressure ?: h?.pressure
        val later = b.hours.firstOrNull { it.epochSeconds >= now + 3 * 3600 }?.pressure
        val trend = if (hpa == null || later == null) null else when {
            later - hpa > 1.2 -> copy.t("In aumento", "Rising"); later - hpa < -1.2 -> copy.t("In calo", "Falling"); else -> copy.t("Stabile", "Steady")
        }
        val (pv, pu) = split(f.pressure(hpa))
        add(Condition(Reading.Pressure, copy.pressure, pv, pu, trend, hpa, (((hpa ?: 1013.0) - 975) / 70).toFloat().coerceIn(0f, 1f), face = Face(970f, 1050f, 20f, 4, caption = "Baro", unit = "hPa")))
        val m = h?.visibility
        val (vv, vu) = split(f.visibility(m))
        add(Condition(Reading.Visibility, copy.visibility, vv, vu, null, m?.div(1000), ((m ?: 0.0) / 24_000).toFloat().coerceIn(0f, 1f), face = Face(0f, 40f, 10f, 5, caption = "Vis", unit = "km")))
        val dew = h?.dewPoint
        add(Condition(Reading.Dew, copy.dewPoint, f.temperature(dew), "", dew?.let { if (it >= 20) copy.t("Afoso", "Muggy") else if (it >= 15) copy.t("Umido", "Humid") else copy.t("Aria secca", "Dry air") }, dew, face = Face(-20f, 30f, 10f, 5, caption = "Dew", unit = "°C")))
        b.airQuality?.let { air ->
            air.europeanAqi?.let { aqi ->
                val colour = if (aqi <= 40) data.positive else if (aqi <= 60) data.caution else if (aqi <= 80) data.warning else data.severe
                add(Condition(Reading.Air, copy.airQuality, "$aqi", "", f.airQualityDescription(aqi), aqi.toDouble(), (aqi / 120f).coerceIn(0f, 1f), colour = colour, face = Face(0f, 120f, 40f, 4, caption = "AQI", zones = listOf(Triple(0f, 40f, data.positive), Triple(40f, 60f, data.caution), Triple(60f, 80f, data.warning), Triple(80f, 120f, data.severe)))))
            }
            pollen(air)?.let { (kind, level) ->
                add(Condition(Reading.Pollen, copy.pollen, copy.level(level), "", if (level > 0) copy.pollenKind(kind) else null, level.toDouble(), level / 3f, colour = if (level >= 3) data.warning else data.uv, face = Face(0f, 3f, 1f, 2, caption = "Pollen")))
            }
        }
    }
}

/** The worst pollen right now, on a 0–3 scale. Thresholds differ per plant: olive and grass are not equally potent. */
private fun pollen(air: app.sereno.weather.domain.model.AirQuality): Pair<Int, Int>? {
    val readings = listOf(air.pollenAlder, air.pollenBirch, air.pollenGrass, air.pollenMugwort, air.pollenOlive, air.pollenRagweed)
    if (readings.all { it == null }) return null
    val steps = listOf(10.0 to 70.0, 10.0 to 70.0, 5.0 to 25.0, 5.0 to 25.0, 10.0 to 100.0, 5.0 to 20.0)
    return readings.mapIndexed { i, v ->
        val (mid, high) = steps[i]
        i to when { v == null || v < 1 -> 0; v < mid -> 1; v < high -> 2; else -> 3 }
    }.maxBy { it.second }
}

/** The sun's path today with the sun on it, and tonight's moon. */
@Composable
private fun SkySection(b: ForecastBundle, f: Formatter, copy: Copy, now: Long) {
    val day = b.today(now) ?: return
    val rise = day.sunriseEpoch ?: return
    val set = day.sunsetEpoch ?: return
    val moon = remember(now / 3600) { Astro.moon(now) }
    val reveal = LocalReveal
    Section(copy.skyTitle) {
        val a = Sereno.atmosphere
        val seen = reveal.current
        val time = LocalAmbient.current
        val moving = Sereno.motion.ambientEnabled
        Canvas(Modifier.fillMaxWidth().height(122.dp).clearAndSetSemantics { }) {
            val base = size.height - 14f * density
            val l = 18f * density
            val w = size.width - 2 * l
            fun at(p: Float) = Offset(l + w * p, base - sin(p * Math.PI.toFloat()) * (base - 20f * density))
            val arc = Path().apply { for (i in 0..60) { val o = at(i / 60f); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            drawPath(arc, a.ink, alpha = 0.3f, style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * density, 6f * density)), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawLine(a.ink, Offset(0f, base), Offset(size.width, base), 1.4f * density, alpha = 0.35f)
            val p = ((now - rise).toFloat() / (set - rise)).coerceIn(0f, 1f) * seen.value.coerceIn(0f, 1f)
            val gone = Path().apply { var i = 0f; while (i <= p) { val o = at(i); if (i == 0f) moveTo(o.x, o.y) else lineTo(o.x, o.y); i += 0.01f } }
            drawPath(gone, a.panelAccent, style = Stroke(4f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            if (now in rise..set) {
                val s = at(p)
                val beat = if (moving) 0.5f + 0.5f * sin(time.value * 1.5f) else 0.5f
                drawCircle(a.panelAccent, (13f + 4f * beat) * density, s, alpha = 0.22f)
                drawCircle(a.panelAccent, 9f * density, s)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { SText(copy.sunrise, style = Sereno.type.caption, emphasis = 0.6f); SText(f.time(rise), style = Sereno.type.data) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { SText(copy.daylight((set - rise) / 3600, (set - rise) % 3600 / 60), style = Sereno.type.caption, emphasis = 0.6f) }
            Column(horizontalAlignment = Alignment.End) { SText(copy.sunset, style = Sereno.type.caption, emphasis = 0.6f); SText(f.time(set), style = Sereno.type.data) }
        }
        Gap(16); Rule(); Gap(16)
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonDisc(moon.phase.toFloat(), Modifier.size(52.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                SText(copy.moonPhase(moon.octant), style = Sereno.type.bodyStrong)
                SText("${(moon.illumination * 100).roundToInt()}%. ${copy.nextFull(f.dayMonth(moon.nextFullEpoch))}", style = Sereno.type.caption, emphasis = 0.6f)
            }
        }
    }
}

@Composable
private fun MoonDisc(phase: Float, modifier: Modifier) {
    val a = Sereno.atmosphere
    Canvas(modifier) {
        val r = size.minDimension / 2 - 2f * density
        val c = center
        val disc = Path().apply { addOval(Rect(c, r)) }
        val waxing = phase < 0.5f
        val lit = (1 - cos(phase * 2 * Math.PI)) / 2
        val half = Path().apply { addRect(if (waxing) Rect(c.x, c.y - r, c.x + r, c.y + r) else Rect(c.x - r, c.y - r, c.x, c.y + r)) }
        val k = abs(cos(phase * 2 * Math.PI)).toFloat() * r
        val bulge = Path().apply { addOval(Rect(c.x - k, c.y - r, c.x + k, c.y + r)) }
        val shape = Path.combine(if (lit < 0.5) PathOperation.Difference else PathOperation.Union, Path.combine(PathOperation.Intersect, disc, half), bulge)
        drawPath(disc, a.ink, alpha = 0.16f)
        drawPath(shape, if (a.style == DesignStyle.Poster || a.style == DesignStyle.Phosphor) a.ink else if (a.dark) Color(0xFFF3EFDD) else Color(0xFFD9A93C))
        drawPath(disc, a.ink, alpha = 0.45f, style = Stroke(1.2f * density))
    }
}
