package app.sereno.weather.design

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Text, resolved against the current atmosphere.
 *
 * The app has no `MaterialTheme`, so this is the only text component: it pulls
 * its style from [LocalTextStyle] and its colour from the live atmosphere, which
 * is what lets the entire interface re-ink itself when the weather changes
 * without a single call site knowing about it.
 */
@Composable
fun SText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    emphasis: Float = Emphasis.primary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null,
) {
    val atmosphere = Sereno.atmosphere
    val resolved = if (color.isSpecified) color else atmosphere.ink
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = resolved.copy(alpha = resolved.alpha * legible(emphasis)),
            textAlign = textAlign ?: style.textAlign,
        ),
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
fun SText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    emphasis: Float = Emphasis.primary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val atmosphere = Sereno.atmosphere
    val resolved = if (color.isSpecified) color else atmosphere.ink
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = resolved.copy(alpha = resolved.alpha * legible(emphasis))),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** Raises faint text towards full ink; decoration keeps its own alpha. */
@Composable
private fun legible(emphasis: Float): Float =
    if (emphasis >= 1f) 1f else emphasis + (1f - emphasis) * Skins.lift(Sereno.style)

private val Color.isSpecified: Boolean get() = this != Color.Unspecified

/**
 * A tappable region with no ripple.
 *
 * Material's ink ripple is one of the strongest "this is an Android app"
 * signals there is. Sereno acknowledges a press the way a physical control
 * would: the target dips very slightly and dims, and springs back.
 */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pressScale: Float = 0.984f,
    pressAlpha: Float = 0.68f,
    contentAlignment: Alignment = Alignment.TopStart,
    onClickLabel: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = Sereno.motion
    val style = Sereno.style
    val depth = when (style) { DesignStyle.Sky, DesignStyle.Papercut -> 3f; DesignStyle.Dials -> 1.5f; DesignStyle.Watercolour -> 2f; DesignStyle.Neon -> 2f; else -> 0f }

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f - (1f - pressScale) * depth else 1f,
        animationSpec = if (pressed) motion.track() else motion.settle(),
        label = "pressScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) pressAlpha else 1f,
        animationSpec = motion.fade(120),
        label = "pressAlpha",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                // Paper bends towards the finger; a machine button sinks.
                if (style == DesignStyle.Papercut) rotationZ = (1f - scale) * 40f
                if (style == DesignStyle.Pixel && alpha < 0.95f) translationY = 3f * density
                if (style == DesignStyle.Dials) translationY = (1f - alpha) * 5f * density
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                onClick = onClick,
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * The loading placeholder.
 *
 * A slow, low-amplitude luminance sweep rather than a spinner. Sereno never
 * shows a spinner: the shape of the content is always drawn first, so the page
 * does not jump when data lands.
 */
@Composable
fun Skeleton(
    modifier: Modifier = Modifier,
    corner: Dp = Radius.hair,
) {
    val atmosphere = Sereno.atmosphere
    val motion = Sereno.motion
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by if (motion.ambientEnabled) {
        transition.animateFloat(
            initialValue = 0.035f,
            targetValue = 0.085f,
            animationSpec = infiniteRepeatable(tween(1400, easing = motion.easeInOut), RepeatMode.Reverse),
            label = "pulse",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.055f) }
    }

    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(atmosphere.ink(pulse))
            .clearAndSetSemantics { },
    )
}
