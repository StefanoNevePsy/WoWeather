package app.sereno.weather.design

/**
 * The visual languages Sereno speaks.
 *
 * These are not colour schemes. Each one brings its own typeface, its own way of
 * holding content, its own navigation, charts and sense of movement; they share
 * only the information. The stored preference is the enum name, so renaming an
 * entry would reset people's choice.
 */
enum class DesignStyle {
    /** A living sky: light follows the real position of the sun and moon. */
    Sky,

    /** A diorama of cut paper, with shadows and hills that slide past each other. */
    Papercut,

    /** A Swiss poster: one flat colour, enormous type, geometric shapes. */
    Poster,

    /** An instrument panel: needles, bezels, engraved scales. */
    Dials,

    /** A cathode-ray terminal. */
    Phosphor,

    /** A painter's notebook: pigment that spreads in water, and a pen. */
    Watercolour,

    /** Glass tubes over a wet street at night. */
    Neon,

    /** A sixteen-bit side-scroller. */
    Pixel;

    /** Square corners and no smooth curves. */
    val blocky: Boolean get() = this == Poster || this == Phosphor || this == Pixel

    /** Content lies on one continuous sheet rather than on separate panels. */
    val sheeted: Boolean get() = this == Sky || this == Watercolour

    companion object {
        fun fromName(name: String?): DesignStyle = entries.firstOrNull { it.name == name } ?: Sky
    }
}
