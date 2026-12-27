package app.sereno.weather.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** What the sky is doing, reduced to the states a scene can draw. */
enum class Mood {
    ClearDay, ClearNight, PartlyDay, PartlyNight, Overcast, Fog, Rain, Thunder, Snow;

    val isNight: Boolean get() = this == ClearNight || this == PartlyNight
}

/**
 * A resolved colour environment.
 *
 * There are two planes. The *scene* is whatever fills the screen — a sky, a
 * poster, a tube — and carries [ink]. *Panels* sit in front of it and carry
 * [panelInk]. Text is always inked for the plane it is on: [onPanel] swaps the
 * roles, so nothing inside a panel has to know that it is in one.
 */
@Immutable
data class Atmosphere(
    val style: DesignStyle,
    val mood: Mood,
    val dark: Boolean,
    val skyTop: Color,
    val skyMid: Color,
    val skyLow: Color,
    val ink: Color,
    val accent: Color,
    val second: Color,
    val panel: Color,
    val panelInk: Color,
    val panelDark: Boolean,
    val panelAccent: Color = accent,
    val isPanel: Boolean = false,
) {
    fun ink(alpha: Float): Color = ink.copy(alpha = alpha * ink.alpha)

    val hairline: Color get() = ink(Emphasis.hairline)

    fun onPanel(): Atmosphere = if (isPanel) this else copy(
        dark = panelDark, skyTop = panel, skyMid = panel, skyLow = panel,
        ink = panelInk, accent = panelAccent, isPanel = true,
    )

    /** Ink and paper trade places, for a section that needs to shout. */
    fun inverted(): Atmosphere = copy(
        dark = !dark, skyTop = ink, skyMid = ink, skyLow = ink, panel = ink,
        ink = skyMid, panelInk = skyMid, panelDark = !dark, isPanel = true,
    )
}

/**
 * Colours that mean something in charts, whatever the weather. Chosen to stay
 * apart under deuteranopia and protanopia by lightness as well as by hue.
 */
@Immutable
data class DataColors(
    val warm: Color,
    val hot: Color,
    val mild: Color,
    val cool: Color,
    val cold: Color,
    val precip: Color,
    val probability: Color,
    val wind: Color,
    val uv: Color,
    val cloud: Color,
    val positive: Color,
    val caution: Color,
    val warning: Color,
    val severe: Color,
) {
    fun forTemperature(celsius: Double): Color {
        val stops = listOf(-12.0 to cold, 2.0 to cool, 14.0 to mild, 24.0 to warm, 34.0 to hot)
        if (celsius <= stops.first().first) return stops.first().second
        if (celsius >= stops.last().first) return stops.last().second
        val i = stops.indexOfLast { it.first <= celsius }
        val (t0, c0) = stops[i]
        val (t1, c1) = stops[i + 1]
        return lerpColor(c0, c1, ((celsius - t0) / (t1 - t0)).toFloat())
    }

    companion object {
        val Light = DataColors(
            warm = Color(0xFFE0832B), hot = Color(0xFFD23F2A), mild = Color(0xFF3E9A7C),
            cool = Color(0xFF2F7FC9), cold = Color(0xFF5B5FD0),
            precip = Color(0xFF1F74C4), probability = Color(0xFF3F87C4),
            wind = Color(0xFF16857A), uv = Color(0xFFC97A12), cloud = Color(0xFF7C8896),
            positive = Color(0xFF1F7A4D), caution = Color(0xFF9A6700), warning = Color(0xFFB9500F),
            severe = Color(0xFFB3261E),
        )
        val Dark = DataColors(
            warm = Color(0xFFFFB266), hot = Color(0xFFFF7A59), mild = Color(0xFF6FD3AE),
            cool = Color(0xFF74BDF7), cold = Color(0xFFA3A8FF),
            precip = Color(0xFF66B8FF), probability = Color(0xFF9CD0F7),
            wind = Color(0xFF5FD4C5), uv = Color(0xFFFFC65C), cloud = Color(0xFFB2BDCA),
            positive = Color(0xFF6FD79E), caution = Color(0xFFF2C14E), warning = Color(0xFFFF9F5A),
            severe = Color(0xFFFF7D70),
        )

        /** One ink, stepped by strength. Shape and position carry the meaning. */
        fun mono(ink: Color, paper: Color): DataColors {
            fun step(a: Float) = lerpColor(paper, ink, a)
            return DataColors(
                warm = step(0.95f), hot = ink, mild = step(0.82f), cool = step(0.7f), cold = step(0.6f),
                precip = step(0.85f), probability = step(0.4f), wind = step(0.85f), uv = step(0.95f),
                cloud = step(0.6f), positive = step(0.95f), caution = step(0.85f), warning = ink, severe = ink,
            )
        }
    }
}

fun lerpColor(a: Color, b: Color, f: Float): Color {
    val t = f.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )
}
