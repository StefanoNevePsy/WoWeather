package app.sereno.weather.ui.days

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sereno.weather.data.ForecastResource
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Skeleton
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.domain.model.BlendedDay
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.chart.TrendChart
import app.sereno.weather.ui.components.DailyRow
import app.sereno.weather.ui.components.MessageState
import app.sereno.weather.ui.components.ScreenHeader
import app.sereno.weather.ui.skin.Page
import app.sereno.weather.ui.skin.Print
import app.sereno.weather.ui.skin.PullToRefresh
import app.sereno.weather.ui.skin.Rule
import app.sereno.weather.ui.skin.Section

/** The fortnight: its shape first, then what stands out, then every day. */
@Composable
fun DaysScreen(
    state: AppState,
    formatter: Formatter,
    nowEpoch: Long,
    scrollState: ScrollState,
    onOpenDay: (Long) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = state.copy
    val bundle = state.bundle
    PullToRefresh(state.refreshing, onRefresh, modifier) {
        Page(scrollState, header = { ScreenHeader(copy.days, subtitle = state.selectedPlace?.name) }) {
            if (bundle == null || bundle.days.isEmpty()) {
                Section(null) {
                    if (state.forecast is ForecastResource.Failed) MessageState(copy.errorTitle, copy.errorBody, glyph = Glyph.Offline, actionLabel = copy.retry, onAction = onRefresh)
                    else {
                        Skeleton(Modifier.fillMaxWidth().height(200.dp))
                        repeat(7) { Spacer(Modifier.height(12.dp)); Skeleton(Modifier.fillMaxWidth().height(44.dp)) }
                    }
                }
                return@Page
            }
            val days = remember(bundle, nowEpoch / 3600) { bundle.daysFrom(nowEpoch) }
            val lo = days.mapNotNull { it.temperatureMin }.minOrNull() ?: 0.0
            val hi = days.mapNotNull { it.temperatureMax }.maxOrNull() ?: 1.0
            Section(copy.t("Andamento", "Trend")) {
                TrendChart(
                    days, bundle.ensemble, formatter, onSelect = { onOpenDay(it.epochSeconds) },
                    description = copy.t(
                        "Andamento di ${days.size} giorni, da ${formatter.temperature(lo)} a ${formatter.temperature(hi)}.",
                        "Trend over ${days.size} days, from ${formatter.temperature(lo)} to ${formatter.temperature(hi)}.",
                    ),
                )
                if (bundle.ensemble.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    SText(
                        copy.t(
                            "Le fasce contengono 8 scenari su 10 dell'ensemble ECMWF: più sono larghe, meno quel giorno è prevedibile.",
                            "The bands hold 8 in 10 scenarios of the ECMWF ensemble: the wider they are, the less predictable the day.",
                        ),
                        style = Sereno.type.caption, emphasis = 0.6f,
                    )
                }
            }
            Highlights(days, formatter, copy, nowEpoch)
            Section(copy.t("Giorno per giorno", "Day by day")) {
                days.forEachIndexed { i, day ->
                    if (i > 0) Rule()
                    DailyRow(day, formatter.dayLabel(day.epochSeconds, nowEpoch), formatter, copy, lo, hi, onClick = { onOpenDay(day.epochSeconds) })
                }
            }
        }
    }
}

@Composable
private fun Highlights(days: List<BlendedDay>, f: Formatter, copy: Copy, now: Long) {
    // Beyond a week a single day is not a fact worth picking out.
    val week = days.take(8)
    if (week.size < 3) return
    val warmest = week.maxByOrNull { it.temperatureMax ?: -99.0 }
    val coldest = week.minByOrNull { it.temperatureMin ?: 99.0 }
    val wettest = week.maxByOrNull { it.precipitationSum ?: 0.0 }?.takeIf { (it.precipitationSum ?: 0.0) >= 1 }
    val driest = week.count { (it.precipitationSum ?: 0.0) < 0.5 }
    fun name(day: BlendedDay) = f.dayLabel(day.epochSeconds, now).lowercase()
    val lines = buildList {
        warmest?.let { add(0 to copy.t("Il giorno più caldo è ${name(it)}, ${f.temperature(it.temperatureMax)}.", "The warmest day is ${name(it)}, ${f.temperature(it.temperatureMax)}.")) }
        coldest?.let { add(-1 to copy.t("La notte più fredda è ${name(it)}, ${f.temperature(it.temperatureMin)}.", "The coldest night is ${name(it)}, ${f.temperature(it.temperatureMin)}.")) }
        if (wettest != null) add(63 to copy.t("Piove di più ${name(wettest)}, ${f.precipitation(wettest.precipitationSum)}.", "Most rain falls ${name(wettest)}, ${f.precipitation(wettest.precipitationSum)}."))
        else add(1 to copy.t("Niente pioggia significativa per una settimana.", "No significant rain for a week."))
        if (wettest != null) add(1 to copy.t("Giorni asciutti: $driest su ${week.size}.", "Dry days: $driest of ${week.size}."))
    }
    Section(copy.t("In breve", "At a glance"), print = Print.Inverted) {
        lines.forEachIndexed { i, (code, text) ->
            if (i > 0) { Spacer(Modifier.height(10.dp)); Rule(); Spacer(Modifier.height(10.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherGlyph(if (code < 0) 0 else code, code >= 0, size = 32.dp)
                Spacer(Modifier.width(14.dp))
                SText(text, style = Sereno.type.body)
            }
        }
    }
}
