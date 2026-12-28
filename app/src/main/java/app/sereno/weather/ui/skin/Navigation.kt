package app.sereno.weather.ui.skin

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.OnPanel
import app.sereno.weather.design.Pressable
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.scene.cut

class NavItem(val label: String, val glyph: Glyph)

/** The bottom bar. Every version is opaque: content passes behind it, never through it. */
@Composable
fun NavBar(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) = OnPanel { CapTextSize(1.12f) {
    when (Sereno.style) {
        DesignStyle.Sky -> SkyNav(items, selected, onSelect, modifier)
        DesignStyle.Papercut -> PaperNav(items, selected, onSelect, modifier)
        DesignStyle.Poster -> PosterNav(items, selected, onSelect, modifier)
        DesignStyle.Dials -> DialNav(items, selected, onSelect, modifier)
        DesignStyle.Phosphor -> PhosphorNav(items, selected, onSelect, modifier)
        DesignStyle.Watercolour -> WashNav(items, selected, onSelect, modifier)
        DesignStyle.Neon -> NeonNav(items, selected, onSelect, modifier)
        DesignStyle.Pixel -> PixelNav(items, selected, onSelect, modifier)
    }
} }

/** For the few places with no room to grow, such as four tabs side by side. */
@Composable
internal fun CapTextSize(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(max)), content = content)
}

@Composable
internal fun Item(item: NavItem, on: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) =
    Pressable(
        onClick,
        modifier.semantics { contentDescription = item.label; this.selected = on; role = Role.Tab },
        contentAlignment = Alignment.Center, pressScale = 0.97f,
    ) { content() }

@Composable
private fun SkyNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    BoxWithConstraints(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp)
            .fillMaxWidth()
            .drawBehind {
                for (i in 1..4) drawRoundRect(Color.Black, Offset(0f, i * 1.6f * density), size, CornerRadius(size.height / 2), alpha = 0.035f)
            }
            .clip(RoundedCornerShape(50))
            .background(if (a.dark) Color(0xFF1E293B) else Color(0xFFFFFFFF))
            .padding(6.dp),
    ) {
        val slot = maxWidth / items.size
        val x by animateDpAsState(slot * selected, Sereno.motion.settle(), label = "nav")
        Box(Modifier.offset(x = x).width(slot).height(50.dp).clip(RoundedCornerShape(50)).background(a.accent.copy(alpha = if (a.dark) 0.22f else 0.13f)))
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                Item(item, on, { onSelect(i) }, Modifier.weight(1f).height(50.dp)) {
                    val lift by animateFloatAsState(if (on) 1f else 0f, Sereno.motion.settle(), label = "lift")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SGlyph(
                            item.glyph, Modifier.graphicsLayer { translationY = -2f * density * lift; val s = 1f + 0.1f * lift; scaleX = s; scaleY = s },
                            size = 20.dp, tint = if (on) a.accent else a.ink, emphasis = if (on) 1f else 0.6f,
                        )
                        SText(item.label, style = Sereno.type.dataSmall, color = if (on) a.accent else Color.Unspecified, emphasis = if (on) 1f else 0.6f, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** File dividers: the open one stands taller than the rest. */
@Composable
private fun PaperNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    val tabs = listOf(Color(0xFFC9432B), Color(0xFF2C7186), Color(0xFF9A5A12), Color(0xFF4E7A3C))
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(74.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                val rise by animateFloatAsState(if (on) 1f else 0f, Sereno.motion.settle(), label = "tab")
                Item(item, on, { onSelect(i) }, Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .graphicsLayer { translationY = (1f - rise) * 9f * density }
                            .drawWithCache {
                                val tab = app.sereno.weather.design.scene.Cutout(handCut(Size(size.width, size.height + 60f * density), density, i + 11, 1.4f), tabs[i % tabs.size], 5f)
                                onDrawBehind { cut(tab) }
                            }
                            .padding(top = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SGlyph(item.glyph, size = 19.dp, tint = Color(0xFFFFFDF5), emphasis = 1f)
                        SText(item.label, style = Sereno.type.bodyStrong, color = Color(0xFFFFFDF5), maxLines = 1)
                    }
                }
            }
        }
        // The folder's front edge covers the tab roots and the system bar.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .drawWithCache {
                    val edge = app.sereno.weather.design.scene.Cutout(handCut(Size(size.width + 40f, size.height + 40f), density, 5, 1.2f), a.panel, 5f)
                    onDrawBehind { cut(edge) }
                }
                .navigationBarsPadding()
                .height(12.dp),
        )
    }
}

