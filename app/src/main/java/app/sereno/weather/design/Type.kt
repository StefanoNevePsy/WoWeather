package app.sereno.weather.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.sereno.weather.R

/**
 * Inter, cut for user-interface sizes (optical size 14).
 */
val InterText = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/**
 * Inter, cut for display sizes (optical size 32).
 *
 * This is a genuinely different set of outlines, not the text cut scaled up:
 * tighter apertures, thinner joins, less spacing built into the sidebearings.
 * It is the reason the 104sp temperature reads as typeset rather than zoomed.
 */
val InterDisplay = FontFamily(
    Font(R.font.inter_display_light, FontWeight.Light),
    Font(R.font.inter_display_regular, FontWeight.Normal),
    Font(R.font.inter_display_medium, FontWeight.Medium),
)

/**
 * Instrument Serif. Used in exactly one place — the narrative line — where a
 * human sentence about the weather sits among all the numbers.
 */
val SerenoSerif = FontFamily(
    Font(R.font.serif_regular, FontWeight.Normal),
    Font(R.font.serif_italic, FontWeight.Normal, FontStyle.Italic),
)

@OptIn(ExperimentalTextApi::class)
internal val noPadding = PlatformTextStyle(includeFontPadding = false)

/** Lining tabular figures: columns of numbers never jitter as values change. */
internal const val TABULAR = "tnum"

@Immutable
data class SerenoTypography(
    /** The hero temperature. One per screen, never two. */
    val display: TextStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Light,
        fontSize = 104.sp,
        lineHeight = 100.sp,
        letterSpacing = (-0.045).em,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    /** Secondary large number: day detail highs, model readouts. */
    val displaySmall: TextStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Light,
        fontSize = 56.sp,
        lineHeight = 56.sp,
        letterSpacing = (-0.04).em,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    /** Screen titles. */
    val title: TextStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.022).em,
        platformStyle = noPadding,
    ),
    val headline: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.015).em,
        platformStyle = noPadding,
    ),
    val body: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.006).em,
        platformStyle = noPadding,
    ),
    val bodyStrong: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.006).em,
        platformStyle = noPadding,
    ),
    val caption: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.002).em,
        platformStyle = noPadding,
    ),
    /**
     * Section labels. Uppercase, widely tracked, small — the editorial device
     * that replaces card titles throughout the app.
     */
    val label: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.em,
        platformStyle = noPadding,
    ),
    /** Any number that sits in a column with other numbers. */
    val data: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    val dataLarge: TextStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.03).em,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    val dataSmall: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    /** Chart axis ticks: quiet, tabular, never competing with the data. */
    val tick: TextStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.02.em,
        fontFeatureSettings = TABULAR,
        platformStyle = noPadding,
    ),
    /** The one serif in the app. */
    val narrative: TextStyle = TextStyle(
        fontFamily = SerenoSerif,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.002.em,
        textAlign = TextAlign.Start,
        platformStyle = noPadding,
    ),
)

private val PaperDisplay = FontFamily(Font(R.font.paper_display, FontWeight.Normal))
private val PaperText = FontFamily(
    Font(R.font.paper_regular, FontWeight.Normal),
    Font(R.font.paper_bold, FontWeight.Bold),
)
private val PosterDisplay = FontFamily(Font(R.font.poster_display, FontWeight.Black))
private val PosterText = FontFamily(
    Font(R.font.poster_regular, FontWeight.Normal),
    Font(R.font.poster_bold, FontWeight.Bold),
)

/** Drawn for Airbus cockpit displays: made to be read at a glance, shaking. */
private val DialText = FontFamily(
    Font(R.font.dial_regular, FontWeight.Normal),
    Font(R.font.dial_bold, FontWeight.Bold),
)
private val DialMono = FontFamily(
    Font(R.font.dial_mono, FontWeight.Normal),
    Font(R.font.dial_mono_bold, FontWeight.Bold),
)
private val WashDisplay = FontFamily(Font(R.font.wash_display, FontWeight.Bold))
private val WashText = FontFamily(Font(R.font.wash_regular, FontWeight.Normal), Font(R.font.wash_bold, FontWeight.Bold))
private val NeonDisplay = FontFamily(Font(R.font.neon_display, FontWeight.Normal))
private val NeonText = FontFamily(Font(R.font.neon_regular, FontWeight.Normal), Font(R.font.neon_bold, FontWeight.Bold))
private val PixelDisplay = FontFamily(Font(R.font.pixel_display, FontWeight.Normal))
private val PixelText = FontFamily(Font(R.font.pixel_text, FontWeight.Normal))
private val Tube = FontFamily(Font(R.font.phosphor, FontWeight.Normal))

