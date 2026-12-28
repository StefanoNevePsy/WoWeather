package app.sereno.weather.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sereno.weather.data.net.Http
import app.sereno.weather.data.provider.RadarDpcProvider
import app.sereno.weather.design.Atmosphere
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.LocalAmbient
import app.sereno.weather.design.OnPanel
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.fract
import app.sereno.weather.design.scene.cut
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.components.IconAction
import app.sereno.weather.ui.components.SegmentedControl
import app.sereno.weather.ui.skin.handCut
import app.sereno.weather.ui.skin.pixelFrame
import app.sereno.weather.ui.skin.tube
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

/** At this level a pixel is under a kilometre, already finer than what the satellite sees. */
private const val SATELLITE_ZOOM = 6

enum class MapLayer { Radar, Satellite, Lightning, Forecast }

/**
 * The map: what is falling now, seen from the ground and from orbit, and what the
 * models expect next. Observation and forecast are separate layers on purpose;
 * blending them would make it impossible to tell which one you are looking at.
 */
@OptIn(FlowPreview::class)
@Composable
fun MapScreen(
    state: AppState,
    formatter: Formatter,
    http: Http,
    radar: RadarDpcProvider,
    nowEpoch: Long,
    modifier: Modifier = Modifier,
) {
    val copy = state.copy
    val a = Sereno.atmosphere
    val motion = Sereno.motion
    val scope = rememberCoroutineScope()
    val place = state.selectedPlace

    var layer by rememberSaveable { mutableStateOf(MapLayer.Radar) }
    var metric by rememberSaveable { mutableStateOf(FieldMetric.Precipitation) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var camera by remember(place?.id) { mutableStateOf(MapCamera(place?.coordinates ?: Coordinates(42.2, 12.6), if (place == null) 6.4 else 8.4)) }
    var attempt by remember { mutableIntStateOf(0) }

    val dark = a.panelDark
    val ink = a.panelInk.toArgb()
    val mono = a.style == DesignStyle.Phosphor
    val colour: (Float) -> Int = remember(mono, if (mono) ink else 0) { { v -> if (mono) FieldPalette.mono(v, ink) else FieldPalette.colorFor(FieldMetric.Precipitation, v) } }

    val basemap = remember(http, dark, attempt) { TileSource(http, scope, opaque = true) { TileUrls.basemap(it, dark) } }
    val national = remember(radar) { NationalRadar(radar) }
    val world = remember(http) { WorldRadar(http, scope) }
    val abroad = !RadarDpcProvider.covers(camera.center)

    // Satellite images appear about 25 minutes after the scan.
    val newest = (nowEpoch - 35 * 60) / 600 * 600
    val scans = remember(newest) { (5 downTo 0).map { newest - it * 600 } }
    val orbit = remember(http) { Orbit(http, scope) }
    remember(newest, attempt) { orbit.keep(scans, retry = attempt); attempt }
    val clouds = orbit.clouds
    val flashes = orbit.flashes
    val infrared = orbit.infrared.getValue(newest)

    LaunchedEffect(layer, abroad, if (mono) ink else 0, attempt, nowEpoch / 300) {
        if (layer == MapLayer.Radar) if (abroad) world.load() else national.load(if (mono) ink else 0, colour)
    }

    val fields = remember(http) { WeatherFieldSource(http) }
    var forecast by remember { mutableStateOf<Map<FieldMetric, WeatherField>?>(null) }
    val field = forecast?.get(metric)
    var fieldFailed by remember { mutableStateOf(false) }
    var fieldPicture by remember { mutableStateOf<ImageBitmap?>(null) }

    // The forecast grid is a heavy request, so it happens only while its layer is
    // open and only once the map has stopped moving.
    LaunchedEffect(layer, viewport, attempt) {
        if (layer != MapLayer.Forecast || viewport.width == 0) return@LaunchedEffect
        snapshotFlow { camera }.debounce(600).collect { view ->
            val bounds = view.bounds(viewport.width.toFloat(), viewport.height.toFloat())
            val had = forecast?.values?.first()
            if (had != null && had.bounds.serves(bounds) && nowEpoch - had.startEpoch < 7200) return@collect
            val answer = fields.fetch(bounds.padded(0.3))
            fieldFailed = answer == null && forecast == null
            if (answer != null) forecast = answer
        }
    }

    val times: List<Long> = when (layer) {
        MapLayer.Radar -> if (abroad) world.frames.map { it.first } else national.epochs
        MapLayer.Satellite, MapLayer.Lightning -> scans
        MapLayer.Forecast -> field?.let { f -> (0 until f.hourCount).map { f.startEpoch + it * 3600 }.filter { it > nowEpoch - 3600 } }.orEmpty()
    }
    // Null means "the present end": the newest frame, or the first forecast hour.
    var chosen by remember(layer, abroad) { mutableStateOf<Int?>(null) }
    var playing by remember(layer) { mutableStateOf(false) }
    val index = (chosen ?: if (layer == MapLayer.Forecast) 0 else times.lastIndex).coerceIn(0, times.lastIndex.coerceAtLeast(0))
    val time = times.getOrNull(index)

    val level = when {
        layer == MapLayer.Radar -> sharpLevel(camera, 512, WorldRadar.MAX_ZOOM)
        else -> sharpLevel(camera, 512, SATELLITE_ZOOM)
    }
    /** Whether the frame at a position can be shown whole; asking also sends for it. */
    val ready = androidx.compose.runtime.rememberUpdatedState { i: Int ->
        val at = times.getOrNull(i)
        fun whole(source: TileSource?): Boolean {
            if (source == null) return true
            val keys = visibleTiles(camera, viewport.width.toFloat(), viewport.height.toFloat(), level).map { it.first }
            source.visible = keys.toSet()
            keys.forEach { source.tile(it) }
            return source.holds(keys)
        }
        when (layer) {
            MapLayer.Radar -> if (abroad) whole(world.frames.getOrNull(i)?.second) else at == null || national.picture(at) != null
            MapLayer.Satellite -> whole(clouds[at])
            MapLayer.Lightning -> whole(flashes[at])
            MapLayer.Forecast -> true
        }
    }
    LaunchedEffect(playing, times.size) {
        if (!playing || times.size < 2) return@LaunchedEffect
        while (true) {
            // It lingers on the last frame, which is the one that matters.
            delay(if (index == times.lastIndex && chosen == null) 200 else if ((chosen ?: 0) >= times.lastIndex) 1300 else 380)
            val next = ((chosen ?: times.lastIndex) + 1) % times.size
            // It waits for a frame still on its way instead of showing a hole.
            var patience = 12
            while (patience-- > 0 && !ready.value(next)) delay(150)
            chosen = next
        }
    }

    LaunchedEffect(field, metric, time, layer) {
        val f = field ?: return@LaunchedEffect
        if (layer == MapLayer.Forecast && time != null) fieldPicture = renderField(f, ((time - f.startEpoch) / 3600).toInt())
    }

    val measurer = rememberTextMeasurer(128)
    val beat = LocalAmbient.current
    val filter = remember(a.style, a.panel, dark) { tint(a, dark) }
    val paleNames = dark || (layer == MapLayer.Satellite && clouds.values.any { it.health == LayerHealth.Ok })
    val cityStyle = Sereno.type.caption.copy(
        color = if (paleNames) Color.White else Color(0xFF14110F),
        shadow = Shadow(if (paleNames) Color.Black else Color.White, blurRadius = 7f),
    ).let { if (mono) { if (layer == MapLayer.Satellite) it else it.copy(color = a.panelInk) } else it }
    val water = mapTones(a, dark).first

    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { viewport = it }
                .semantics { contentDescription = "${layerName(layer, copy)}. ${place?.name.orEmpty()}" }
                .pointerInput(place?.id) {
                    detectTransformGestures { focus, pan, zoom, _ ->
                        var next = camera.panBy(pan)
                        if (zoom != 1f) next = next.zoomBy(zoom, focus, size.width.toFloat(), size.height.toFloat())
                        camera = next
                    }
                }
                .pointerInput(place?.id) {
                    detectTapGestures(onDoubleTap = { at ->
                        scope.launch {
                            val from = camera
                            val step = Animatable(0f)
                            step.animateTo(1f, motion.page()) { camera = from.zoomBy(Math.pow(2.0, value.toDouble()).toFloat(), at, size.width.toFloat(), size.height.toFloat()) }
                        }
                    })
                },
        ) {
            drawRect(water)
            drawTiles(basemap, camera, sharpLevel(camera, density = density), filter, sharp = true)
            if (layer == MapLayer.Satellite) time?.let { t ->
                // Pictures already here stay on screen until this one has arrived.
                (scans.filter { it > t }.asReversed() + scans.filter { it < t }).forEach { drawTiles(clouds.getValue(it), camera, level, held = true) }
                drawTiles(clouds.getValue(t), camera, level)
            }
            when (layer) {
                MapLayer.Radar -> if (abroad) {
                    // Until a frame has arrived whole, the closest one that has stays up.
                    val keys = visibleTiles(camera, size.width, size.height, level).map { it.first }
                    val wanted = world.frames.getOrNull(index)?.second
                    if (wanted != null) {
                        val stand = if (wanted.holds(keys)) null else world.frames.indices.sortedBy { abs(it - index) }.map { world.frames[it].second }.firstOrNull { it !== wanted && it.holds(keys) }
                        drawTiles(wanted, camera, level, alpha = if (stand == null) 0.85f else 0f)
                        if (stand != null) drawTiles(stand, camera, level, alpha = 0.85f, held = true)
                    }
                } else national.bounds?.let { b ->
                    val picture = time?.let(national::nearest)
                    if (picture != null) drawOver(picture, b, camera, if (mono) FilterQuality.None else FilterQuality.Medium)
                }
                MapLayer.Lightning -> {
                    drawTiles(infrared, camera, level, alpha = 0.4f)
                    // The last hour of flashes, the oldest faintest.
                    scans.forEachIndexed { i, t -> if (i <= index) drawTiles(flashes.getValue(t), camera, level, alpha = (1f - (index - i) * 0.17f).coerceAtLeast(0.15f)) }
                }
                MapLayer.Forecast -> field?.let { f -> fieldPicture?.let { drawOver(it, f.bounds, camera, FilterQuality.High) } }
                MapLayer.Satellite -> Unit
            }

            // Names, most important first; one that would touch another is left out.
            val taken = mutableListOf<Rect>()
            val here = place?.let { camera.project(it.coordinates, size.width, size.height) }
            here?.let { taken += Rect(it, 18.dp.toPx()) }
            Cities.asSequence().filter { it.rank <= camera.zoom + 0.6 }.sortedBy { it.rank }.forEach { c ->
                val at = camera.project(Coordinates(c.lat, c.lon), size.width, size.height)
                if (at.x < 0 || at.y < 0 || at.x > size.width || at.y > size.height) return@forEach
                val text = measurer.measure(if (mono) c.name.uppercase() else c.name, cityStyle, maxLines = 1, softWrap = false)
                val box = Rect(Offset(at.x + 6.dp.toPx(), at.y - text.size.height / 2f), Size(text.size.width.toFloat(), text.size.height.toFloat()))
                if (taken.any { it.inflate(4.dp.toPx()).overlaps(box) }) return@forEach
                taken += box
                drawCircle(cityStyle.color, 2.dp.toPx(), at)
                drawText(text, topLeft = box.topLeft)
            }
        }
        // The beating marker has a canvas of its own, so that it does not make the whole map draw again.
        if (place != null) Canvas(Modifier.fillMaxSize()) {
            val here = camera.project(place.coordinates, size.width, size.height)
            val p = if (motion.ambientEnabled) fract(beat.value * 0.5f) else 0.35f
            drawCircle(a.panelAccent, (9f + 20f * p) * density, here, alpha = (1f - p) * 0.7f, style = Stroke(2.4f * density))
            drawCircle(Color.White, 8f * density, here)
            drawCircle(a.panelAccent, 5.5f * density, here)
        }

        OnPanel {
            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth().plate(1).padding(10.dp)) {
                SegmentedControl(MapLayer.entries, layer, { layerName(it, copy) }, { picked ->
                    layer = picked
                    // From orbit a province is a handful of pixels: step back to where weather systems have a shape.
                    if ((picked == MapLayer.Satellite || picked == MapLayer.Lightning) && camera.zoom > 6.4) scope.launch {
                        val from = camera
                        Animatable(0f).animateTo(1f, motion.page()) { camera = from.copy(zoom = from.zoom + (6.0 - from.zoom) * value) }
                    }
                }, height = 40.dp)
                if (layer == MapLayer.Forecast) {
                    Spacer(Modifier.height(8.dp))
                    SegmentedControl(FieldMetric.entries, metric, { metricName(it, copy) }, { metric = it }, height = 36.dp)
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp)
                    .padding(bottom = if (Sereno.style == DesignStyle.Sky) 90.dp else 78.dp).fillMaxWidth().plate(2).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                val failing = when (layer) {
                    MapLayer.Radar -> if (abroad) world.failed else national.failed
                    MapLayer.Satellite -> clouds.values.last().health == LayerHealth.Failing
                    MapLayer.Lightning -> flashes.values.last().health == LayerHealth.Failing
                    MapLayer.Forecast -> fieldFailed
                }
                val waiting = when (layer) {
                    MapLayer.Radar -> !abroad && time != null && times.none { national.picture(it) != null }
                    MapLayer.Satellite -> clouds.values.all { it.health == LayerHealth.Loading }
                    MapLayer.Lightning -> flashes.values.all { it.health == LayerHealth.Loading }
                    MapLayer.Forecast -> false
                }
                val dry = layer == MapLayer.Radar && !abroad && time != null && viewport.width > 0 &&
                    national.rainIn(camera.bounds(viewport.width.toFloat(), viewport.height.toFloat()), time) == false
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (failing) IconAction(Glyph.Refresh, copy.retry, { attempt++ })
                    else IconAction(if (playing) Glyph.Pause else Glyph.Play, if (playing) copy.pause else copy.play, { playing = !playing })
                    Column(Modifier.weight(1f)) {
                        SText(
                            when {
                                failing -> copy.t("Il servizio non risponde", "The service is not responding")
                                time == null || waiting -> copy.loading
                                else -> "${formatter.weekdayShort(time)} ${formatter.time(time)}"
                            },
                            style = Sereno.type.data, maxLines = 1,
                        )
                        if (!failing && !waiting) SText(
                            when {
                                time == null -> " "
                                layer == MapLayer.Forecast -> copy.t("Previsione dei modelli", "Model forecast")
                                dry -> copy.t("Nessuna pioggia nell'area inquadrata", "No rain in the area shown")
                                nowEpoch - time < 90 -> copy.now
                                else -> copy.t("Osservato ${(nowEpoch - time) / 60} min fa", "Observed ${(nowEpoch - time) / 60} min ago")
                            },
                            style = Sereno.type.caption, emphasis = 0.65f, maxLines = 1,
                        )
                    }
                    if (place != null) IconAction(Glyph.Locate, copy.t("Torna a ${place.name}", "Back to ${place.name}"), {
                        scope.launch {
                            val from = camera
                            val step = Animatable(0f)
                            step.animateTo(1f, motion.page()) {
                                camera = MapCamera(
                                    Coordinates(
                                        from.center.latitude + (place.coordinates.latitude - from.center.latitude) * value,
                                        from.center.longitude + (place.coordinates.longitude - from.center.longitude) * value,
                                    ), from.zoom + (8.4 - from.zoom) * value,
                                )
                            }
                        }
                    })
                }
                if (times.size > 1) Timeline(times.size, index) { playing = false; chosen = it }
                val legend = when (layer) {
                    MapLayer.Radar -> if (abroad) null else FieldMetric.Precipitation
                    MapLayer.Forecast -> metric
                    else -> null
                }
                if (legend != null) Legend(legend, if (layer == MapLayer.Radar) colour else { v -> FieldPalette.colorFor(legend, v) })
                SText(
                    when (layer) {
                        MapLayer.Radar -> if (abroad) "RainViewer" else "Radar-DPC (CC BY-SA)"
                        MapLayer.Satellite, MapLayer.Lightning -> "EUMETSAT, Meteosat"
                        MapLayer.Forecast -> "Open-Meteo"
                    } + if (layer == MapLayer.Satellite) "" else ". Esri, OpenStreetMap" + if (basemap.health == LayerHealth.Failing) copy.t(" (mappa di base assente)", " (base map missing)") else "",
                    Modifier.padding(top = 4.dp), style = Sereno.type.caption, emphasis = 0.55f, maxLines = 1,
                )
            }
        }
    }
}

