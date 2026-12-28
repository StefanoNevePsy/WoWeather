package app.sereno.weather.design

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle

/** User-selectable appearance. */
enum class ThemeMode { System, Light, Dark }

val LocalAtmosphere: ProvidableCompositionLocal<Atmosphere> =
    compositionLocalOf { Skins.atmosphere(DesignStyle.Sky, Mood.ClearDay, dark = false) }

val LocalTypography: ProvidableCompositionLocal<SerenoTypography> =
    staticCompositionLocalOf { SerenoTypography() }

val LocalDataColors: ProvidableCompositionLocal<DataColors> =
    compositionLocalOf { DataColors.Light }

val LocalMotion: ProvidableCompositionLocal<Motion> =
    staticCompositionLocalOf { Motion(reduced = false) }

/** Ambient text style, so `SText` can inherit like a real typography system. */
val LocalTextStyle: ProvidableCompositionLocal<TextStyle> =
    staticCompositionLocalOf { SerenoTypography().body }

/**
 * Whether charts draw their value axis.
 *
 * A composition local rather than a parameter: charts are nested several levels
 * deep inside screens that have no other reason to know about this preference,
 * and threading it through every one of them would be noise.
 */
val LocalChartAxes: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { true }

/**
 * The design system entry point. Deliberately not `MaterialTheme`: nothing in
 * the app reads a Material colour scheme, shape scheme or typography.
 */
@Composable
fun SerenoTheme(
    mood: Mood,
    themeMode: ThemeMode = ThemeMode.System,
    style: DesignStyle = DesignStyle.Sky,
    reduceMotionOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()

    // Night moods are dark regardless of the user's light/dark preference:
    // a clear night sky rendered in a light palette is simply wrong.
    val dark = when {
        mood.isNight -> true
        // A terminal is dark unless someone asks for the liquid-crystal look.
        style == DesignStyle.Phosphor -> themeMode != ThemeMode.Light
        themeMode == ThemeMode.Light -> false
        themeMode == ThemeMode.Dark -> true
        else -> systemDark
    }

    val settled = remember(style, mood, dark) { Skins.atmosphere(style, mood, dark) }
    val atmosphere = animated(settled)
    val typography = remember(style) { Typography.forStyle(style) }
    val data = remember(atmosphere) { Skins.data(style, atmosphere) }

    val reduceMotion = reduceMotionOverride ?: rememberSystemReduceMotion()
    val motion = remember(reduceMotion, style) { Motion(reduceMotion, style) }

    CompositionLocalProvider(
        LocalAtmosphere provides atmosphere,
        LocalSettledAtmosphere provides settled,
        LocalTypography provides typography,
        LocalDataColors provides data,
        LocalMotion provides motion,
        LocalTextStyle provides typography.body,
        content = content,
    )
}

/** The colours the theme is heading for, for scenes that prepare pictures instead of recolouring every frame. */
internal val LocalSettledAtmosphere = androidx.compose.runtime.staticCompositionLocalOf<Atmosphere> { error("No theme") }

/**
 * Honours both the platform "remove animations" accessibility setting and
 * battery saver, which is the point at which ambient motion stops being
 * delightful and starts being rude.
 */
@Composable
private fun rememberSystemReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val animatorScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val powerSave = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        }.getOrDefault(false)
        val lowRam = runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        }.getOrDefault(false)
        animatorScale == 0f || powerSave || lowRam
    }
}

/**
 * Lets the whole interface change colour together when the weather or the place
 * does, instead of cutting. Only colours move; switching language is a cut here
 * and gets its own transition in the app shell.
 */
@Composable
private fun animated(target: Atmosphere): Atmosphere {
    @Composable
    fun c(color: Color) = animateColorAsState(color, tween(700), label = "atmosphere").value
    return target.copy(
        skyTop = c(target.skyTop), skyMid = c(target.skyMid), skyLow = c(target.skyLow),
        ink = c(target.ink), accent = c(target.accent), second = c(target.second),
        panel = c(target.panel), panelInk = c(target.panelInk), panelAccent = c(target.panelAccent),
    )
}

/** Everything inside is inked for a panel rather than for the scene behind it. */
@Composable
fun OnPanel(content: @Composable () -> Unit) = Inked(Sereno.atmosphere.onPanel(), content)

@Composable
fun Inked(atmosphere: Atmosphere, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalAtmosphere provides atmosphere,
        LocalDataColors provides remember(atmosphere) { Skins.data(atmosphere.style, atmosphere) },
        content = content,
    )
}

object Sereno {
    val style: DesignStyle
        @Composable @ReadOnlyComposable get() = LocalAtmosphere.current.style
    val atmosphere: Atmosphere
        @Composable @ReadOnlyComposable get() = LocalAtmosphere.current
    val type: SerenoTypography
        @Composable @ReadOnlyComposable get() = LocalTypography.current
    val data: DataColors
        @Composable @ReadOnlyComposable get() = LocalDataColors.current
    val motion: Motion
        @Composable @ReadOnlyComposable get() = LocalMotion.current
}
