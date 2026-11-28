package de.mm20.launcher2.ui.launcher.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.mm20.launcher2.config.GlassDefaults
import de.mm20.launcher2.glass.BackdropKey
import de.mm20.launcher2.glass.Contrast
import de.mm20.launcher2.glass.GlassInputs
import de.mm20.launcher2.glass.GlassStyle
import de.mm20.launcher2.glass.RenderedBackdrop
import de.mm20.launcher2.glass.WidgetMute
import de.mm20.launcher2.themes.colors.BlackAndWhiteDarkColorScheme
import de.mm20.launcher2.themes.colors.BlackAndWhiteLightColorScheme
import de.mm20.launcher2.themes.colors.CorePalette
import de.mm20.launcher2.themes.colors.DefaultDarkColorScheme
import de.mm20.launcher2.themes.colors.DefaultLightColorScheme
import de.mm20.launcher2.themes.colors.HighContrastDarkColorScheme
import de.mm20.launcher2.themes.colors.HighContrastLightColorScheme
import de.mm20.launcher2.themes.colors.merge
import de.mm20.launcher2.ui.component.GlassSheetBackground
import de.mm20.launcher2.ui.launcher.search.common.grid.ItemPopupSurface
import de.mm20.launcher2.ui.locals.LocalPreferDarkContentOverWallpaper
import de.mm20.launcher2.ui.theme.LauncherColorSchemes
import de.mm20.launcher2.ui.theme.LocalLauncherColorSchemes
import de.mm20.launcher2.ui.theme.colorscheme.colorSchemeFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Text on an overlay reads whatever lies under it (#249). Without a managed
 * wallpaper there is no backdrop, and a glass surface was its tint alone:
 * under a menu, a sheet or a popup the launcher's content read through. Over
 * the launcher's real schemes 43.8 % of the pairs below met 4.5:1 (29.8 % in
 * the model with Material's baseline colours, measured before the build).
 * Measured on the device, a menu with a backdrop paints the wallpaper under
 * itself; only the null-backdrop case needs the floor.
 *
 * The pairs: what the glass hands its content (onSurface as content colour,
 * onSurfaceVariant) against what the surface paints - read from the surface,
 * not modelled - over 729 colours for whatever lies under it, in every
 * combination of the launcher's real schemes (three built-in colour sets over
 * four device palettes), theme, wallpaper side and contrast level. Blended in
 * gamma-encoded sRGB as Android blends, rounded to 8 bits as a pixel is, and
 * judged with the repository's one WCAG definition ([WidgetMute.contrast]).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassOverlayFloorTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Device palettes: violet (Material baseline), a sky blue, a green, an amber. */
    private val palettes = listOf(
        CorePalette(0xFF6750A4.toInt(), 0xFF625B71.toInt(), 0xFF7D5260.toInt(), 0xFF605D62.toInt(), 0xFF605D66.toInt(), 0xFFB3261E.toInt()),
        CorePalette(0xFF3F7CC4.toInt(), 0xFF5F7389.toInt(), 0xFF76688F.toInt(), 0xFF5D6066.toInt(), 0xFF5A6068.toInt(), 0xFFB3261E.toInt()),
        CorePalette(0xFF3F7F4A.toInt(), 0xFF5E7260.toInt(), 0xFF3F7078.toInt(), 0xFF5D605C.toInt(), 0xFF5B615A.toInt(), 0xFFB3261E.toInt()),
        CorePalette(0xFF946F1D.toInt(), 0xFF7A6E57.toInt(), 0xFF5A7657.toInt(), 0xFF635F58.toInt(), 0xFF655F54.toInt(), 0xFFB3261E.toInt()),
    )

    /** The built-in colour sets, merged with the defaults as lightColorSchemeOf does. */
    private val colourSets = listOf(
        DefaultLightColorScheme to DefaultDarkColorScheme,
        HighContrastLightColorScheme to HighContrastDarkColorScheme,
        BlackAndWhiteLightColorScheme to BlackAndWhiteDarkColorScheme,
    )

    private data class Case(val schemes: LauncherColorSchemes, val darkContentOverWallpaper: Boolean, val contrast: Contrast) {
        override fun toString() = "${if (schemes.darkTheme) "dark" else "light"} theme, " +
            "${if (darkContentOverWallpaper) "light" else "dark"} wallpaper, $contrast"
    }

    private val cases = colourSets.flatMap { (light, dark) ->
        palettes.flatMap { palette ->
            listOf(false, true).flatMap { darkTheme ->
                val schemes = LauncherColorSchemes(
                    light = colorSchemeFrom(light.merge(DefaultLightColorScheme), palette),
                    dark = colorSchemeFrom(dark.merge(DefaultDarkColorScheme), palette),
                    darkTheme = darkTheme,
                )
                listOf(false, true).flatMap { side -> Contrast.entries.map { Case(schemes, side, it) } }
            }
        }
    }

    private fun style(contrast: Contrast) =
        GlassStyle.resolve(GlassInputs(GlassDefaults.Blur, GlassDefaults.Tint, GlassDefaults.Radius, GlassDefaults.LegibleFloor, contrast))

    private class Seen(var content: Color = Color.Unspecified, var variant: Color = Color.Unspecified)

    /** Composes one surface per case and reads what it painted and what it handed its content. */
    private fun survey(overlay: Boolean, backdrop: RenderedBackdrop<ImageBitmap>? = null): List<Pair<GlassSurfaceInfo, Seen>> {
        val seen = cases.map { Seen() }
        composeRule.setContent {
            Column {
                cases.forEachIndexed { i, case ->
                    CompositionLocalProvider(
                        LocalLauncherColorSchemes provides case.schemes,
                        LocalPreferDarkContentOverWallpaper provides case.darkContentOverWallpaper,
                        LocalGlassStyle provides style(case.contrast),
                        LocalGlassBackdrop provides backdrop,
                    ) {
                        MaterialTheme(colorScheme = case.schemes.theme) {
                            GlassSurface(Modifier.size(4.dp).testTag("case$i"), overlay = overlay) {
                                seen[i].content = LocalContentColor.current
                                seen[i].variant = MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        return cases.indices.map { i -> infoOf(hasTestTag("case$i")) to seen[i] }
    }

    private fun infoOf(matcher: SemanticsMatcher): GlassSurfaceInfo =
        composeRule.onNode(matcher.and(SemanticsMatcher.keyIsDefined(GlassSurfaceKey))).fetchSemanticsNode().config[GlassSurfaceKey]

    /**
     * Ground and tint both in the scheme the surface's text takes, the
     * ground at [floorAlpha]: one scheme's pair, whatever is behind.
     */
    private fun assertGroundAndTintInOnGlass(
        surveyed: List<Pair<GlassSurfaceInfo, Seen>>,
        floorAlpha: Float,
    ) {
        surveyed.forEachIndexed { i, (info, _) ->
            val case = cases[i]
            val onGlass = if (case.darkContentOverWallpaper) case.schemes.light else case.schemes.dark
            assertEquals("$case", onGlass.surface.copy(alpha = floorAlpha), info.layers.floor)
            assertEquals("$case", onGlass.surface.copy(alpha = style(case.contrast).tint), info.layers.tint)
        }
    }

    /** Every text/background pair of a survey reads, over anything at all. */
    private fun assertEveryPairReadable(surveyed: List<Pair<GlassSurfaceInfo, Seen>>) {
        var met = 0
        var total = 0
        val failing = mutableListOf<String>()
        surveyed.forEachIndexed { i, (info, seen) ->
            var low = Double.MAX_VALUE
            for (under in Under) {
                val bg = composite(info, under)
                for (text in listOf(seen.content, seen.variant)) {
                    val r = WidgetMute.contrast(text.toArgb(), bg)
                    total++
                    if (r >= 4.5) met++
                    low = minOf(low, r)
                }
            }
            if (low < 4.5) failing += "${cases[i]}: %.2f".format(low)
        }
        assertEquals("pairs meeting 4.5:1: $met of $total; lowest per failing case: ${failing.take(6)}", total, met)
    }

    @Test
    fun `text on an overlay without a backdrop reads over anything`() {
        assertEveryPairReadable(survey(overlay = true))
    }

    @Test
    fun `text on a card over the wallpaper reads over anything`() {
        // #266. The card's text takes the wallpaper side's scheme, but the
        // card painted the theme's tint over whatever the wallpaper happened
        // to be - and one platform bit chose that side for the whole image.
        // A two-tone wallpaper gets light text over its light half: 1.04:1,
        // which is not hard to read, it is invisible.
        assertEveryPairReadable(survey(overlay = false))
    }

    @Test
    fun `text on a surface with a backdrop reads over anything`() {
        // The search surfaces. The blurred wallpaper is drawn under them, so
        // the backdrop is what their text is read against - and it is the
        // same image the one bit was computed from.
        assertEveryPairReadable(
            survey(overlay = false, backdrop = RenderedBackdrop(BackdropKey("0", 100, 100, 3), ImageBitmap(8, 8)))
        )
    }

    @Test
    fun `a card over the wallpaper paints its ground too`() {
        // REVERSED, and deliberately. This asserted the opposite: floor null
        // and the THEME's surface as tint, under the name "a card without a
        // backdrop is its tint alone, as before". That was true and intended
        // under #249, whose scope was the overlay alone. #266 shows the card
        // measures exactly what the overlay measured before that fix - 43.8 %
        // of pairs, the worst at 1.00:1 - so the scope was wrong, not the
        // assertion. What it asserts now: a ground at GlassDefaults.LegibleFloor and
        // a tint in the same wallpaper-side scheme the text takes.
        assertGroundAndTintInOnGlass(survey(overlay = false), GlassDefaults.LegibleFloor)
    }

    @Test
    fun `an overlay with a backdrop paints its ground too`() {
        // REVERSED, under the name "an overlay with a backdrop keeps its
        // glass". It asserted no ground there, because a ground would hide
        // the wallpaper the menu paints under itself. It does not: at
        // GlassDefaults.LegibleFloor one part in twelve of the blurred backdrop
        // still reaches the surface, and the blur, rim and specular are what
        // the look rests on - see-through never carried it.
        assertGroundAndTintInOnGlass(
            survey(overlay = true, backdrop = RenderedBackdrop(BackdropKey("0", 100, 100, 3), ImageBitmap(8, 8))),
            GlassDefaults.LegibleFloor,
        )
    }

    @Test
    fun `a surface with no text keeps the wallpaper`() {
        // The ground is there so text is not read against a photograph. An
        // app icon's chip holds a bitmap and wears its label outside itself,
        // so it has nothing to protect and pays the whole cost: a ground
        // turns the most visible glass in the launcher into a tile.
        val schemes = cases.first().schemes
        composeRule.setContent {
            // The legible floor, configured: these pin the mechanism, and the
            // shipped default has no ground at all.
            CompositionLocalProvider(LocalLauncherColorSchemes provides schemes, LocalGlassStyle provides style(Contrast.Medium)) {
                MaterialTheme(colorScheme = schemes.theme) {
                    Column {
                        GlassSurface(Modifier.size(4.dp).testTag("chip"), carriesText = false) {}
                        GlassSurface(Modifier.size(4.dp).testTag("card")) {}
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertNull("a chip paints no ground", infoOf(hasTestTag("chip")).layers.floor)
        // Control: the same surface that does carry text still gets one, so
        // this is about the content and not about surfaces in general.
        assertEquals(
            GlassDefaults.LegibleFloor,
            infoOf(hasTestTag("card")).layers.floor!!.alpha,
            1f / 255f,
        )
    }

    @Test
    fun `the overlays ask for an opaque ground, a card for the configured one`() {
        val schemes = cases.first().schemes
        composeRule.setContent {
            // The legible floor, configured: these pin the mechanism, and the
            // shipped default has no ground at all.
            CompositionLocalProvider(LocalLauncherColorSchemes provides schemes, LocalGlassStyle provides style(Contrast.Medium)) {
                MaterialTheme(colorScheme = schemes.theme) {
                    Column {
                        GlassMenuGroup(Modifier.testTag("menu")) {}
                        GlassSheetBackground(glass = true) { Box(Modifier.size(4.dp).testTag("sheet")) }
                        ItemPopupSurface(Modifier.testTag("popup")) { Box(Modifier.size(4.dp)) }
                        GlassSurface(Modifier.size(4.dp).testTag("card")) {}
                    }
                }
            }
        }
        composeRule.waitForIdle()
        // Every surface paints a ground now, so the alpha is what tells an
        // overlay from a card: an overlay with nothing drawn under it has no
        // backdrop worth keeping and the launcher's own content behind it is
        // noise, so its ground is opaque. A card's only bounds how much of
        // the backdrop reaches its text.
        // One 8-bit step of tolerance, because that is what a Color holds: a
        // ground at 0.92 reads back as 235/255 = 0.92156863. Nothing smaller
        // is meaningful here, and nothing larger would still tell 0.92 from
        // the neighbouring value a person could configure.
        val step = 1f / 255f
        assertEquals("menu", 1f, infoOf(hasTestTag("menu")).layers.floor!!.alpha, step)
        assertEquals("sheet", 1f, infoOf(hasAnyDescendant(hasTestTag("sheet"))).layers.floor!!.alpha, step)
        assertEquals("popup", 1f, infoOf(hasTestTag("popup")).layers.floor!!.alpha, step)
        assertEquals("card", GlassDefaults.LegibleFloor, infoOf(hasTestTag("card")).layers.floor!!.alpha, step)
    }

    private companion object {
        val Levels = (0..8).map { it * 255 / 8f }
        val Under = Levels.flatMap { r -> Levels.flatMap { g -> Levels.map { b -> Color(r / 255f, g / 255f, b / 255f) } } }

        /** What lies under the text, as a pixel: [under], the floor over it if any, the tint, the scrim. */
        fun composite(info: GlassSurfaceInfo, under: Color): Int {
            // A floor need not be opaque. Below full alpha the blurred
            // wallpaper still shows through it, which is what keeps the
            // surface glass rather than paint - so it is composited over
            // what lies under rather than replacing it. An opaque floor
            // composited over anything is itself, so this covers both.
            val base = info.layers.floor?.compositeOver(under) ?: under
            var c = info.layers.tint.compositeOver(base)
            if (info.scrimAlpha > 0f) c = Color.Black.copy(alpha = info.scrimAlpha).compositeOver(c)
            return c.toArgb()
        }
    }
}