/** The last hour from Meteosat. Scans still in the hour keep their pictures when a new one appears. */
private class Orbit(private val http: Http, private val scope: CoroutineScope) {
    private val gate = Semaphore(6)
    private var attempt = 0
    val clouds = mutableMapOf<Long, TileSource>()
    val flashes = mutableMapOf<Long, TileSource>()
    val infrared = mutableMapOf<Long, TileSource>()

    fun keep(scans: List<Long>, retry: Int) {
        if (retry != attempt) { attempt = retry; clouds.clear(); flashes.clear(); infrared.clear() }
        listOf(clouds, flashes, infrared).forEach { it.keys.retainAll(scans.toSet()) }
        scans.forEach { t ->
            clouds.getOrPut(t) { TileSource(http, scope, gate, opaque = true) { TileUrls.eumetsat("mtg_fd:rgb_geocolour", t, it) } }
            flashes.getOrPut(t) { TileSource(http, scope, gate) { TileUrls.eumetsat("mtg_fd:li_afa", t, it, transparent = true) } }
        }
        infrared.getOrPut(scans.last()) { TileSource(http, scope, gate, opaque = true) { TileUrls.eumetsat("mtg_fd:ir105_hrfi", scans.last(), it) } }
    }
}

/** Water and land for this language, in that order. */
private fun mapTones(a: Atmosphere, dark: Boolean): Pair<Color, Color> = when (a.style) {
    DesignStyle.Sky -> if (dark) Color(0xFF0E1A2B) to Color(0xFF24344B) else Color(0xFFB9D7EA) to Color(0xFFF4F3EC)
    DesignStyle.Papercut -> if (dark) Color(0xFF1C2A52) to Color(0xFF4A4C7A) else Color(0xFF9CCBCB) to Color(0xFFF8E9C9)
    DesignStyle.Poster -> if (dark) Color(0xFF111111) to Color(0xFF3A3A38) else Color(0xFFE2DDCF) to Color(0xFFFFFDF6)
    DesignStyle.Dials -> if (dark) Color(0xFF0B0D0E) to Color(0xFF2A2E30) else Color(0xFFC9C5B8) to Color(0xFFF1EDE3)
    DesignStyle.Watercolour -> if (dark) Color(0xFF1A2A50) to Color(0xFF46557A) else Color(0xFFA9CFE0) to Color(0xFFFAF4E4)
    DesignStyle.Neon -> Color(0xFF07051A) to Color(0xFF2C2350)
    DesignStyle.Pixel -> if (dark) Color(0xFF16164A) to Color(0xFF3E4A8A) else Color(0xFF6CB8F0) to Color(0xFFDCF0B0)
    DesignStyle.Phosphor -> a.panel to app.sereno.weather.design.lerpColor(a.panel, a.panelInk, 0.24f)
}

