package app.sereno.weather.ui.skin

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Inked
import app.sereno.weather.design.LocalReveal
import app.sereno.weather.design.OnPanel
import app.sereno.weather.design.RevealState
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.hash
import app.sereno.weather.design.rememberReveal
import app.sereno.weather.design.reveal
import app.sereno.weather.design.scene.cut
import app.sereno.weather.design.scene.wash

/** Side margin for text that sits directly on the scene. */
val pageMargin: Dp
    @Composable get() = when (Sereno.style) {
        DesignStyle.Poster -> 18.dp
        DesignStyle.Phosphor -> 16.dp
        DesignStyle.Watercolour -> 24.dp
        else -> 22.dp
    }

/** Every scrolling screen: header on the scene, then content on its panels. */
@Composable
fun Page(
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    hero: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val covered = remember { mutableStateOf(false) }
    val bars = LocalBarInk.current
    val sky = Sereno.style.sheeted
    LaunchedEffect(covered.value, sky) { bars.value = sky && covered.value }
    DisposableEffect(Unit) { onDispose { bars.value = false } }
    val status = WindowInsets.statusBars.getTop(LocalDensity.current)
    Box(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Box(Modifier.statusBarsPadding().padding(horizontal = pageMargin).padding(top = 8.dp)) { header() }
        if (hero != null) hero() else Spacer(Modifier.height(18.dp))
        Sheet(Modifier.onGloballyPositioned { covered.value = it.positionInRoot().y < status * 0.6f }) {
            content()
            Spacer(Modifier.navigationBarsPadding().height(118.dp))
        }
    }
    // Scrolled text would otherwise run through the clock.
    val a = Sereno.atmosphere
    Box(
        Modifier.fillMaxWidth().height(with(LocalDensity.current) { status.toDp() }).drawBehind {
            if (if (sky) covered.value else scroll.value > 4) drawRect(if (sky) a.panel else a.skyTop, alpha = 0.95f)
        },
    )
    }
}

/** Set while light or dark content lies under the system bars instead of the scene. */
val LocalBarInk = staticCompositionLocalOf { mutableStateOf(false) }

/**
 * What the sections of a page lie on. Only the sky needs one: a single sheet that
 * slides up over it, rather than a stack of cards.
 */
@Composable
private fun Sheet(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (Sereno.style == DesignStyle.Sky) OnPanel {
        val a = Sereno.atmosphere
        Column(
            modifier
                .fillMaxWidth()
                .heightIn(min = LocalConfiguration.current.screenHeightDp.dp)
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(a.panel)
                .padding(top = 6.dp),
            content = content,
        )
    } else if (Sereno.style == DesignStyle.Watercolour) OnPanel {
        Column(modifier.fillMaxWidth().heightIn(min = LocalConfiguration.current.screenHeightDp.dp).washSheet(Sereno.atmosphere.panel).padding(top = 12.dp), content = content)
    } else Column(modifier.fillMaxWidth(), content = content)
}

/** Which way round a poster section is printed. Other languages ignore it. */
enum class Print { Plain, Inverted, Accent }

/**
 * A titled block of content, held the way the current language holds things.
 *
 * It also reveals itself on first sight, and hands its progress to whatever is
 * inside, so a chart starts drawing when its section arrives and not before.
 */
@Composable
fun Section(
    title: String?,
    modifier: Modifier = Modifier,
    print: Print = Print.Plain,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberReveal()
    CompositionLocalProvider(LocalReveal provides state.progress.asState()) {
        when (Sereno.style) {
            DesignStyle.Sky -> Column(modifier.fillMaxWidth().reveal(state).padding(horizontal = 22.dp).padding(top = 26.dp, bottom = 8.dp)) {
                if (title != null) { SectionLabel(title, trailing = trailing); Spacer(Modifier.height(14.dp)) }
                content()
            }
            DesignStyle.Papercut -> PaperSheet(title, trailing, modifier.reveal(state), content)
            DesignStyle.Poster -> {
                val base = Sereno.atmosphere
                val inked = when (print) {
                    Print.Plain -> base.onPanel()
                    Print.Inverted -> base.inverted()
                    Print.Accent -> base.copy(
                        skyTop = base.accent, skyMid = base.accent, skyLow = base.accent, panel = base.accent,
                        ink = bestInk(base.accent), panelInk = bestInk(base.accent), accent = bestInk(base.accent), isPanel = true,
                    )
                }
                Inked(inked) {
                    val a = Sereno.atmosphere
                    Column(modifier.fillMaxWidth().reveal(state).background(a.skyMid).padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 30.dp)) {
                        Box(Modifier.fillMaxWidth().height(7.dp).background(a.ink))
                        Spacer(Modifier.height(10.dp))
                        if (title != null) { SectionLabel(title, trailing = trailing); Spacer(Modifier.height(18.dp)) }
                        content()
                    }
                }
            }
            DesignStyle.Dials -> Module(title, trailing, modifier.reveal(state), content)
            DesignStyle.Phosphor -> TubeBox(title, trailing, state, modifier, content)
            DesignStyle.Watercolour -> WashSection(title, trailing, state, modifier.reveal(state), content)
            DesignStyle.Neon -> NeonSection(title, trailing, modifier.reveal(state), content)
            DesignStyle.Pixel -> PixelSection(title, trailing, modifier.reveal(state), content)
        }
    }
}