/** One typographic system per design language. */
object Typography {

    fun forStyle(style: DesignStyle): SerenoTypography = when (style) {
        DesignStyle.Sky -> SerenoTypography()
        DesignStyle.Papercut -> build(
            display = PaperDisplay, displayWeight = FontWeight.Normal, displaySize = 112, displayTracking = -0.02f,
            text = PaperText, strong = FontWeight.Bold, labelTracking = 0.01f, labelSize = 15f, labelFamily = PaperDisplay,
            labelWeight = FontWeight.Normal,
        )
        DesignStyle.Poster -> build(
            display = PosterDisplay, displayWeight = FontWeight.Black, displaySize = 230, displayTracking = -0.045f,
            text = PosterText, strong = FontWeight.Bold, labelTracking = -0.01f, labelSize = 13f, titleSize = 40,
        )
        DesignStyle.Dials -> build(
            display = DialMono, displayWeight = FontWeight.Bold, displaySize = 54, displayTracking = -0.04f,
            text = DialText, strong = FontWeight.Bold, labelTracking = 0.12f, labelSize = 9.5f, number = DialMono,
            titleSize = 21, bodySize = 14f,
        )
        DesignStyle.Phosphor -> build(
            display = Tube, displayWeight = FontWeight.Normal, displaySize = 150, displayTracking = 0f,
            text = Tube, strong = FontWeight.Normal, labelTracking = 0.02f, labelSize = 18f, titleSize = 32,
            bodySize = 20f, captionSize = 17f, tickSize = 14f,
        )
        DesignStyle.Watercolour -> build(
            display = WashDisplay, displayWeight = FontWeight.Bold, displaySize = 190, displayTracking = -0.02f,
            text = WashText, strong = FontWeight.Bold, labelTracking = 0f, labelSize = 29f, labelFamily = WashDisplay,
            titleSize = 38, bodySize = 16.5f, captionSize = 14.5f, tickSize = 11.5f,
        )
        DesignStyle.Neon -> build(
            display = NeonDisplay, displayWeight = FontWeight.Normal, displaySize = 150, displayTracking = -0.01f,
            text = NeonText, strong = FontWeight.Bold, labelTracking = 0.01f, labelSize = 19f, labelFamily = NeonDisplay,
            labelWeight = FontWeight.Normal, titleSize = 29, bodySize = 16f, captionSize = 14f, tickSize = 11.5f,
        )
        DesignStyle.Pixel -> build(
            display = PixelDisplay, displayWeight = FontWeight.Normal, displaySize = 170, displayTracking = 0f,
            text = PixelText, strong = FontWeight.Normal, labelTracking = 0.02f, labelSize = 21f, titleSize = 34,
            bodySize = 20f, captionSize = 17f, tickSize = 14f,
        )
    }

    private fun build(
        display: FontFamily,
        displayWeight: FontWeight,
        displaySize: Int,
        displayTracking: Float,
        text: FontFamily,
        strong: FontWeight,
        labelTracking: Float,
        labelSize: Float,
        labelFamily: FontFamily = text,
        labelWeight: FontWeight = strong,
        number: FontFamily = text,
        titleSize: Int = 28,
        bodySize: Float = 15f,
        captionSize: Float = 13f,
        tickSize: Float = 10.5f,
    ): SerenoTypography {
        fun style(
            family: FontFamily, weight: FontWeight, size: Float, leading: Float = 1.35f, tracking: Float = 0f,
        ) = TextStyle(
            fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = (size * leading).sp,
            letterSpacing = tracking.em, fontFeatureSettings = TABULAR, platformStyle = noPadding,
        )
        return SerenoTypography(
            display = style(display, displayWeight, displaySize.toFloat(), 0.94f, displayTracking),
            displaySmall = style(display, displayWeight, displaySize * 0.5f, 1f, displayTracking),
            title = style(display, displayWeight, titleSize.toFloat(), 1.1f, displayTracking / 3),
            headline = style(text, strong, bodySize * 1.25f, 1.25f),
            body = style(text, FontWeight.Normal, bodySize, 1.42f),
            bodyStrong = style(text, strong, bodySize, 1.42f),
            caption = style(text, FontWeight.Normal, captionSize, 1.36f),
            label = style(labelFamily, labelWeight, labelSize, 1.2f, labelTracking),
            data = style(number, strong, bodySize, 1.25f),
            dataLarge = style(if (number == text) display else number, displayWeight, bodySize * 1.75f, 1.05f),
            dataSmall = style(number, strong, captionSize * 0.94f, 1.2f),
            tick = style(number, FontWeight.Normal, tickSize, 1.15f),
            narrative = style(text, FontWeight.Normal, bodySize * 1.18f, 1.4f),
        )
    }
}
