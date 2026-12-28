package app.sereno.weather.design

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.sin

/**
 * Seconds since the interface appeared, shared by everything that moves on its
 * own: scenes, icons, needles.
 *
 * One clock means one invalidation per tick rather than one per moving thing,
 * and it is throttled on purpose. Drifting clouds do not look better at 120 Hz;
 * they only cost four times the battery. It is read exclusively while drawing,
 * so a tick never recomposes anything.
 */
val LocalAmbient = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(REST) }

/** A moment at which every ambient animation looks settled, used when motion is off. */
const val REST = 40f

@Composable
fun AmbientClock(content: @Composable () -> Unit) {
    val motion = Sereno.motion
    val time = remember { mutableFloatStateOf(REST) }
    // The terminal refreshes visibly, like the hardware it imitates.
    val interval = when (motion.style) { DesignStyle.Phosphor -> 80_000_000L; DesignStyle.Pixel -> 60_000_000L; else -> 30_000_000L }
    LaunchedEffect(motion.ambientEnabled, interval) {
        if (!motion.ambientEnabled) { time.floatValue = REST; return@LaunchedEffect }
        val start = withFrameNanos { it }
        var last = start
        while (true) withFrameNanos { now ->
            if (now - last >= interval) {
                last = now
                time.floatValue = REST + (now - start) / 1e9f
            }
        }
    }
    CompositionLocalProvider(LocalAmbient provides time, content = content)
}

/** Progress of the nearest revealed ancestor: 0 hidden, 1 settled. Read while drawing. */
val LocalReveal = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(1f) }

@Stable
class RevealState internal constructor(initial: Float) {
    val progress = Animatable(initial)
    var seen by mutableStateOf(initial >= 1f)
}

@Composable
fun rememberReveal(): RevealState {
    val motion = Sereno.motion
    val state = remember { RevealState(if (motion.reduceMotion) 1f else 0f) }
    LaunchedEffect(state.seen) {
        if (state.seen && state.progress.value < 1f) state.progress.animateTo(1f, motion.reveal())
    }
    return state
}

/**
 * Brings a block in the first time it scrolls into view, in the manner of the
 * current design language. It happens once: content that performs every time you
 * scroll past it is content that is in the way.
 */
fun Modifier.reveal(state: RevealState): Modifier = composed {
    val style = Sereno.style
    this
        .onGloballyPositioned { at ->
            if (!state.seen) {
                val height = at.findRootCoordinates().size.height
                if (at.positionInRoot().y < height * 0.94f) state.seen = true
            }
        }
        .graphicsLayer {
            val p = state.progress.value
            if (p >= 1f) return@graphicsLayer
            when (style) {
                DesignStyle.Sky -> {
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 60f * density / 2f
                }
                DesignStyle.Papercut -> {
                    // Dropped onto the table from above, slightly askew.
                    alpha = (p * 3f).coerceIn(0f, 1f)
                    translationY = -(1f - p) * 46f * density
                    rotationZ = (1f - p) * -5f
                    scaleX = 1f + (1f - p) * 0.08f
                    scaleY = scaleX
                }
                DesignStyle.Poster -> {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    translationX = (1f - p) * size.width
                }
                DesignStyle.Dials -> {
                    // A module being slotted into its rack.
                    alpha = (p * 2f).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    rotationX = (1f - p) * -38f
                    cameraDistance = 14f * density
                }
                DesignStyle.Phosphor -> alpha = if (p <= 0.02f) 0f else 1f
                // Soaking into the sheet: no movement, only colour arriving.
                DesignStyle.Watercolour -> alpha = p.coerceIn(0f, 1f)
                // A tube striking: two short tries, then it holds.
                DesignStyle.Neon -> alpha = when { p < 0.12f -> 0.15f; p < 0.2f -> 0.75f; p < 0.34f -> 0.2f; p < 0.46f -> 0.9f; p < 0.54f -> 0.5f; else -> 1f }
                DesignStyle.Pixel -> translationY = kotlin.math.round((1f - p) * 14f) * 5f * density
            }
        }
}

/** Smooth 1D noise: natural-looking wander without a visible period. */
internal fun wander(t: Float, seed: Float): Float =
    (sin(t * 0.73f + seed * 6.1f) + sin(t * 1.31f + seed * 2.7f) * 0.6f + sin(t * 2.17f + seed) * 0.3f) / 1.9f

internal fun fract(x: Float): Float = x - kotlin.math.floor(x)

/** A stable pseudo-random value in 0..1 for an index and a channel. */
internal fun hash(index: Int, channel: Int = 0): Float =
    fract(sin((index * 127.1f + channel * 311.7f)) * 43758.547f)

internal fun Offset.toward(other: Offset, f: Float) = Offset(x + (other.x - x) * f, y + (other.y - y) * f)