private fun bestInk(on: Color): Color {
    val l = 0.2126f * on.red + 0.7152f * on.green + 0.0722f * on.blue
    return if (l > 0.45f) Color(0xFF111111) else Color(0xFFFFFAF0)
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val type = Sereno.type
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        when (Sereno.style) {
            DesignStyle.Sky -> SText(text, Modifier.weight(1f).semantics { heading() }, style = type.headline)
            DesignStyle.Poster -> SText(text, Modifier.weight(1f).semantics { heading() }, style = type.title, maxLines = 2)
            DesignStyle.Dials -> SText(
                text.uppercase(), Modifier.weight(1f).semantics { heading() }, style = type.label, emphasis = 0.7f, maxLines = 1,
            )
            DesignStyle.Phosphor -> SText(text.uppercase(), Modifier.weight(1f).semantics { heading() }, style = type.label)
            DesignStyle.Pixel -> SText(text.uppercase(), Modifier.weight(1f).semantics { heading() }, style = type.label)
            else -> SText(text, Modifier.weight(1f).semantics { heading() }, style = type.label)
        }
        if (trailing != null) trailing()
    }
}

// --- Papercut ------------------------------------------------------------------

/** A rectangle cut out by hand: edges that wander by a couple of dp. */
internal fun handCut(size: Size, density: Float, seed: Int, wobble: Float = 2.2f): Path = Path().apply {
    val step = 34f * density
    val w = wobble * density
    var i = 0
    fun jitter() = (hash(seed * 97 + i++, 7) - 0.5f) * 2f * w
    moveTo(w + jitter(), w + jitter())
    var x = step
    while (x < size.width - step / 2) { lineTo(x, w + jitter()); x += step }
    lineTo(size.width - w + jitter(), w + jitter())
    var y = step
    while (y < size.height - step / 2) { lineTo(size.width - w + jitter(), y); y += step }
    lineTo(size.width - w + jitter(), size.height - w + jitter())
    x = size.width - step
    while (x > step / 2) { lineTo(x, size.height - w + jitter()); x -= step }
    lineTo(w + jitter(), size.height - w + jitter())
    y = size.height - step
    while (y > step / 2) { lineTo(w + jitter(), y); y -= step }
    close()
}

@Composable
private fun PaperSheet(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) = OnPanel {
    val a = Sereno.atmosphere
    val seed = remember(title) { title.hashCode() and 0xFFFF }
    Box(modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = if (title != null) 26.dp else 12.dp, bottom = 8.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val sheet = app.sereno.weather.design.scene.Cutout(handCut(size, density, seed), a.panel, 6f)
                    onDrawBehind { cut(sheet) }
                }
                .padding(horizontal = 20.dp)
                .padding(top = if (title != null) 36.dp else 20.dp, bottom = 22.dp),
            content = content,
        )
        if (title != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // A strip of coloured paper, stuck on crooked.
            Box(
                Modifier
                    .padding(start = 14.dp)
                    .graphicsLayer { translationY = -17f * density; rotationZ = -1.8f + (seed % 5) * 0.7f }
                    .drawWithCache {
                        val strip = app.sereno.weather.design.scene.Cutout(handCut(size, density, seed + 3, 1.3f), TAPE[seed % TAPE.size], 3f)
                        onDrawBehind { cut(strip) }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { SText(title, Modifier.semantics { heading() }, style = Sereno.type.label, color = Color(0xFFFFFDF5), maxLines = 1) }
            if (trailing != null) { Spacer(Modifier.weight(1f)); trailing(); Spacer(Modifier.width(16.dp)) }
        }
    }
}

private val TAPE = listOf(Color(0xFFC9432B), Color(0xFF2C7186), Color(0xFF9A5A12), Color(0xFF4E7A3C), Color(0xFF7A4683))

// --- Dials -----------------------------------------------------------------------

@Composable
private fun Module(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) {
    val a = Sereno.atmosphere
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .drawBehind { plate(a) }
            .padding(horizontal = 20.dp)
            .padding(top = 13.dp, bottom = 20.dp),
    ) {
        if (title != null) { SectionLabel(title, Modifier.padding(start = 8.dp), trailing); Spacer(Modifier.height(14.dp)) }
        content()
    }
}

/** A machined plate: bevelled edge, drop shadow in the gap, four screws. */
private fun DrawScope.plate(a: Atmosphere) {
    val r = CornerRadius(9f * density)
    val d = density
    drawRoundRect(Color.Black, Offset(0f, 2.2f * d), size, r, alpha = if (a.dark) 0.5f else 0.16f)
    drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(a.skyTop, a.skyMid)), cornerRadius = r)
    drawRoundRect(Color.White, Offset(0.7f * d, 0.7f * d), Size(size.width - 1.4f * d, size.height - 1.4f * d), r, Stroke(1f * d), alpha = if (a.dark) 0.09f else 0.8f)
    drawRoundRect(Color.Black, Offset.Zero, size, r, Stroke(0.8f * d), alpha = if (a.dark) 0.65f else 0.2f)
    val m = 11f * d
    listOf(Offset(m, m), Offset(size.width - m, m), Offset(m, size.height - m), Offset(size.width - m, size.height - m))
        .forEachIndexed { i, c -> screw(c, 3.6f * d, 20f + i * 47f, a) }
}

