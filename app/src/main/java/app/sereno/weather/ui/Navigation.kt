package app.sereno.weather.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.Motion
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Stepped
import app.sereno.weather.i18n.Copy

/** The four places the rail can take you. */
enum class Tab { Today, Days, Models, Map;

    fun label(copy: Copy): String = when (this) {
        Today -> copy.today
        Days -> copy.days
        Models -> copy.models
        Map -> copy.map
    }

    val glyph: Glyph
        get() = when (this) {
            Today -> Glyph.Home
            Days -> Glyph.Days
            Models -> Glyph.Chart
            Map -> Glyph.MapTab
        }
}

/** Screens that arrive over the top of a tab rather than replacing it. */
sealed interface Overlay {
    data class DayDetail(val dayEpoch: Long) : Overlay
    data object Places : Overlay
    data object Settings : Overlay
    data object Debug : Overlay
}

class Navigator {
    var tab by mutableStateOf(Tab.Today)
        private set

    val overlays = mutableStateListOf<Overlay>()

    val current: Overlay? get() = overlays.lastOrNull()

    fun select(tab: Tab) {
        if (this.tab == tab) return
        overlays.clear()
        this.tab = tab
    }

    fun push(overlay: Overlay) {
        if (overlays.lastOrNull() == overlay) return
        overlays.add(overlay)
    }

    fun pop(): Boolean {
        if (overlays.isEmpty()) return false
        overlays.removeAt(overlays.lastIndex)
        return true
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(
    saver = Saver(save = { it.tab.name }, restore = { name -> Navigator().apply { select(Tab.valueOf(name)) } }),
) { Navigator() }

/** Tabs change the way each design language would turn a page. */
private fun turn(motion: Motion, forward: Boolean): ContentTransform {
    if (motion.reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
    val side = if (forward) 1 else -1
    val change = when (motion.style) {
        DesignStyle.Sky -> (fadeIn(motion.fade(320)) + slideInHorizontally(motion.settle()) { side * it / 6 }) togetherWith
            (fadeOut(motion.fade(180)) + slideOutHorizontally(motion.settle()) { -side * it / 10 })
        // One sheet slides off the pile while the next drops onto it.
        DesignStyle.Papercut -> (slideInVertically(motion.settle()) { -it / 5 } + fadeIn(motion.fade(160)) + scaleIn(motion.settle(), 1.08f)) togetherWith
            (slideOutHorizontally(motion.page()) { -side * it } + fadeOut(motion.fade(300)))
        DesignStyle.Poster -> slideInHorizontally(motion.settle()) { side * it } togetherWith slideOutHorizontally(motion.settle()) { -side * it }
        // A drum rolling to its next position.
        DesignStyle.Dials -> slideInVertically(motion.page()) { side * it } togetherWith slideOutVertically(motion.page()) { -side * it }
        DesignStyle.Phosphor -> fadeIn(snap()) togetherWith fadeOut(snap())
        // One wash dries while the next is laid over it.
        DesignStyle.Watercolour -> fadeIn(tween(620)) togetherWith fadeOut(tween(460))
        DesignStyle.Neon -> (fadeIn(tween(260, 60)) + scaleIn(motion.settle(), 0.94f)) togetherWith (fadeOut(tween(140)) + scaleOut(tween(220), 1.06f))
        // The camera pans one screen along, frame by frame.
        DesignStyle.Pixel -> slideInHorizontally(tween(380, easing = Stepped)) { side * it } togetherWith slideOutHorizontally(tween(380, easing = Stepped)) { -side * it }
    }
    return ContentTransform(change.targetContentEnter, change.initialContentExit, sizeTransform = SizeTransform(clip = false))
}

@Composable
fun TabHost(tab: Tab, modifier: Modifier = Modifier, content: @Composable (Tab) -> Unit) {
    val motion = Sereno.motion
    AnimatedContent(
        tab, modifier.fillMaxSize(), label = "tabs",
        transitionSpec = { turn(motion, targetState.ordinal > initialState.ordinal) },
    ) { content(it) }
}

/** Screens that open over a tab. [onCovered] says when the tab beneath can stop drawing. */
@Composable
fun OverlayHost(overlay: Overlay?, modifier: Modifier = Modifier, onCovered: (Boolean) -> Unit = {}, content: @Composable (Overlay) -> Unit) {
    val motion = Sereno.motion
    val visible = remember { MutableTransitionState(overlay != null) }
    visible.targetState = overlay != null
    val covered = visible.currentState && visible.targetState && visible.isIdle
    LaunchedEffect(covered) { onCovered(covered) }
    val (enter, exit) = when {
        motion.reduceMotion -> EnterTransition.None to ExitTransition.None
        motion.style == DesignStyle.Papercut -> slideInVertically(motion.settle()) { -it } to slideOutVertically(motion.page()) { -it }
        motion.style == DesignStyle.Poster -> slideInVertically(motion.settle()) { it } to slideOutVertically(motion.settle()) { it }
        motion.style == DesignStyle.Dials -> (scaleIn(motion.page(), 1.15f) + fadeIn(motion.fade(200))) to (scaleOut(motion.page(), 1.15f) + fadeOut(motion.fade(220)))
        motion.style == DesignStyle.Watercolour -> fadeIn(tween(520)) to fadeOut(tween(360))
        motion.style == DesignStyle.Pixel -> slideInVertically(tween(320, easing = Stepped)) { it } to slideOutVertically(tween(320, easing = Stepped)) { it }
        // The picture opens from a bright line, as a tube does when switched on.
        motion.style == DesignStyle.Phosphor -> expandVertically(motion.page(), Alignment.CenterVertically) to shrinkVertically(motion.page(), Alignment.CenterVertically)
        else -> (slideInVertically(motion.settle()) { it / 3 } + fadeIn(motion.fade(240)) + scaleIn(motion.settle(), 0.96f, TransformOrigin(0.5f, 1f))) to
            (slideOutVertically(motion.page()) { it / 3 } + fadeOut(motion.fade(220)))
    }
    AnimatedVisibility(visible, modifier.fillMaxSize(), enter, exit) {
        // Keeps showing the last overlay while it leaves.
        var last by remember { mutableStateOf(overlay) }
        if (overlay != null) last = overlay
        last?.let { content(it) }
    }
}
