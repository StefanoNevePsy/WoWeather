package app.sereno.weather.ui.daydetail

import app.sereno.weather.design.DesignStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.domain.model.EnsembleDay
import app.sereno.weather.domain.model.ForecastBundle
import app.sereno.weather.domain.model.WeatherCodes
import app.sereno.weather.domain.story.Narrator
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.chart.HourlyChart
import app.sereno.weather.ui.components.ConfidenceMeter
import app.sereno.weather.ui.components.IconAction
import app.sereno.weather.ui.components.MessageState
import app.sereno.weather.ui.components.ScreenHeader
import app.sereno.weather.ui.skin.Condition
import app.sereno.weather.ui.skin.Conditions
import app.sereno.weather.ui.skin.Face
import app.sereno.weather.ui.skin.Page
import app.sereno.weather.ui.skin.Reading
import app.sereno.weather.ui.skin.RollingNumber
import app.sereno.weather.ui.skin.Section
import app.sereno.weather.ui.skin.pageMargin
import kotlin.math.abs

/** One day, in full. */
@Composable
fun DayDetailScreen(
    bundle: ForecastBundle?,
    dayEpoch: Long,
    formatter: Formatter,
    copy: Copy,
    nowEpoch: Long,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val day = bundle?.days?.firstOrNull { it.epochSeconds == dayEpoch }
    val header: @Composable () -> Unit = {
        ScreenHeader(formatter.dayLabel(dayEpoch, nowEpoch), subtitle = formatter.dayMonth(dayEpoch), actions = { IconAction(Glyph.Close, copy.close, onClose) })
    }
    if (bundle == null || day == null) {
        Page(rememberScrollState(), modifier, header = header) { Section(null) { MessageState(copy.errorTitle, copy.errorBody, glyph = Glyph.Info) } }
        return
    }
    val hours = remember(bundle, dayEpoch) { bundle.hours.filter { it.epochSeconds in dayEpoch until dayEpoch + 86_400 } }
    val story = remember(hours) { Narrator.dayNarrative(hours, bundle.utcOffsetSeconds, copy) }
    Page(
        rememberScrollState(), modifier, header = header,
        hero = {
            // On a poster the numbers would sit on the pattern, so here the sheet stays blank.
            val blank = when (Sereno.style) {
                DesignStyle.Poster -> Modifier.background(Sereno.atmosphere.skyMid)
                // The sign behind shows the weather now, not that of the day on this page.
                DesignStyle.Neon -> Modifier.background(Sereno.atmosphere.skyTop)
                else -> Modifier
            }
            Row(blank.fillMaxWidth().padding(horizontal = pageMargin).padding(top = 14.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    RollingNumber(formatter.temperature(day.temperatureMax), Sereno.type.displaySmall)
                    SText("${copy.low} ${formatter.temperature(day.temperatureMin)}", style = Sereno.type.data)
                    Spacer(Modifier.height(6.dp))
                    SText(copy.conditionName(WeatherCodes.condition(day.weatherCode), WeatherCodes.intensity(day.weatherCode)), style = Sereno.type.headline)
                }
                WeatherGlyph(day.weatherCode, true, size = 116.dp)
            }
        },
    ) {
        if (hours.size >= 2) Section(copy.t("Ora per ora", "Hour by hour")) {
            var selected by remember(hours) { mutableStateOf<Int?>(null) }
            val hour = selected?.let(hours::getOrNull)
            SText(
                if (hour == null) story ?: " "
                else "${formatter.time(hour.epochSeconds)}  ${formatter.temperature(hour.temperature)}, ${copy.conditionName(WeatherCodes.condition(hour.weatherCode))}, ${formatter.precipitation(hour.precipitation)}",
                style = Sereno.type.body,
            )
            Spacer(Modifier.height(14.dp))
            HourlyChart(hours, nowEpoch, formatter, selected, { selected = it }, description = story.orEmpty())
        }
        bundle.ensemble.firstOrNull { abs(it.epochSeconds - dayEpoch) < 43_200 }?.let { Scenarios(it, formatter, copy) }
        Section(copy.t("Dettagli", "Details")) {
            val uv = day.uvIndexMax
            val data = Sereno.data
            fun split(text: String) = text.substringBefore(' ') to text.substringAfter(' ', "")
            val (wind, windUnit) = split(formatter.speed(day.windSpeedMax))
            val humidity = hours.mapNotNull { it.humidity }.takeIf { it.isNotEmpty() }?.average()
            Conditions(
                listOfNotNull(
                    Condition(Reading.Wind, copy.wind, wind, windUnit, "${formatter.windDirection(day.windDirectionDominant)}, ${copy.gusts.lowercase()} ${formatter.speed(day.windGustMax, false)}", day.windSpeedMax, ((day.windSpeedMax ?: 0.0) / 60).toFloat().coerceIn(0f, 1f), day.windDirectionDominant),
                    Condition(Reading.Humidity, copy.humidity, formatter.percent(humidity).removeSuffix("%"), "%", copy.t("Media", "Average"), humidity, ((humidity ?: 0.0) / 100).toFloat(), face = Face(0f, 100f, 25f, 5, caption = "RH", unit = "%")),
                    Condition(Reading.Uv, copy.uvIndex, formatter.uv(uv), "", formatter.uvDescription(uv), uv, ((uv ?: 0.0) / 11).toFloat().coerceIn(0f, 1f), face = Face(0f, 12f, 3f, 3, caption = "UV", zones = listOf(Triple(0f, 3f, data.positive), Triple(3f, 6f, data.caution), Triple(6f, 8f, data.warning), Triple(8f, 12f, data.severe)))),
                ),
            )
            Spacer(Modifier.height(16.dp))
            val snow = if ((day.snowfallSum ?: 0.0) > 0.1) ", ${copy.snow.lowercase()} ${formatter.precipitation(day.snowfallSum, withUnit = false)} cm" else ""
            SText("${copy.precipitation}: ${formatter.precipitation(day.precipitationSum)}, ${copy.probability.lowercase()} ${formatter.percent(day.precipitationProbabilityMax)}$snow", style = Sereno.type.body)
            if (day.sunriseEpoch != null && day.sunsetEpoch != null) {
                val light = day.sunsetEpoch - day.sunriseEpoch
                SText("${copy.sunrise} ${formatter.time(day.sunriseEpoch)}, ${copy.sunset.lowercase()} ${formatter.time(day.sunsetEpoch)}. ${copy.daylight(light / 3600, light % 3600 / 60)}", style = Sereno.type.body)
            }
        }
        Section(copy.forecastConfidence) {
            ConfidenceMeter(
                day.confidence, copy,
                copy.t("Calcolata sull'accordo tra ${day.contributors.size} modelli per questa giornata.", "Computed from the agreement of ${day.contributors.size} models for this day."), null,
            )
        }
    }
}