internal fun DrawScope.screw(c: Offset, r: Float, angle: Float, a: Atmosphere) {
    drawCircle(Color.Black, r * 1.28f, c, alpha = if (a.dark) 0.5f else 0.22f)
    drawCircle(
        androidx.compose.ui.graphics.Brush.linearGradient(
            if (a.dark) listOf(Color(0xFF6B6F73), Color(0xFF2E3134)) else listOf(Color(0xFFFFFFFF), Color(0xFFA9A498)),
            c - Offset(r, r), c + Offset(r, r),
        ), r, c,
    )
    rotate(angle, c) { drawLine(Color.Black, c - Offset(r * 0.72f, 0f), c + Offset(r * 0.72f, 0f), r * 0.32f, StrokeCap.Butt, alpha = 0.6f) }
}

// --- Phosphor ---------------------------------------------------------------------

@Composable
private fun TubeBox(
    title: String?, trailing: (@Composable RowScope.() -> Unit)?, seen: RevealState, modifier: Modifier, content: @Composable ColumnScope.() -> Unit,
) {
    val a = Sereno.atmosphere
    Column(
            modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 9.dp)
                .reveal(seen)
                .drawWithContent {
                    val p = seen.progress.value
                    val line = 20f * density
                    val shown = if (p >= 1f) size.height else (kotlin.math.floor(p * size.height / line) * line)
                    clipRect(bottom = shown) {
                        // Frame first, so the title interrupts it instead of being struck through.
                        val y = 10f * density
                        drawRect(a.skyMid, Offset(0f, y), Size(size.width, size.height - y))
                        val s = Stroke(1.3f * density)
                        drawRect(a.ink, Offset(0f, y), Size(size.width, size.height - y), style = s, alpha = 0.75f)
                        this@drawWithContent.drawContent()
                    }
                    if (p < 1f) drawRect(a.ink, Offset(0f, shown), Size(size.width, 3f * density))
                }
                .padding(horizontal = 14.dp)
                .padding(bottom = 16.dp),
        ) {
            if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
                SText(
                    " ${title.uppercase()} ",
                    Modifier.background(a.skyMid).semantics { heading() },
                    style = Sereno.type.label,
                )
                if (trailing != null) { Spacer(Modifier.weight(1f)); Row(Modifier.background(a.skyMid)) { trailing() } }
            } else Spacer(Modifier.height(10.dp))
            Spacer(Modifier.height(10.dp))
            content()
        }
}

// --- Rules ------------------------------------------------------------------------

@Composable
fun Rule(modifier: Modifier = Modifier) {
    val a = Sereno.atmosphere
    val style = Sereno.style
    Box(
        modifier
            .fillMaxWidth()
            .height(if (style == DesignStyle.Poster) 2.dp else 1.5.dp)
            .drawBehind {
                val y = size.height / 2
                val d = density
                fun line(colour: Color, at: Float, width: Float, alpha: Float, effect: PathEffect? = null) =
                    drawLine(colour, Offset(0f, at), Offset(size.width, at), width, pathEffect = effect, alpha = alpha)
                when (style) {
                    DesignStyle.Sky -> line(a.ink, y, 0.7f * d, 0.13f)
                    DesignStyle.Papercut -> line(a.ink, y, 1.3f * d, 0.3f, PathEffect.dashPathEffect(floatArrayOf(5f * d, 4f * d)))
                    DesignStyle.Poster -> line(a.ink, y, 2f * d, 1f)
                    DesignStyle.Dials -> {
                        line(Color.Black, y - 0.5f * d, 0.8f * d, if (a.dark) 0.6f else 0.16f)
                        line(Color.White, y + 0.4f * d, 0.8f * d, if (a.dark) 0.07f else 0.8f)
                    }
                    DesignStyle.Watercolour -> wash(app.sereno.weather.design.scene.Pigment.strokes[1], a.ink, androidx.compose.ui.geometry.Rect(0f, y - 1.6f * d, size.width, y + 1.6f * d), 0.4f)
                    DesignStyle.Neon -> { line(a.second, y, 3.5f * d, 0.12f); line(a.second, y, 1f * d, 0.55f) }
                    DesignStyle.Pixel -> line(a.ink, y, 3f * d, 0.35f, PathEffect.dashPathEffect(floatArrayOf(3f * d, 3f * d)))
                    DesignStyle.Phosphor -> line(a.ink, y, 1.2f * d, 0.4f, PathEffect.dashPathEffect(floatArrayOf(6f * d, 5f * d)))
                }
            },
    )
}
