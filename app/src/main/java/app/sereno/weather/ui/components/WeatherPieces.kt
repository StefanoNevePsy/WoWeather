package app.sereno.weather.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Emphasis
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.Pressable
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Space
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.design.fract
import app.sereno.weather.design.scene.cut
import app.sereno.weather.design.scene.wash
import app.sereno.weather.domain.model.AlertKind
import app.sereno.weather.domain.model.AlertSeverity
import app.sereno.weather.domain.model.BlendedDay
import app.sereno.weather.domain.model.WeatherAlert
import app.sereno.weather.domain.model.WeatherCodes
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.Formatter

/**
 * A weather warning.
 *
 * Severity is carried by a coloured rule down the left edge and by the word
 * itself, not by a filled panel. A block of alarm colour makes an Advisory look
 * like a catastrophe, and the brief was explicit about avoiding alarmism.
 */
@Composable
fun AlertRow(
    alert: WeatherAlert,
    copy: Copy,
    formatter: Formatter,
    modifier: Modifier = Modifier,
) {
    val data = Sereno.data
    val color = when (alert.severity) {
        AlertSeverity.Advisory -> data.caution
        AlertSeverity.Watch -> data.caution
        AlertSeverity.Warning -> data.warning
        AlertSeverity.Severe -> data.severe
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = "${copy.severity(alert.severity)}. ${alert.headline}. ${alert.detail}"
            },
    ) {
        AlertMark(alert.kind, color)
        Spacer(Modifier.width(Space.lg))
        Column(Modifier.weight(1f).padding(vertical = Space.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SText(
                    text = copy.severity(alert.severity).uppercase(),
                    style = Sereno.type.label,
                    color = color,
                )
                Spacer(Modifier.width(Space.sm))
                SText(
                    text = copy.alertKind(alert.kind),
                    style = Sereno.type.bodyStrong,
                )
            }
            SText(
                "${formatter.weekdayShort(alert.startEpoch)} ${formatter.time(alert.startEpoch)} – ${formatter.weekdayShort(alert.endEpoch)} ${formatter.time(alert.endEpoch)}",
                style = Sereno.type.caption, emphasis = 0.6f,
            )
            Spacer(Modifier.height(4.dp))
            SText(alert.detail, style = Sereno.type.body, emphasis = Emphasis.secondary)
            Spacer(Modifier.height(2.dp))
            SText(
                if (alert.derived) copy.t("Dedotta dai modelli, non emessa da un ente", "Worked out from the models, not issued by anyone")
                else copy.t("${alert.issuer}. Avviso meteorologico, distinto dalle allerte della Protezione Civile", "${alert.issuer}. A weather warning, separate from civil-protection alerts"),
                style = Sereno.type.caption, emphasis = 0.55f,
            )
        }
    }
}

/** The warning's own symbol on a patch of its colour, pulsing gently. */
@Composable
private fun AlertMark(kind: AlertKind, colour: Color) {
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    val square = Sereno.style.blocky
    val ink = inkOn(colour)
    Box(
        Modifier.size(42.dp).drawBehind {
            if (moving) {
                val p = fract(time.value * 0.45f)
                if (!square) drawCircle(colour, size.minDimension / 2 * (1f + 0.28f * p), alpha = 0.35f * (1f - p))
            }
            if (square) drawRect(colour) else drawCircle(colour)
        },
        contentAlignment = Alignment.Center,
    ) {
        val glyph = when (kind) {
            AlertKind.Thunderstorm, AlertKind.Hail -> Glyph.Lightning
            AlertKind.Wind -> Glyph.Wind
            AlertKind.Rain -> Glyph.Umbrella
            AlertKind.Heat, AlertKind.Cold -> Glyph.Thermometer
            else -> Glyph.Warning
        }
        SGlyph(glyph, size = 21.dp, tint = ink, emphasis = 1f)
    }
}

/**
 * One day in the forecast list: its range drawn against the range of the whole
 * period, so the warm days stand out before any number is read.
 */
@Composable
fun DailyRow(
    day: BlendedDay,
    label: String,
    formatter: Formatter,
    copy: Copy,
    periodMin: Double,
    periodMax: Double,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val type = Sereno.type
    val data = Sereno.data
    val grow = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
    val tight = LocalConfiguration.current.screenWidthDp / grow < 330
    val probability = day.precipitationProbabilityMax
    val spoken = listOf(
        label, copy.conditionName(WeatherCodes.condition(day.weatherCode)),
        "${copy.high} ${formatter.temperature(day.temperatureMax)}", "${copy.low} ${formatter.temperature(day.temperatureMin)}",
        "${copy.confidence} ${copy.confidenceBand(day.confidence.band)}",
    ).joinToString(", ")
    Pressable(onClick, modifier.fillMaxWidth(), pressScale = 0.99f, onClickLabel = label) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width((if (Sereno.style == DesignStyle.Dials && !tight) 108.dp else 92.dp) * grow)) {
                SText(label, style = type.bodyStrong, maxLines = 1)
                if (probability != null && probability >= 15) SText(
                    formatter.percent(probability) + if ((day.precipitationSum ?: 0.0) >= 0.5) " · ${formatter.precipitation(day.precipitationSum)}" else "",
                    style = type.caption, color = data.precip, maxLines = 2,
                )
            }
            WeatherGlyph(day.weatherCode, true, size = 31.dp)
            Spacer(Modifier.width(8.dp))
            SText(formatter.temperature(day.temperatureMin), Modifier.width(38.dp * grow), style = type.data, emphasis = 0.6f, textAlign = TextAlign.End, maxLines = 1)
            Spacer(Modifier.width(9.dp))
            // Large text on a small phone: the numbers win over the bar.
            if (!tight) RangeBar(day, periodMin, periodMax, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(9.dp))
            SText(formatter.temperature(day.temperatureMax), Modifier.width(38.dp * grow), style = type.data, maxLines = 1)
            if (!tight) ConfidenceBars(day.confidence.score)
        }
    }
}