/** Fifty-one runs of the same model from slightly different starts: how many of them get wet. */
@Composable
private fun Scenarios(day: EnsembleDay, f: Formatter, copy: Copy) = Section(copy.t("Scenari", "Scenarios")) {
    val a = Sereno.atmosphere
    val data = Sereno.data
    val reveal = app.sereno.weather.design.LocalReveal.current
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(66.dp)) {
        val columns = 17
        val step = size.width / columns
        val r = (step * 0.36f).coerceAtMost(size.height / 3 * 0.42f)
        val shown = reveal.value * day.members
        for (i in 0 until day.members) {
            val at = androidx.compose.ui.geometry.Offset(step * (i % columns + 0.5f), size.height / 3 * (i / columns + 0.5f))
            val wet = i < day.wetMembers
            if (i > shown) continue
            if (a.style.blocky) {
                drawRect(if (!wet) a.ink else if (a.style == app.sereno.weather.design.DesignStyle.Pixel) data.precip else a.accent, at - androidx.compose.ui.geometry.Offset(r, r), androidx.compose.ui.geometry.Size(r * 2, r * 2), alpha = if (wet) 1f else 0.22f)
            } else drawCircle(if (wet) data.precip else a.ink, r, at, alpha = if (wet) 1f else 0.16f)
        }
    }
    Spacer(Modifier.height(12.dp))
    SText(copy.ensembleWet(day.wetMembers, day.members), style = Sereno.type.bodyStrong)
    SText(
        copy.t(
            "Massima tra ${f.temperature(day.maxP10)} e ${f.temperature(day.maxP90)} in 8 scenari su 10.",
            "High between ${f.temperature(day.maxP10)} and ${f.temperature(day.maxP90)} in 8 of 10 scenarios.",
        ), style = Sereno.type.body,
    )
}
