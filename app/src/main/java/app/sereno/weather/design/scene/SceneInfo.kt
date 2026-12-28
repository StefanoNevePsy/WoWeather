package app.sereno.weather.design.scene

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Mood
import app.sereno.weather.design.Sereno

/** Everything a scene needs to know about the world it is drawing. */
@Immutable
data class SceneInfo(
    val mood: Mood = Mood.ClearDay,
    /** Real height of the sun, in degrees. */
    val sunAltitude: Float = 40f,
    /** Across the screen: 0 at sunrise, 1 at sunset. Runs the same way for the moon at night. */
    val progress: Float = 0.7f,
    val moonPhase: Float = 0.3f,
    /** Precipitation strength, 0..1. */
    val intensity: Float = 0.5f,
    val windKmh: Float = 10f,
) {
    val night: Boolean get() = sunAltitude < -4f
}

val LocalScene = staticCompositionLocalOf { SceneInfo() }

/**
 * The scene for the current design language.
 *
 * [scroll] is a lambda because it is read while drawing: scrolling moves the
 * layers without recomposing the screen in front of them.
 */
@Composable
fun Scene(modifier: Modifier = Modifier, scroll: () -> Float = { 0f }) {
    val info = LocalScene.current
    val full = modifier.fillMaxSize()
    when (Sereno.style) {
        DesignStyle.Sky -> SkyScene(info, full, scroll)
        DesignStyle.Papercut -> PaperScene(info, full, scroll)
        DesignStyle.Poster -> PosterScene(info, full, scroll)
        DesignStyle.Dials -> DialScene(full)
        DesignStyle.Phosphor -> PhosphorScene(info, full)
        DesignStyle.Watercolour -> WashScene(info, full, scroll)
        DesignStyle.Neon -> NeonScene(info, full, scroll)
        DesignStyle.Pixel -> PixelScene(info, full, scroll)
    }
}
