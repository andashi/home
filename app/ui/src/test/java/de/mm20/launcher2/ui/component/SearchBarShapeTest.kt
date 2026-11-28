package de.mm20.launcher2.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.mm20.launcher2.preferences.SearchBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The glass search bar keeps its corners when it grows.
 *
 * It was a pill - corners half its height - whenever search was not
 * "active", and typing leaves it raised, not active. So when the row of
 * actions appeared under the field (Web search and the like) the bar grew
 * to two rows and its ends became half-circles of half that height: the
 * magnifier and the first chip sat inside the curve, and the shape jumped
 * as the row came and went. Measured on the device on 2026-11-28.
 *
 * Read from the pixels the bar draws: a point 6 dp in and 16 dp down is
 * inside corners of 24 dp - half a row, a pill while the bar is one row -
 * and outside the half-circle a two-row pill draws.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchBarShapeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun pixels(actionsRow: Boolean): Pair<Color, Color> {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.background(Color.White).width(400.dp)) {
                    SearchBar(
                        modifier = Modifier.testTag("bar"),
                        style = SearchBarStyle.Transparent,
                        level = SearchBarLevel.Raised,
                        value = "ffm",
                        onValueChange = {},
                        glass = true,
                        actions = { if (actionsRow) Box(Modifier.fillMaxWidth().height(56.dp)) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val image = composeRule.onNodeWithTag("bar").captureToImage().toPixelMap()
        val px = { dp: Int -> (dp * composeRule.density.density).toInt() }
        // Same height, so the same specular: only the corner can differ.
        return image[px(6), px(16)] to image[px(100), px(16)]
    }

    @Test
    fun `with a row of actions the corners stay those of one row`() {
        val (corner, middle) = pixels(actionsRow = true)
        assertNotEquals("the middle is glass", Color.White, middle)
        assertEquals("6 dp in, 16 dp down is glass, not the half-circle's outside", middle, corner)
    }

    @Test
    fun `one row is still a pill`() {
        // Control: the same point on a one-row bar is inside the pill too, so
        // this passes in both states; a radius larger than half a row would
        // not cut it - only one smaller than 24 dp would change it.
        val (corner, middle) = pixels(actionsRow = false)
        assertEquals(middle, corner)
    }
}
