package app.sereno.weather.ui.skin

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.WeatherGlyph
import kotlinx.coroutines.launch

/** Pull down for fresh data; a sun is drawn out from behind the header and spins while it loads. */
@Composable
fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 84.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val motion = Sereno.motion
    val refresh by rememberUpdatedState(onRefresh)
    var armed by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }

    LaunchedEffect(refreshing) { if (!refreshing && asked) { asked = false; pull.animateTo(0f, motion.settle()) } }

    val connection = remember(threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || pull.value <= 0f || asked) return Offset.Zero
                val used = available.y.coerceAtLeast(-pull.value)
                scope.launch { pull.snapTo(pull.value + used) }
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f || asked) return Offset.Zero
                // Resistance grows with distance, so the pull always has an end.
                val next = pull.value + available.y * 0.5f * (1f - pull.value / (threshold * 2.2f)).coerceIn(0f, 1f)
                if (next >= threshold && !armed) { armed = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                if (next < threshold) armed = false
                scope.launch { pull.snapTo(next) }
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.value <= 0f || asked) return Velocity.Zero
                if (armed) { armed = false; asked = true; refresh(); pull.animateTo(threshold * 0.8f, motion.settle()) }
                else pull.animateTo(0f, motion.settle())
                return available
            }
        }
    }
    val time = LocalAmbient.current
    Box(modifier.fillMaxSize().nestedScroll(connection)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = pull.value * 0.85f }) { content() }
        Box(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().graphicsLayer {
                val p = (pull.value / threshold).coerceIn(0f, 1f)
                alpha = p
                translationY = pull.value * 0.62f - 40.dp.toPx()
                rotationZ = if (asked) time.value * 260f % 360f else p * 200f
                scaleX = 0.5f + 0.5f * p
                scaleY = scaleX
            },
        ) { WeatherGlyph(0, true, size = 38.dp, animated = false) }
    }
}
