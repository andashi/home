package de.mm20.launcher2.ui.launcher.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.mm20.launcher2.config.GlassDefaults
import de.mm20.launcher2.glass.BackdropKey
import de.mm20.launcher2.glass.Contrast
import de.mm20.launcher2.glass.GlassInputs
import de.mm20.launcher2.glass.GlassStyle
import de.mm20.launcher2.glass.RenderedBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The surface itself (#75): what it draws with, per contrast and shape. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassSurfaceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun style(contrast: Contrast) = GlassStyle.resolve(GlassInputs(24f, 0.35f, 28f, GlassDefaults.LegibleFloor, contrast))

    private fun show(contrast: Contrast = Contrast.Medium, pill: Boolean = false, backdrop: Boolean = false) {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalGlassStyle provides style(contrast),
                    LocalGlassBackdrop provides if (backdrop) {
                        RenderedBackdrop(BackdropKey("sha", 1080, 2400, 8), ImageBitmap(135, 300))
                    } else {
                        null
                    },
                ) {
                    GlassSurface(Modifier.size(120.dp).testTag("surface"), pill = pill) {
                        Box(Modifier.size(10.dp))
                    }
                }
            }
        }
    }

    private fun info() = composeRule.onNodeWithTag("surface").fetchSemanticsNode().config[GlassSurfaceKey]

    @Test
    fun `a surface draws the resolved glass, no scrim at medium`() {
        show()
        val info = info()
        assertEquals(
            GlassSurfaceInfo(
                tint = 0.35f, radiusDp = 28f, scrimAlpha = 0f, pill = false, lens = true, rim = false,
                // A card is lensed with the glass radius.
                lensRadiusDp = 28f,
                layers = info.layers,
            ),
            info,
        )
        // REVERSED. This read assertNull: a card was its tint alone, because
        // #249 gave the ground to overlays only. #266 measured that branch at
        // 43.8 % of text/background pairs over 4.5:1, worst case 1.00:1, so a
        // card paints its ground too. Only the alpha tells the two apart now.
        assertEquals(GlassDefaults.LegibleFloor, info.layers.floor!!.alpha, 1f / 255f)
    }

    @Test
    fun `high contrast raises the tint and adds the scrim`() {
        show(Contrast.High)
        val info = info()
        assertEquals(0.5f, info.tint, 1e-4f)
        assertEquals(0.12f, info.scrimAlpha, 1e-4f)
    }

    @Test
    fun `a pill is a pill`() {
        show(pill = true)
        assertEquals(true, info().pill)
    }

    @Test
    fun `with a backdrop the surface draws its region`() {
        show(backdrop = true)
        composeRule.onNode(SemanticsMatcher.keyIsDefined(GlassBackdropRegion)).assertExists()
    }

    @Test
    fun `without a backdrop it is tint only, still a glass surface`() {
        show(backdrop = false)
        composeRule.onNode(SemanticsMatcher.keyIsDefined(GlassBackdropRegion)).assertDoesNotExist()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(GlassSurfaceKey)).assertExists()
    }

    @Test
    fun `every surface has the lens and no rim, a pill too`() {
        // REVERSED on the rim, under the name "every surface has the rim and
        // the lens, a pill too". #82 drew a sweep-gradient stroke all the way
        // round to suggest a lit edge; on a card that reads as light, on a
        // 32 dp chip it is a ring with a gradient in it, and this launcher is
        // mostly chips. The lens is untouched and is the control here: the
        // removal is of the outline, not of the material.
        show(pill = true)
        assertEquals(false, info().rim)
        assertEquals(true, info().lens)
    }

    /** Review on #98: a rectangle or a sheet was lensed as a pill, bending its corners. */
    @Test
    fun `a custom shape is lensed with its own radius, only the squircle as a pill`() {
        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    GlassSurface(
                        Modifier.size(120.dp).testTag("strip"),
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        lensRadius = 0.dp,
                    ) {}
                    GlassSurface(Modifier.size(52.dp).testTag("chip"), shape = androidx.compose.foundation.shape.CircleShape) {}
                }
            }
        }
        fun info(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().config[GlassSurfaceKey]
        assertEquals(0f, info("strip").lensRadiusDp)
        assertEquals(null, info("chip").lensRadiusDp)
    }

    @Test
    fun `a configured highlight paints only its cap and a zero lens stops bending`() {
        composeRule.setContent {
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(surface = Color.Black)) {
                CompositionLocalProvider(
                    LocalGlassStyle provides DefaultStyle.copy(
                        tint = 1f, radiusDp = 0f, specular = 1f, specularHeight = .1f, lensStrengthDp = 0f,
                    ),
                ) {
                    GlassSurface(Modifier.size(120.dp).testTag("surface")) {}
                }
            }
        }

        assertEquals(false, info().lens)
        val pixels = composeRule.onNodeWithTag("surface").captureToImage().toPixelMap()
        val center = pixels.width / 2
        assertTrue("top highlight is bright", pixels[center, 1].red > .5f)
        assertEquals("the highlight stays inside its cap", Color.Black, pixels[center, pixels.height / 5])
    }
}
