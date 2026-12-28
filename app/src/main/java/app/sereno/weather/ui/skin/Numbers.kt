package app.sereno.weather.ui.skin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import kotlinx.coroutines.delay

/**
 * A number whose digits change the way the current language changes things: they
 * roll on a drum, drop in as paper, cut like a poster being replaced, or
 * scramble until the terminal settles on a value.
 *
 * On first appearance it arrives from a blank, so the headline figure is always
 * the thing that moves first.
 */
@Composable
fun RollingNumber(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    val motion = Sereno.motion
    var shown by remember { mutableStateOf(if (motion.reduceMotion) text else text.map { if (it.isDigit()) ' ' else it }.joinToString("")) }
    val language = Sereno.style

    LaunchedEffect(text) {
        if (motion.reduceMotion) { shown = text; return@LaunchedEffect }
        if (language == DesignStyle.Phosphor) {
            repeat(9) { step ->
                shown = text.mapIndexed { i, c -> if (c.isDigit() && step < 5 + i * 2) (0..9).random().digitToChar() else c }.joinToString("")
                delay(55)
            }
        }
        shown = text
    }

    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        // Keyed from the right: when 9° becomes 10° the units digit rolls and a
        // new tens digit appears, rather than every digit changing column.
        val padded = shown.padStart(text.length, ' ').takeLast(maxOf(shown.length, text.length))
        padded.forEachIndexed { i, char ->
            AnimatedContent(
                targetState = char,
                transitionSpec = { digit(language, motion.reduceMotion, i) },
                modifier = if (language == DesignStyle.Sky || language == DesignStyle.Dials) Modifier.clipToBounds() else Modifier,
                label = "digit$i",
            ) { SText(it.toString(), style = style, color = color, maxLines = 1) }
        }
    }
}

private fun digit(language: DesignStyle, still: Boolean, index: Int): ContentTransform {
    if (still || language == DesignStyle.Phosphor) {
        return (EnterTransition.None togetherWith ExitTransition.None).loose()
    }
    val lag = index * 70
    return when (language) {
        DesignStyle.Watercolour -> (fadeIn(tween(900, lag)) + scaleIn(tween(1100, lag, CubicBezierEasing(0.16f, 1f, 0.3f, 1f)), 0.86f)) togetherWith fadeOut(tween(500))
        DesignStyle.Neon -> fadeIn(androidx.compose.animation.core.keyframes { durationMillis = 620 + lag; 0f at lag; 0.8f at lag + 60; 0.15f at lag + 130; 0.9f at lag + 220; 0.35f at lag + 300; 1f at lag + 420 }) togetherWith fadeOut(tween(90))
        DesignStyle.Pixel -> slideInVertically(tween(300, lag, app.sereno.weather.design.Stepped)) { -it / 2 } togetherWith fadeOut(tween(1))
        DesignStyle.Papercut -> (
            slideInVertically(spring(0.5f, Spring.StiffnessLow)) { -it } + fadeIn(tween(120, lag))
            ) togetherWith (slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160)))
        DesignStyle.Poster -> scaleIn(tween(340, lag, CubicBezierEasing(0.85f, 0f, 0.1f, 1f)), 0f) togetherWith fadeOut(tween(1))
        DesignStyle.Dials -> slideInVertically(tween(600, lag, CubicBezierEasing(0.3f, 1.25f, 0.5f, 1f))) { it } togetherWith
            slideOutVertically(tween(600, lag)) { -it }
        else -> (slideInVertically(tween(760, lag, CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) { it * 2 / 3 } + fadeIn(tween(420, lag))) togetherWith
            (slideOutVertically(tween(420)) { -it / 2 } + fadeOut(tween(260)))
    }.loose()
}

/** Lets a digit travel outside its own box instead of being cropped by it. */
private fun ContentTransform.loose() = ContentTransform(targetContentEnter, initialContentExit, sizeTransform = SizeTransform(clip = false))
