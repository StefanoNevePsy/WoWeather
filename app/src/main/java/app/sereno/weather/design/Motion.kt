package app.sereno.weather.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.IntOffset

/** Seven frames and no in-between, as sprites move. */
internal val Stepped = Easing { f -> if (f >= 1f) 1f else kotlin.math.floor(f * 7f) / 7f }

/**
 * Sereno's motion language.
 *
 * Two rules govern everything here:
 *  1. Position and size are animated with springs, because physical things
 *     settle; opacity and colour are animated with eased tweens, because light
 *     does not overshoot.
 *  2. Nothing may delay a user's next interaction. Entrances are allowed to be
 *     slow, but anything on the critical path of a tap is under 200ms.
 */
@Immutable
class Motion(private val reduced: Boolean, val style: DesignStyle = DesignStyle.Sky) {

    val reduceMotion: Boolean get() = reduced

    /** Standard easing: fast out, long gentle settle. */
    val easeOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val easeInOut: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    /** Layout position/size. */
    fun <T> settle(): FiniteAnimationSpec<T> =
        if (reduced) tween(0)
        else when (style) {
            // Each language has its own idea of what things weigh.
            DesignStyle.Sky -> spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
            DesignStyle.Papercut -> spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessLow)
            DesignStyle.Poster -> tween(240, easing = CubicBezierEasing(0.85f, 0f, 0.1f, 1f))
            DesignStyle.Dials -> spring(dampingRatio = 0.42f, stiffness = 90f)
            DesignStyle.Phosphor -> snap()
            DesignStyle.Watercolour -> spring(dampingRatio = 0.95f, stiffness = 150f)
            DesignStyle.Neon -> spring(dampingRatio = 0.7f, stiffness = 420f)
            DesignStyle.Pixel -> tween(260, easing = Stepped)
        }

    fun offsetSettle(): FiniteAnimationSpec<IntOffset> =
        if (reduced) tween(0)
        else spring(
            dampingRatio = 0.92f,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        )

    /** A slightly livelier spring for things the finger is directly driving. */
    fun <T> track(): FiniteAnimationSpec<T> =
        if (reduced) tween(0)
        else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)

    /** Opacity and colour. */
    fun <T> fade(durationMs: Int = 260): FiniteAnimationSpec<T> =
        tween(if (reduced) 0 else durationMs, easing = easeOut)

    /** Page-level transitions. */
    fun <T> page(): FiniteAnimationSpec<T> = tween(if (reduced) 0 else 380, easing = easeOut)

    /** The progressive draw-in used by every chart. Skipped under reduce-motion. */
    fun <T> draw(): FiniteAnimationSpec<T> = tween(if (reduced) 0 else 720, easing = easeOut)

    /** Ambient, never-ending atmosphere motion (drifting light, rain). */
    val ambientEnabled: Boolean get() = !reduced

    /** A block entering as it scrolls into view. */
    fun reveal(): FiniteAnimationSpec<Float> = when {
        reduced -> tween(0)
        style == DesignStyle.Papercut -> spring(dampingRatio = 0.62f, stiffness = 140f)
        style == DesignStyle.Poster -> tween(420, easing = CubicBezierEasing(0.85f, 0f, 0.1f, 1f))
        style == DesignStyle.Dials -> spring(dampingRatio = 0.55f, stiffness = 120f)
        style == DesignStyle.Phosphor -> tween(700, easing = LinearEasing)
        style == DesignStyle.Watercolour -> tween(1300, easing = easeOut)
        style == DesignStyle.Neon -> tween(800, easing = LinearEasing)
        style == DesignStyle.Pixel -> tween(420, easing = Stepped)
        else -> tween(720, easing = easeOut)
    }

    /** Vertical travel for entering content, in dp. */
    val enterTravel: Float get() = if (reduced) 0f else 14f
}
