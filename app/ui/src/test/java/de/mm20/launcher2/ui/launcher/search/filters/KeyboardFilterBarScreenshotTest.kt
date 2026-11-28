package de.mm20.launcher2.ui.launcher.search.filters

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.mm20.launcher2.preferences.KeyboardFilterBarItem
import de.mm20.launcher2.search.SearchFilters
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The bar of filters over the keyboard - the first picture of it at any test
 * level.
 *
 * It had none. In production it is gated on `WindowInsets.isImeVisible`
 * (LauncherScaffold), Robolectric cannot show a keyboard, and every L4
 * scenario dismisses the keyboard before capturing because it would cover
 * the results. So the one row of the search screen that is always under the
 * thumb was pinned by nothing at all: not its chips' size, not the colour
 * the glass hands them, not what being selected looks like.
 *
 * Composed directly here rather than through the scaffold, which is what
 * makes it capturable; the gate is the scaffold's, not the bar's.
 *
 * Over a gradient, because the bar carries no ground of its own (#266): its
 * words are on the chips, which bring theirs, and a bar that washed the
 * keyboard's edge in a band is what that fix removed. Light at one end and
 * dark at the other, so a chip that only reads over one of them shows it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardFilterBarScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val items = listOf(
        KeyboardFilterBarItem.Apps,
        KeyboardFilterBarItem.Shortcuts,
        KeyboardFilterBarItem.Contacts,
        KeyboardFilterBarItem.HiddenResults,
    )

    private fun bar(filters: SearchFilters) {
        composeRule.setContent {
            MaterialTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(Color(0xFFF2E4D8), Color(0xFF241018)))),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    KeyboardFilterBar(
                        filters = filters,
                        onFiltersChange = {},
                        items = items,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w412dp-h160dp-420dpi")
    fun nothingNarrowed() {
        // Every category on, which is the state the bar is in most of the
        // time: no chip is selected and the row is the one you scroll.
        bar(SearchFilters())
        composeRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "w412dp-h160dp-420dpi")
    fun appsOnly() {
        // One category on. The selected chip is a light pill with dark text
        // and a tick, so the state survives greyscale and does not rest on
        // colour (#108) - a picture is the only thing that can show that the
        // tick is actually drawn.
        bar(SearchFilters(apps = true, shortcuts = false, contacts = false))
        composeRule.onRoot().captureRoboImage()
    }
}
