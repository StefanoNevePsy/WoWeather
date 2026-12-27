package app.sereno.weather.ui.skin

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.sereno.weather.design.Sereno
import kotlin.math.hypot
import kotlinx.coroutines.launch

/**
 * Changes design language by opening a hole in the old one.
 *
 * The screen as it was is kept as a picture; the new interface is already live
 * underneath and is uncovered from the point that was touched.
 */
@Composable
fun StyleSwitchHost(modifier: Modifier = Modifier, content: @Composable (change: (Offset, () -> Unit) -> Unit) -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val motion = Sereno.motion
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var from by remember { mutableStateOf(Offset.Zero) }
    val opening = remember { Animatable(0f) }
    Box(
        modifier.fillMaxSize().drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
            old?.let { picture ->
                val reach = maxOf(
                    hypot(from.x, from.y), hypot(size.width - from.x, from.y),
                    hypot(from.x, size.height - from.y), hypot(size.width - from.x, size.height - from.y),
                )
                val hole = Path().apply { addOval(Rect(from, reach * opening.value)) }
                clipPath(hole, ClipOp.Difference) { drawImage(picture) }
            }
        },
    ) {
        content { at, change ->
            if (motion.reduceMotion || old != null) { change(); return@content }
            scope.launch {
                old = runCatching { layer.toImageBitmap() }.getOrNull()
                from = at
                opening.snapTo(0f)
                change()
                // Long enough for the new language to have composed its first frame.
                kotlinx.coroutines.delay(90)
                opening.animateTo(1f, androidx.compose.animation.core.tween(720, easing = motion.easeInOut))
                old = null
            }
        }
    }
}
