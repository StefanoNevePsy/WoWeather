package app.sereno.weather.design

import androidx.compose.ui.graphics.Color

/** Resolves colours for every combination of language, weather and light. */
object Skins {

    fun atmosphere(style: DesignStyle, mood: Mood, dark: Boolean): Atmosphere = when (style) {
        DesignStyle.Sky -> sky(mood, dark)
        DesignStyle.Papercut -> papercut(mood, dark)
        DesignStyle.Poster -> poster(mood, dark)
        DesignStyle.Dials -> dials(mood, dark)
        DesignStyle.Phosphor -> phosphor(mood, dark)
    }

    fun data(style: DesignStyle, atmosphere: Atmosphere): DataColors = when (style) {
        DesignStyle.Phosphor -> DataColors.mono(atmosphere.ink, atmosphere.skyMid)
        DesignStyle.Poster -> {
            // Two inks only: the poster's own, and its accent.
            val base = DataColors.mono(atmosphere.ink, atmosphere.skyMid)
            base.copy(precip = atmosphere.ink, warning = atmosphere.accent, severe = atmosphere.accent, hot = atmosphere.accent)
        }
        else -> if (atmosphere.dark) DataColors.Dark else DataColors.Light
    }

    /** How much faint text is strengthened, so quiet never means illegible. */
    fun lift(style: DesignStyle): Float = when (style) {
        DesignStyle.Sky -> 0.34f
        DesignStyle.Papercut -> 0.42f
        DesignStyle.Poster -> 0.62f
        DesignStyle.Dials -> 0.36f
        DesignStyle.Phosphor -> 0.40f
    }

    // --- Sky -------------------------------------------------------------------
    // The scene paints its own gradients from the sun's height; these are the
    // fallback colours behind it and the tone the rest of the interface takes.

    private fun sky(mood: Mood, dark: Boolean): Atmosphere {
        val (top, mid, low) = when (mood) {
            Mood.ClearDay -> Triple(0xFF1E66B8, 0xFF4C93D6, 0xFF9CC9EC)
            Mood.PartlyDay -> Triple(0xFF2F6CA8, 0xFF5E95C6, 0xFFA5C6E0)
            Mood.Overcast -> Triple(0xFF50606F, 0xFF6F8090, 0xFF94A3B0)
            Mood.Fog -> Triple(0xFF66717B, 0xFF818C95, 0xFFA3ACB2)
            Mood.Rain -> Triple(0xFF263747, 0xFF3D5468, 0xFF5F788C)
            Mood.Thunder -> Triple(0xFF14161F, 0xFF242838, 0xFF3C4256)
            Mood.Snow -> Triple(0xFF566B83, 0xFF7A8FA6, 0xFFA9BACB)
            Mood.ClearNight -> Triple(0xFF050A1C, 0xFF0C1735, 0xFF1D2F58)
            Mood.PartlyNight -> Triple(0xFF090E1C, 0xFF131C30, 0xFF26344D)
        }
        val panelDark = dark || mood == Mood.Thunder
        val warm = Color(0xFFFFC978)
        return Atmosphere(
            style = DesignStyle.Sky, mood = mood, dark = true,
            skyTop = Color(top), skyMid = Color(mid), skyLow = Color(low),
            ink = Color.White, accent = warm, second = Color(0xFF9FD0FF),
            panel = if (panelDark) Color(0xFF111927) else Color(0xFFF7F9FC),
            panelInk = if (panelDark) Color(0xFFEEF3FA) else Color(0xFF0E1A28),
            panelDark = panelDark,
            panelAccent = if (panelDark) warm else Color(0xFF1C62B0),
        )
    }

    // --- Papercut ----------------------------------------------------------------

    private fun papercut(mood: Mood, dark: Boolean): Atmosphere {
        val night = dark || mood.isNight
        val c = if (night) when (mood) {
            Mood.Rain -> longArrayOf(0xFF24344A, 0xFF334961, 0xFF1C3A44)
            Mood.Thunder -> longArrayOf(0xFF241F3A, 0xFF38305A, 0xFF1D1B33)
            Mood.Snow -> longArrayOf(0xFF33466B, 0xFF4B6390, 0xFF6F8BB8)
            Mood.Fog, Mood.Overcast -> longArrayOf(0xFF333A4C, 0xFF485169, 0xFF2D4048)
            else -> longArrayOf(0xFF1E2450, 0xFF333C7A, 0xFF1D3F4E)
        } else when (mood) {
            Mood.ClearDay -> longArrayOf(0xFF8ED2EE, 0xFFC9EBF3, 0xFF6FB58A)
            Mood.PartlyDay -> longArrayOf(0xFF9CCFE4, 0xFFD3E9EE, 0xFF7DB592)
            Mood.Rain -> longArrayOf(0xFF7FA3B8, 0xFFA9C2CC, 0xFF4F8680)
            Mood.Thunder -> longArrayOf(0xFF5A5478, 0xFF7E7699, 0xFF3E5663)
            Mood.Snow -> longArrayOf(0xFFB4CEE0, 0xFFDCE8EE, 0xFFF2F6F8)
            Mood.Fog -> longArrayOf(0xFFC3CBC9, 0xFFDEE2DD, 0xFF9DB3A8)
            else -> longArrayOf(0xFFA9BBC5, 0xFFCCD6D8, 0xFF7C9F8F)
        }
        val inkOnSky = if (night || mood == Mood.Thunder) Color(0xFFFFF4DE) else Color(0xFF23313B)
        return Atmosphere(
            style = DesignStyle.Papercut, mood = mood, dark = night || mood == Mood.Thunder,
            skyTop = Color(c[0]), skyMid = Color(c[1]), skyLow = Color(c[2]),
            ink = inkOnSky,
            accent = if (night) Color(0xFFFFC766) else Color(0xFFE4572E),
            second = Color(0xFFF2B33D),
            panel = if (night) Color(0xFF2C355F) else Color(0xFFFFF8E9),
            panelInk = if (night) Color(0xFFFFF1D6) else Color(0xFF3A2A20),
            panelDark = night,
            panelAccent = if (night) Color(0xFFFFC766) else Color(0xFFC8431C),
        )
    }

