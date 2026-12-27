package app.sereno.weather.ui.skin

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos

/** Text printed by a slow serial line, ending in a blinking block cursor. */
@Composable
fun Typed(text: String, style: TextStyle, modifier: Modifier = Modifier, charactersPerSecond: Int = 130) {
    val still = Sereno.motion.reduceMotion
    var shown by remember(text) { mutableIntStateOf(if (still) text.length else 0) }
    LaunchedEffect(text) {
        if (still) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (shown < text.length) withFrameNanos { shown = (((it - start) / 1e9) * charactersPerSecond).toInt().coerceAtMost(text.length) }
    }
    val time = LocalAmbient.current
    val on by remember(still) { derivedStateOf { still || (time.value * 2f).toInt() % 2 == 0 } }
    Box(modifier.clearAndSetSemantics { contentDescription = text }) {
        // The full text, invisible, holds the space so nothing below jumps.
        SText("${text}_", style = style, color = Color.Transparent)
        SText(text.take(shown) + if (on) "_" else "", style = style)
    }
}
