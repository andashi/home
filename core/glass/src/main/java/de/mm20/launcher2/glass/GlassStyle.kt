package de.mm20.launcher2.glass

/** `appearance.glass.contrast`, mirrored here because this module has no Android dependency. */
enum class Contrast { Low, Medium, High }

/** The glass values as configured (`appearance.glass`), before contrast is applied. */
data class GlassInputs(
    val blurDp: Float,
    val tint: Float,
    val radiusDp: Float,
    /**
     * Alpha of the opaque ground a surface paints before its tint, in the
     * scheme its text already takes. It bounds how much of what lies under
     * the surface can reach the text: at [floor] the backdrop contributes at
     * most `1 - floor` of the composite, so legibility stops being a
     * property of the wallpaper (#266). 0 is the old behaviour - the tint
     * alone, and whatever is behind decides.
     *
     * No default, on purpose: every caller says what it means, including the
     * fixtures. A fixture that silently took the production value would stop
     * being able to show the difference it exists to show.
     */
    val floor: Float,
    val contrast: Contrast,
    val specular: Float = GlassLook.SpecularAlpha,
    val specularHeight: Float = GlassLook.SpecularHeightFraction,
    val chipTintBoost: Float = GlassLook.ChipTintBoost,
    val lensBandDp: Float = GlassLook.LensBandDp,
    val lensStrengthDp: Float = GlassLook.LensStrengthDp,
)

/** What a surface draws with: [GlassInputs] with the contrast scale applied. */
data class ResolvedGlass(
    val blurDp: Float,
    val tint: Float,
    val radiusDp: Float,
    /** @see GlassInputs.floor */
    val floor: Float,
    /** Alpha of the black scrim behind text and glyphs; 0 means none. */
    val scrimAlpha: Float,
    val specular: Float = GlassLook.SpecularAlpha,
    val specularHeight: Float = GlassLook.SpecularHeightFraction,
    val chipTintBoost: Float = GlassLook.ChipTintBoost,
    val lensBandDp: Float = GlassLook.LensBandDp,
    val lensStrengthDp: Float = GlassLook.LensStrengthDp,
)

/**
 * The one place the contrast factors live (#73, ADR 0004): `contrast` is a
 * scale, not a theme. The goldens pin these numbers.
 */
object GlassStyle {
    private class Scale(val blur: Float, val tint: Float, val scrim: Float)

    private val scales = mapOf(
        Contrast.Low to Scale(blur = 0.75f, tint = -0.10f, scrim = 0f),
        Contrast.Medium to Scale(blur = 1f, tint = 0f, scrim = 0f),
        Contrast.High to Scale(blur = 1.25f, tint = 0.15f, scrim = 0.12f),
    )

    fun resolve(inputs: GlassInputs): ResolvedGlass {
        val scale = scales.getValue(inputs.contrast)
        return ResolvedGlass(
            blurDp = inputs.blurDp * scale.blur,
            tint = (inputs.tint + scale.tint).coerceIn(0f, 1f),
            radiusDp = inputs.radiusDp,
            // The floor is not scaled by contrast. Contrast asks for more or
            // less of the glass LOOK; the floor is the bound under which text
            // stops being legible at all, and scaling it down at Low would
            // give back exactly the defect it exists to remove.
            floor = inputs.floor.coerceIn(0f, 1f),
            scrimAlpha = scale.scrim,
            specular = inputs.specular,
            specularHeight = inputs.specularHeight,
            chipTintBoost = inputs.chipTintBoost,
            lensBandDp = inputs.lensBandDp,
            lensStrengthDp = inputs.lensStrengthDp,
        )
    }
}
