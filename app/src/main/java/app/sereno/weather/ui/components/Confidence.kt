package app.sereno.weather.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.scene.cut
import app.sereno.weather.domain.model.Confidence
import app.sereno.weather.domain.model.ConfidenceBand
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.skin.Face
import app.sereno.weather.ui.skin.Gauge
import app.sereno.weather.ui.skin.RollingNumber
import kotlin.math.sin

/** Uncertainty is information, not an error, so nothing here is alarm red. */
@Composable
fun confidenceColor(band: ConfidenceBand): Color = when (band) {
    ConfidenceBand.VeryHigh, ConfidenceBand.High -> Sereno.data.positive
    ConfidenceBand.Moderate -> Sereno.data.caution
    ConfidenceBand.Low, ConfidenceBand.VeryLow -> Sereno.data.warning
}

/**
 * How far to trust the forecast, always with the sentence that says why. The
 * number alone would teach nothing.
 */
@Composable
fun ConfidenceMeter(confidence: Confidence, copy: Copy, explanation: String?, footnote: String?) {
    val type = Sereno.type
    val a = Sereno.atmosphere
    val band = copy.confidenceBand(confidence.band)
    val colour = confidenceColor(confidence.band)
    val seen = LocalReveal.current
    val spoken = "${copy.forecastConfidence}: $band, ${confidence.percent}%"
    val score by animateFloatAsState(if (seen.value > 0.2f) confidence.score else 0f, Sereno.motion.settle(), label = "confidence")

    Column(Modifier.fillMaxWidth()) {
        when (Sereno.style) {
            DesignStyle.Dials -> Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
                val d = Sereno.data
                Gauge(
                    confidence.percent.toDouble(),
                    Face(0f, 100f, 25f, 5, start = 180f, sweep = 180f, zones = listOf(Triple(0f, 40f, d.warning), Triple(40f, 70f, d.caution), Triple(70f, 100f, d.positive)), unit = "%"),
                    Modifier.width(132.dp), tremble = 0.8f,
                )
                Spacer(Modifier.width(18.dp))
                Column { SText(band, style = type.title); SText("${confidence.percent}%", style = type.dataLarge, emphasis = 0.7f) }
            }
            DesignStyle.Poster -> Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                RollingNumber("${confidence.percent}%", type.display.copy(fontSize = 150.sp, lineHeight = 132.sp), Modifier.offset(x = (-5).dp))
                Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                    drawRect(a.ink, Offset(0f, size.height - 3f * density), Size(size.width, 3f * density))
                    drawRect(a.accent, size = Size(size.width * score, size.height))
                }
                Spacer(Modifier.height(12.dp))
                SText(band, style = type.title)
            }
            DesignStyle.Phosphor -> Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                val filled = (score * 24).toInt()
                SText("[" + "#".repeat(filled) + ".".repeat(24 - filled) + "] ${confidence.percent}%", style = type.bodyStrong, maxLines = 1)
                SText(band.uppercase(), style = type.title)
            }
            DesignStyle.Papercut -> Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    SText(band, Modifier.weight(1f), style = type.title, color = colour)
                    SText("${confidence.percent}%", style = type.dataLarge)
                }
                Spacer(Modifier.height(8.dp))
                Bunting(score, colour)
            }
            DesignStyle.Sky -> Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    SText(band, Modifier.weight(1f), style = type.title, color = colour)
                    RollingNumber("${confidence.percent}%", type.dataLarge)
                }
                Spacer(Modifier.height(12.dp))
                val time = LocalAmbient.current
                val moving = Sereno.motion.ambientEnabled
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(a.ink, cornerRadius = r, alpha = 0.08f)
                    val w = (size.width * score).coerceAtLeast(size.height)
                    drawRoundRect(Brush.horizontalGradient(listOf(colour.copy(alpha = 0.55f), colour), 0f, w), size = Size(w, size.height), cornerRadius = r)
                    // A slow glint travelling along the filled part.
                    if (moving) {
                        val x = ((time.value * 0.22f) % 1f) * (w + 90f * density) - 45f * density
                        drawRoundRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.5f), Color.Transparent), x - 40f * density, x + 40f * density), size = Size(w, size.height), cornerRadius = r)
                    }
                }
            }
        }
        if (explanation != null) { Spacer(Modifier.height(14.dp)); SText(explanation, style = type.body) }
        if (footnote != null) { Spacer(Modifier.height(6.dp)); SText(footnote, style = type.caption, emphasis = 0.55f) }
    }
}

/** A line of pennants: the coloured ones are how sure we are. */
@Composable
private fun Bunting(score: Float, colour: Color) {
    val a = Sereno.atmosphere
    val time = LocalAmbient.current
    val moving = Sereno.motion.ambientEnabled
    androidx.compose.foundation.layout.Spacer(
        Modifier.fillMaxWidth().height(46.dp).drawWithCache {
            val n = 10
            val w = size.width / n
            fun sag(x: Float) = 6f * density + sin(x / size.width * Math.PI.toFloat()) * 9f * density
            val string = Path().apply { moveTo(0f, sag(0f)); var x = 0f; while (x <= size.width) { lineTo(x, sag(x)); x += 8f } }
            // Each flag is cut once and flutters by turning on its string.
            val flags = List(n) { i ->
                val x0 = i * w + w * 0.12f
                val x1 = (i + 1) * w - w * 0.12f
                app.sereno.weather.design.scene.Cutout(
                    Path().apply { moveTo(x0, sag(x0)); lineTo(x1, sag(x1)); lineTo((x0 + x1) / 2, sag((x0 + x1) / 2) + 25f * density); close() },
                    if (i < score * n) colour else app.sereno.weather.design.lerpColor(a.panel, a.ink, 0.14f), 2f,
                )
            }
            onDrawBehind {
                drawPath(string, a.ink, alpha = 0.6f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * density))
                flags.forEachIndexed { i, flag ->
                    val x = (i + 0.5f) * w
                    rotate(if (moving) sin(time.value * 2.2f + i * 0.9f) * 7f else 0f, Offset(x, sag(x))) { cut(flag) }
                }
            }
        },
    )
}