@Composable
private fun PosterNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    Column(modifier.fillMaxWidth().background(a.ink)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp)) {
            val slot = maxWidth / items.size
            val x by animateDpAsState(slot * selected, Sereno.motion.settle(), label = "nav")
            Box(Modifier.offset(x = x).width(slot).fillMaxHeight().background(a.accent))
            Row(Modifier.fillMaxWidth()) {
                items.forEachIndexed { i, item ->
                    Item(item, i == selected, { onSelect(i) }, Modifier.weight(1f).fillMaxHeight()) {
                        SText(
                            item.label, style = Sereno.type.headline, maxLines = 1,
                            color = if (i == selected) (if (luminance(a.accent) > 0.45f) Color(0xFF111111) else Color(0xFFFFFAF0)) else a.skyMid,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

internal fun luminance(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

/** Latching push-buttons with a lamp in each. */
@Composable
private fun DialNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    Column(
        modifier.fillMaxWidth().background(if (a.dark) Color(0xFF101214) else Color(0xFFCBC6BA)).padding(horizontal = 10.dp).padding(top = 9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                val press by animateFloatAsState(if (on) 1f else 0f, Sereno.motion.track(), label = "key")
                Item(item, on, { onSelect(i) }, Modifier.weight(1f).height(56.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .drawBehind {
                                val r = CornerRadius(5f * density)
                                val sunk = press * 3f * density
                                drawRoundRect(Color.Black, cornerRadius = r, alpha = 0.55f)
                                val top = if (a.dark) listOf(Color(0xFF44484C), Color(0xFF26292C)) else listOf(Color(0xFFFDFBF6), Color(0xFFDDD8CC))
                                drawRoundRect(Brush.verticalGradient(if (press > 0.5f) top.reversed() else top), Offset(0f, sunk), Size(size.width, size.height - 4f * density), r)
                                val lamp = Size(size.width * 0.42f, 3.5f * density)
                                val at = Offset((size.width - lamp.width) / 2, 7f * density + sunk)
                                drawRoundRect(if (a.dark) Color(0xFF15100B) else Color(0xFFA39D90), at, lamp, CornerRadius(2f * density))
                                drawRoundRect(a.accent, at, lamp, CornerRadius(2f * density), alpha = press)
                                if (press > 0f) drawCircle(Brush.radialGradient(listOf(a.accent.copy(alpha = 0.35f * press), Color.Transparent), at + Offset(lamp.width / 2, 0f), size.width * 0.5f), size.width * 0.5f, at + Offset(lamp.width / 2, 0f))
                            }
                            .graphicsLayer { translationY = press * 3f * density },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Spacer(Modifier.height(5.dp))
                        SGlyph(item.glyph, size = 17.dp, tint = a.ink, emphasis = if (on) 1f else 0.7f)
                        Spacer(Modifier.height(2.dp))
                        SText(item.label.uppercase(), style = Sereno.type.label, color = a.ink, emphasis = if (on) 1f else 0.7f, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(9.dp))
    }
}

/** The function-key legend along the bottom of the screen. */
@Composable
private fun PhosphorNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val a = Sereno.atmosphere
    Column(modifier.fillMaxWidth().background(a.skyMid)) {
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(a.ink))
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, item ->
                val on = i == selected
                Item(item, on, { onSelect(i) }, Modifier.weight(1f).height(50.dp).background(if (on) a.ink else a.skyMid)) {
                    SText("F${i + 1} ${item.label.uppercase()}", style = Sereno.type.label, color = if (on) a.skyMid else a.ink, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