    // --- Poster --------------------------------------------------------------------

    private fun poster(mood: Mood, dark: Boolean): Atmosphere {
        val black = Color(0xFF111111)
        val white = Color(0xFFFAF7F0)
        val red = Color(0xFFE3170A)
        // background, ink, accent
        val day = when (mood) {
            Mood.ClearDay -> Triple(Color(0xFFFFC800), black, red)
            Mood.PartlyDay -> Triple(Color(0xFFF1ECE0), black, Color(0xFFFF4D00))
            Mood.Overcast -> Triple(Color(0xFFB4B9B8), black, red)
            Mood.Fog -> Triple(Color(0xFFD9D6CC), black, Color(0xFF3C4FE0))
            Mood.Rain -> Triple(Color(0xFF0A3CDC), white, Color(0xFFFFD400))
            Mood.Thunder -> Triple(black, Color(0xFFFFE500), Color(0xFFFF4A33))
            Mood.Snow -> Triple(Color(0xFFF6F8FA), Color(0xFF0B2FB0), red)
            Mood.ClearNight -> Triple(Color(0xFF17114A), white, Color(0xFFFF6A3D))
            Mood.PartlyNight -> Triple(Color(0xFF26233A), white, Color(0xFFFFB800))
        }
        val (paper, ink, accent) = if (!dark || mood.isNight || mood == Mood.Thunder) day else when (mood) {
            Mood.ClearDay -> Triple(black, Color(0xFFFFC800), Color(0xFFFF5A47))
            Mood.Rain -> Triple(Color(0xFF07133F), Color(0xFFF4F1EA), Color(0xFFFFD400))
            Mood.Snow -> Triple(Color(0xFF0B1E66), white, Color(0xFFFF6A5C))
            else -> Triple(black, white, day.third)
        }
        val isDark = mood == Mood.Rain || mood == Mood.Thunder || mood.isNight || dark
        return Atmosphere(
            style = DesignStyle.Poster, mood = mood, dark = isDark,
            skyTop = paper, skyMid = paper, skyLow = paper, ink = ink, accent = accent, second = accent,
            panel = paper, panelInk = ink, panelDark = isDark,
        )
    }

    // --- Dials -----------------------------------------------------------------------

    private fun dials(mood: Mood, dark: Boolean): Atmosphere {
        val night = dark || mood.isNight
        return if (night) Atmosphere(
            style = DesignStyle.Dials, mood = mood, dark = true,
            skyTop = Color(0xFF26292C), skyMid = Color(0xFF1D2022), skyLow = Color(0xFF141618),
            ink = Color(0xFFEDEAE0), accent = Color(0xFFFF8A2B), second = Color(0xFF7FE3C0),
            panel = Color(0xFF0E0F11), panelInk = Color(0xFFEDEAE0), panelDark = true,
        ) else Atmosphere(
            style = DesignStyle.Dials, mood = mood, dark = false,
            skyTop = Color(0xFFEFECE4), skyMid = Color(0xFFE5E1D7), skyLow = Color(0xFFD8D3C7),
            ink = Color(0xFF1D1C1A), accent = Color(0xFFD9480F), second = Color(0xFF2F7D5F),
            panel = Color(0xFFFBF9F3), panelInk = Color(0xFF1D1C1A), panelDark = false,
        )
    }

    // --- Phosphor -----------------------------------------------------------------------

    private fun phosphor(mood: Mood, dark: Boolean): Atmosphere {
        // Chosen explicitly, "light" turns the tube into a liquid-crystal display.
        if (!dark && !mood.isNight) return Atmosphere(
            style = DesignStyle.Phosphor, mood = mood, dark = false,
            skyTop = Color(0xFFC9D3AE), skyMid = Color(0xFFBFCBA3), skyLow = Color(0xFFB2BF95),
            ink = Color(0xFF1B2412), accent = Color(0xFF1B2412), second = Color(0xFF1B2412),
            panel = Color(0xFFBFCBA3), panelInk = Color(0xFF1B2412), panelDark = false,
        )
        // Real tubes came in these: P1 green, P3 amber, P4 white-blue.
        val glow = when (mood) {
            Mood.ClearDay, Mood.PartlyDay -> Color(0xFFFFB53D)
            Mood.Snow, Mood.Overcast, Mood.Fog -> Color(0xFFBFE6FF)
            Mood.Thunder -> Color(0xFFFF7A5C)
            else -> Color(0xFF62FF9A)
        }
        val tube = lerpColor(Color(0xFF050706), glow, 0.045f)
        return Atmosphere(
            style = DesignStyle.Phosphor, mood = mood, dark = true,
            skyTop = tube, skyMid = tube, skyLow = tube, ink = glow, accent = glow, second = glow,
            panel = tube, panelInk = glow, panelDark = true,
        )
    }
}
