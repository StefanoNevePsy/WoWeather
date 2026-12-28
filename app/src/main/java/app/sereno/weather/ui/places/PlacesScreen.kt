package app.sereno.weather.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.design.Emphasis
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.Pressable
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.design.Skeleton
import app.sereno.weather.design.Space
import app.sereno.weather.design.Touch
import app.sereno.weather.design.WeatherGlyph
import app.sereno.weather.ui.components.IconAction
import app.sereno.weather.ui.components.MessageState
import app.sereno.weather.ui.components.ScreenHeader
import app.sereno.weather.ui.skin.Page
import app.sereno.weather.ui.skin.Rule
import app.sereno.weather.ui.skin.Section
import app.sereno.weather.domain.model.Place
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.AppState
import app.sereno.weather.ui.Formatter
import app.sereno.weather.ui.LocationPermissionState

/**
 * Places: search, saved list, and the GPS entry.
 *
 * Search results replace the saved list rather than appearing beneath it, so
 * the screen is only ever doing one thing. The saved rows carry each place's
 * last *cached* temperature — opening this screen must never fire a forecast
 * request per city.
 */
@Composable
fun PlacesScreen(
    state: AppState,
    formatter: Formatter,
    onClose: () -> Unit,
    onSearch: (String) -> Unit,
    onSelect: (String) -> Unit,
    onAdd: (Place) -> Unit,
    onRemove: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = state.copy
    val scrollState = rememberScrollState()
    val keyboard = LocalSoftwareKeyboardController.current

    Page(scrollState, modifier, header = { ScreenHeader(copy.places, actions = { IconAction(Glyph.Close, copy.close, onClose) }) }) {
        Section(null) {
            SearchField(state.searchQuery, copy.searchPlaceholder, onSearch, { keyboard?.hide() })
            Spacer(Modifier.height(6.dp))
        }
        if (state.searchQuery.isNotBlank()) Section(copy.t("Risultati", "Results")) { SearchResults(state, copy, onAdd) }
        else SavedPlaces(state, formatter, copy, onSelect, onRemove, onMove, onRequestLocation)
    }
}

/**
 * The search field.
 *
 * A hairline-bordered rectangle with a leading glyph — no filled container, no
 * floating label, and a square corner, so it belongs to this design rather than
 * to the platform's.
 */
@Composable
private fun SearchField(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val atmosphere = Sereno.atmosphere
    val type = Sereno.type

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Touch.min)
            .drawBehind {
                val d = density
                when (atmosphere.style) {
                    DesignStyle.Sky -> drawRoundRect(atmosphere.ink, cornerRadius = CornerRadius(size.height / 2), alpha = 0.08f)
                    DesignStyle.Papercut -> drawRoundRect(atmosphere.ink, cornerRadius = CornerRadius(6 * d), alpha = 0.09f)
                    DesignStyle.Dials -> drawRoundRect(Color.Black, cornerRadius = CornerRadius(6 * d), alpha = 0.22f)
                    DesignStyle.Watercolour -> drawLine(atmosphere.ink, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.6f * d, alpha = 0.6f)
                    DesignStyle.Neon -> drawRoundRect(atmosphere.second, cornerRadius = CornerRadius(12 * d), alpha = 0.8f, style = Stroke(1.6f * d))
                    else -> drawRect(atmosphere.ink, style = Stroke(2 * d))
                }
            }
            .padding(horizontal = Space.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SGlyph(Glyph.Search, size = 17.dp, emphasis = Emphasis.tertiary)
        Spacer(Modifier.width(Space.md))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                SText(placeholder, style = type.body, emphasis = Emphasis.tertiary)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                textStyle = type.body.copy(color = atmosphere.ink),
                singleLine = true,
                cursorBrush = SolidColor(atmosphere.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = placeholder },
            )
        }
        if (query.isNotEmpty()) {
            IconAction(Glyph.Close, "clear", { onQueryChange("") }, emphasis = Emphasis.tertiary)
        }
    }
}