/** Recolours the grey basemap: its water tone becomes ours, its land tone becomes ours. */
private fun tint(a: Atmosphere, dark: Boolean): ColorFilter {
    val (water, land) = mapTones(a, dark)
    val low = if (dark) 35f else 208f
    val high = if (dark) 65f else 239f
    fun row(from: Float, to: Float): FloatArray {
        val gain = (to - from) * 255f / (high - low)
        val third = gain / 3f
        return floatArrayOf(third, third, third, 0f, from * 255f - gain * low)
    }
    return ColorFilter.colorMatrix(ColorMatrix(row(water.red, land.red) + row(water.green, land.green) + row(water.blue, land.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

private fun DrawScope.drawTiles(source: TileSource, camera: MapCamera, level: Int, filter: ColorFilter? = null, alpha: Float = 1f, sharp: Boolean = false, held: Boolean = false) {
    val side = tileScreenSize(camera, level)
    val visible = visibleTiles(camera, size.width, size.height, level)
    if (!held) source.visible = visible.mapTo(HashSet()) { it.first }
    if (sharp) {
        // Coarser tiles already in memory stand in while the sharp ones load.
        for (back in 3 downTo 1) if (level - back >= 2) {
            val big = tileScreenSize(camera, level - back)
            visibleTiles(camera, size.width, size.height, level - back).forEach { (key, at) -> source.peek(key)?.let { put(it, at, big, filter, alpha) } }
        }
    }
    visible.forEach { (key, at) -> (if (held) source.peek(key) else source.tile(key))?.let { put(it, at, side, filter, alpha) } }
}

private fun DrawScope.put(image: ImageBitmap, at: Offset, side: Float, filter: ColorFilter?, alpha: Float) {
    val x = at.x.roundToInt()
    val y = at.y.roundToInt()
    drawImage(
        image, dstOffset = IntOffset(x, y), dstSize = IntSize((at.x + side).roundToInt() - x, (at.y + side).roundToInt() - y),
        filterQuality = FilterQuality.Medium, colorFilter = filter, alpha = alpha,
    )
}

private fun DrawScope.drawOver(image: ImageBitmap, bounds: GeoBounds, camera: MapCamera, quality: FilterQuality) {
    val a = camera.project(Coordinates(bounds.north, bounds.west), size.width, size.height)
    val b = camera.project(Coordinates(bounds.south, bounds.east), size.width, size.height)
    if (b.x - a.x < 1 || b.y - a.y < 1) return
    drawImage(
        image, dstOffset = IntOffset(a.x.roundToInt(), a.y.roundToInt()),
        dstSize = IntSize((b.x - a.x).roundToInt(), (b.y - a.y).roundToInt()), filterQuality = quality,
    )
}

/** An opaque plate holding the map's controls, in the current language's material. */
@Composable
private fun Modifier.plate(seed: Int): Modifier {
    val a = Sereno.atmosphere
    return drawWithCache {
        val sheet = if (a.style == DesignStyle.Papercut) app.sereno.weather.design.scene.Cutout(handCut(size, density, seed + 70, 1.6f), a.panel, 6f) else null
        onDrawBehind {
            val d = density
            when (a.style) {
                DesignStyle.Papercut -> cut(sheet!!)
                DesignStyle.Poster -> { drawRect(a.skyMid); drawRect(a.ink, style = Stroke(3 * d)) }
                DesignStyle.Pixel -> pixelFrame(a.panel, app.sereno.weather.ui.skin.PixelLine, if (a.dark) Color(0xFF6A68C8) else Color.White)
                DesignStyle.Neon -> { drawRoundRect(a.panel, cornerRadius = CornerRadius(16 * d)); tube(if (seed == 1) a.accent else a.second, Offset.Zero, size, 16 * d, 0.85f) }
                DesignStyle.Phosphor -> { drawRect(a.skyMid); drawRect(a.ink, style = Stroke(1.5f * d)) }
                else -> {
                    val r = CornerRadius((if (a.style == DesignStyle.Sky) 24 else 8) * d)
                    for (i in 1..4) drawRoundRect(Color.Black, Offset(0f, i * 1.5f * d), size, r, alpha = 0.05f)
                    drawRoundRect(a.panel, cornerRadius = r)
                    if (a.style == DesignStyle.Dials) drawRoundRect(a.ink, cornerRadius = r, alpha = 0.25f, style = Stroke(d))
                }
            }
        }
    }
}

private fun layerName(layer: MapLayer, copy: Copy) = when (layer) {
    MapLayer.Radar -> "Radar"
    MapLayer.Satellite -> copy.t("Satellite", "Satellite")
    MapLayer.Lightning -> copy.t("Fulmini", "Lightning")
    MapLayer.Forecast -> copy.t("Futuro", "Ahead")
}

private fun metricName(metric: FieldMetric, copy: Copy) = when (metric) {
    FieldMetric.Precipitation -> copy.t("Pioggia", "Rain")
    FieldMetric.Cloud -> copy.t("Nuvole", "Cloud")
    FieldMetric.Wind -> copy.t("Raffiche", "Gusts")
}

@Composable
private fun Timeline(count: Int, index: Int, onSelect: (Int) -> Unit) {
    val a = Sereno.atmosphere
    Canvas(
        Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 6.dp)
            .pointerInput(count) { detectTapGestures { onSelect((it.x / size.width * count).toInt().coerceIn(0, count - 1)) } }
            .pointerInput(count) { detectHorizontalDragGestures { change, _ -> change.consume(); onSelect((change.position.x / size.width * count).toInt().coerceIn(0, count - 1)) } },
    ) {
        val step = size.width / count
        for (i in 0 until count) {
            val x = step * (i + 0.5f)
            val on = i == index
            val h = size.height * if (on) 0.8f else if (i < index) 0.42f else 0.3f
            val w = (if (on) 4.5f else 3f) * density
            drawRoundRect(
                if (on) a.accent else a.ink, Offset(x - w / 2, (size.height - h) / 2), Size(w, h),
                if (a.style.blocky) CornerRadius.Zero else CornerRadius(w / 2), alpha = if (on) 1f else if (i < index) 0.6f else 0.3f,
            )
        }
    }
}

@Composable
private fun Legend(metric: FieldMetric, colour: (Float) -> Int) {
    val a = Sereno.atmosphere
    val stops = remember(metric) { FieldPalette.legend(metric).map { it.first } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        stops.forEach { v ->
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(13.dp).height(13.dp)) {
                    // Shown over the land tone, as it appears on the map.
                    drawRect(mapTones(a, a.dark).second)
                    drawRect(Color(colour(v)))
                    drawRect(a.ink, style = Stroke(density), alpha = 0.4f)
                }
                Spacer(Modifier.width(4.dp))
                SText(if (v < 1f) "%.1f".format(v) else v.roundToInt().toString(), style = Sereno.type.tick, maxLines = 1)
            }
        }
        SText(when (metric) { FieldMetric.Precipitation -> "mm/h"; FieldMetric.Cloud -> "%"; FieldMetric.Wind -> "km/h" }, style = Sereno.type.tick, emphasis = 0.6f)
    }
}