/** Signal bars: a familiar way to say how good the information is. */
@Composable
fun ConfidenceBars(score: Float, modifier: Modifier = Modifier) {
    val a = Sereno.atmosphere
    val reveal = LocalReveal.current
    val lit = when { score >= 0.8f -> 4; score >= 0.62f -> 3; score >= 0.42f -> 2; else -> 1 }
    Canvas(modifier.width(17.dp).height(15.dp)) {
        val w = size.width / 4
        for (i in 0 until 4) {
            val h = size.height * (0.34f + 0.22f * i) * reveal.value.coerceIn(0f, 1.15f)
            drawRect(a.ink, Offset(i * w, size.height - h), Size(w * 0.62f, h), alpha = if (i < lit) 0.85f else 0.2f)
        }
    }
}

@Composable
private fun RangeBar(day: BlendedDay, periodMin: Double, periodMax: Double, modifier: Modifier) {
    val a = Sereno.atmosphere
    val data = Sereno.data
    val reveal = LocalReveal.current
    val lo = day.temperatureMin ?: return Spacer(modifier)
    val hi = day.temperatureMax ?: return Spacer(modifier)
    val span = (periodMax - periodMin).coerceAtLeast(1.0)
    Canvas(modifier.height(if (Sereno.style == DesignStyle.Poster) 16.dp else 10.dp)) {
        val p = reveal.value.coerceIn(0f, 1f)
        val from = ((lo - periodMin) / span).toFloat() * size.width
        val to = ((hi - periodMin) / span).toFloat() * size.width
        val w = ((to - from) * p).coerceAtLeast(size.height * 0.7f)
        val x = from.coerceAtMost(size.width - w)
        val ramp = Brush.horizontalGradient(listOf(data.forTemperature(lo), data.forTemperature(hi)), x, x + w)
        when (a.style) {
            DesignStyle.Sky -> {
                val h = size.height * 0.62f
                val r = CornerRadius(h / 2)
                drawRoundRect(a.ink, Offset(0f, (size.height - h) / 2), Size(size.width, h), r, alpha = 0.09f)
                drawRoundRect(ramp, Offset(x, (size.height - h) / 2), Size(w, h), r)
            }
            DesignStyle.Papercut -> {
                drawLine(a.ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.2f * density, alpha = 0.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * density, 4f * density)))
                cut(Path().apply { moveTo(x, 1f); lineTo(x + w - 1f, 0f); lineTo(x + w, size.height); lineTo(x + 2f, size.height - 1f); close() }, data.forTemperature((lo + hi) / 2), 2f)
            }
            DesignStyle.Watercolour -> {
                drawLine(a.ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.1f * density, alpha = 0.28f)
                val mid = data.forTemperature((lo + hi) / 2)
                wash(app.sereno.weather.design.scene.Pigment.strokes[(lo.toInt() and 0xFF) % 3], mid, androidx.compose.ui.geometry.Rect(x - 3f * density, -4f * density, x + w + 3f * density, size.height + 4f * density), 0.95f)
            }
            DesignStyle.Neon -> {
                val y = size.height / 2
                drawLine(a.ink, Offset(0f, y), Offset(size.width, y), 1.4f * density, androidx.compose.ui.graphics.StrokeCap.Round, alpha = 0.16f)
                val from2 = Offset(x + 2f * density, y); val to2 = Offset(x + w - 2f * density, y)
                drawLine(ramp, from2, to2, 9f * density, androidx.compose.ui.graphics.StrokeCap.Round, alpha = 0.18f)
                drawLine(ramp, from2, to2, 3.6f * density, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color.White, from2, to2, 1.1f * density, androidx.compose.ui.graphics.StrokeCap.Round, alpha = 0.8f)
            }
            DesignStyle.Pixel -> {
                val n = 18
                val step = size.width / n
                drawRect(app.sereno.weather.ui.skin.PixelLine)
                for (i in 0 until n) {
                    val cx = i * step
                    val on = cx + step / 2 >= x && cx + step / 2 <= x + w
                    val v = periodMin + (i + 0.5) / n * span
                    drawRect(if (on) data.forTemperature(v) else Color.White, Offset(cx + density, 2f * density), Size(step - density, size.height - 4f * density), alpha = if (on) 1f else 0.15f)
                }
            }
            DesignStyle.Poster -> { drawRect(a.ink, Offset(0f, size.height / 2 - density), Size(size.width, 2f * density)); drawRect(a.ink, Offset(x, 0f), Size(w, size.height)) }
            DesignStyle.Dials -> {
                for (i in 0..20) drawLine(a.ink, Offset(i * size.width / 20, size.height * if (i % 5 == 0) 0f else 0.5f), Offset(i * size.width / 20, size.height), 0.8f * density, alpha = 0.35f)
                drawRect(a.accent, Offset(x, size.height * 0.62f), Size(w, size.height * 0.38f))
            }
            DesignStyle.Phosphor -> {
                val n = 14
                for (i in 0 until n) {
                    val cx = i * size.width / n
                    val on = cx >= x - 1f && cx < x + w
                    drawRect(a.ink, Offset(cx, 0f), Size(size.width / n * 0.72f, size.height), alpha = if (on) 1f else 0.17f)
                }
            }
        }
    }
}