@Composable
private fun SearchResults(state: AppState, copy: Copy, onAdd: (Place) -> Unit) {
    if (state.searching && state.searchResults.isEmpty()) {
        repeat(4) {
            Skeleton(Modifier.fillMaxWidth().height(44.dp))
            Spacer(Modifier.height(Space.md))
        }
        return
    }
    if (state.searchResults.isEmpty()) {
        MessageState(
            title = copy.noResults,
            body = copy.t(
                "Prova con un nome diverso, o controlla l'ortografia.",
                "Try a different name, or check the spelling.",
            ),
            glyph = Glyph.Search,
        )
        return
    }

    val alreadySaved = state.places.map { it.id }.toSet()
    state.searchResults.forEachIndexed { index, place ->
        if (index > 0) Rule()
        val saved = place.id in alreadySaved
        Pressable(
            onClick = { if (!saved) onAdd(place) },
            enabled = !saved,
            modifier = Modifier.fillMaxWidth(),
            pressScale = 0.995f,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Touch.min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    SText(place.name, style = Sereno.type.body, maxLines = 1)
                    place.subtitle?.let {
                        SText(it, style = Sereno.type.caption, emphasis = Emphasis.tertiary, maxLines = 1)
                    }
                }
                SGlyph(
                    glyph = if (saved) Glyph.Check else Glyph.Plus,
                    size = 17.dp,
                    emphasis = if (saved) Emphasis.quaternary else Emphasis.secondary,
                    contentDescription = if (saved) copy.done else copy.add,
                )
            }
        }
    }
}

@Composable
private fun SavedPlaces(
    state: AppState, formatter: Formatter, copy: Copy,
    onSelect: (String) -> Unit, onRemove: (String) -> Unit, onMove: (Int, Int) -> Unit, onRequestLocation: () -> Unit,
) {
    val here = state.currentLocationPlace
    Section(copy.t("Posizione", "Location")) {
        if (here != null) PlaceRow(here, state, formatter, copy, onSelect)
        else MessageState(copy.locationDeniedTitle, copy.locationDeniedBody, glyph = Glyph.Locate, actionLabel = copy.useCurrentLocation, onAction = onRequestLocation)
    }
    var editing by remember { mutableStateOf(false) }
    Section(
        copy.t("Salvati", "Saved"),
        trailing = {
            if (state.places.isNotEmpty()) Pressable({ editing = !editing }, contentAlignment = Alignment.CenterEnd, modifier = Modifier.heightIn(min = 32.dp)) {
                SText(if (editing) copy.done else copy.t("Modifica", "Edit"), style = Sereno.type.bodyStrong, color = Sereno.atmosphere.accent)
            }
        },
    ) {
        if (state.places.isEmpty()) MessageState(copy.noPlacesTitle, copy.noPlacesBody, glyph = Glyph.Search)
        state.places.forEachIndexed { i, place ->
            // Keyed, so a row that changes position travels there.
            key(place.id) {
                if (i > 0) Rule()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { PlaceRow(place, state, formatter, copy, onSelect) }
                    AnimatedVisibility(editing) {
                        Row {
                            if (i > 0) IconAction(Glyph.ChevronDown, copy.t("Sposta su ${place.name}", "Move ${place.name} up"), { onMove(i, i - 1) }, Modifier.rotate(180f))
                            if (i < state.places.lastIndex) IconAction(Glyph.ChevronDown, copy.t("Sposta giù ${place.name}", "Move ${place.name} down"), { onMove(i, i + 1) })
                            IconAction(Glyph.Close, "${copy.remove} ${place.name}", { onRemove(place.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(place: Place, state: AppState, formatter: Formatter, copy: Copy, onSelect: (String) -> Unit) {
    val summary = state.placeSummaries[place.id]
    val now = System.currentTimeMillis() / 1000
    // The cached forecast has an hour for right now even when the reading that
    // came with it is old.
    val hour = summary?.hours?.lastOrNull { it.epochSeconds <= now }
    val current = summary?.current?.takeIf { now - it.epochSeconds < 5400 }
    val today = summary?.today(now)
    val chosen = state.selectedPlace?.id == place.id
    Pressable({ onSelect(place.id) }, Modifier.fillMaxWidth(), pressScale = 0.99f, onClickLabel = place.name) {
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
            WeatherGlyph(current?.weatherCode ?: hour?.weatherCode, current?.isDay ?: hour?.isDay ?: true, size = 42.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SText(place.name, Modifier.weight(1f, fill = false), style = Sereno.type.bodyStrong, color = if (chosen) Sereno.atmosphere.accent else Color.Unspecified, maxLines = 1)
                    if (chosen) { Spacer(Modifier.width(6.dp)); SGlyph(Glyph.Check, size = 16.dp, tint = Sereno.atmosphere.accent, emphasis = 1f) }
                }
                SText(
                    if (today != null) "${copy.high} ${formatter.temperature(today.temperatureMax)}  ${copy.low} ${formatter.temperature(today.temperatureMin)}" else place.subtitle.orEmpty(),
                    style = Sereno.type.caption, emphasis = 0.6f, maxLines = 1,
                )
            }
            SText(formatter.temperature(current?.temperature ?: hour?.temperature), style = Sereno.type.dataLarge, maxLines = 1)
        }
    }
}
