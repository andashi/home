package de.mm20.launcher2.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.launcher.glass.GlassSurfaceKey
import de.mm20.launcher2.ui.locals.LocalPreferDarkContentOverWallpaper
import de.mm20.launcher2.ui.theme.LauncherColorSchemes
import de.mm20.launcher2.ui.theme.LocalLauncherColorSchemes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The glass search bar's text and the ground under it come from ONE scheme,
 * at every level, in every style, in either theme, over either wallpaper.
 *
 * This test used to assert the opposite rule, and it was right when it was
 * written: at rest the bar had no ground, its text sat on the wallpaper, and
 * white or translucent black chosen by the wallpaper was the legible answer
 * (#229) - 7.17 to 17.04:1 against 1.16:1 for a theme colour.
 *
 * #266 put a ground under every surface that carries text, and from then on
 * the text no longer sits on the wallpaper but on that ground. The ground is
 * painted from the glass's scheme; the text kept being chosen elsewhere -
 * white at rest, the THEME's onSurface once raised. Wherever the two
 * disagree the bar is unreadable: the home golden on a light wallpaper drew
 * "Search" in white on a light ground, and a search-bar colour setting other
 * than Auto, or a theme whose brightness differs from the wallpaper's, puts
 * dark text on a dark ground. So the assertion that reversed is the resting
 * one: it was "white, or black at 180, by the wallpaper"; it is now "the
 * onSurface of the scheme the ground is painted in".
 *
 * `darkColors` - the bar's own colour choice, Auto meaning the wallpaper's -
 * keeps its meaning: it picks which scheme the bar's glass is, ground and
 * text together, instead of recolouring text over a ground it did not pick.
 *
 * Both halves are read from the consumer: the colour the bar hands its
 * content, through the menu slot, and the ground the surface reports it
 * paints. A rule that held only for one of them would leave the other free.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchBarRestingColorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val light = lightColorScheme()
    private val dark = darkColorScheme()

    private data class Case(
        val style: SearchBarStyle,
        val darkTheme: Boolean,
        val darkContentOverWallpaper: Boolean,
        val darkColors: Boolean,
        val level: SearchBarLevel,
    ) {
        val tag get() = "bar-${style}-$darkTheme-$darkContentOverWallpaper-$darkColors-$level"
        override fun toString() =
            "$style, ${if (darkTheme) "dark" else "light"} theme, " +
                "${if (darkContentOverWallpaper) "light" else "dark"} wallpaper, darkColors=$darkColors, $level"
    }

    private val cases = SearchBarStyle.entries.flatMap { style ->
        listOf(false, true).flatMap { theme ->
            listOf(false, true).flatMap { wallpaper ->
                listOf(false, true).flatMap { darkColors ->
                    SearchBarLevel.entries.map { Case(style, theme, wallpaper, darkColors, it) }
                }
            }
        }
    }

    @Test
    fun `text and ground come from one scheme`() {
        val handed = mutableMapOf<Case, Color>()
        composeRule.setContent {
            Column {
                for (case in cases) {
                    val schemes = LauncherColorSchemes(light = light, dark = dark, darkTheme = case.darkTheme)
                    CompositionLocalProvider(
                        LocalLauncherColorSchemes provides schemes,
                        LocalPreferDarkContentOverWallpaper provides case.darkContentOverWallpaper,
                    ) {
                        MaterialTheme(colorScheme = schemes.theme) {
                            SearchBar(
                                modifier = Modifier.testTag(case.tag),
                                style = case.style,
                                level = case.level,
                                value = "",
                                onValueChange = {},
                                darkColors = case.darkColors,
                                glass = true,
                                menu = { handed[case] = LocalContentColor.current },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals("cases composed", cases.toSet(), handed.keys)

        val wrong = cases.mapNotNull { case ->
            // Dark content means the light scheme: light ground, dark text.
            val scheme = if (case.darkColors) light else dark
            // The glass's colour is read from its tint, which every surface
            // paints; the ground under it exists only where one is configured.
            val layers = composeRule.onNodeWithTag(case.tag).fetchSemanticsNode()
                .config[GlassSurfaceKey].layers
            val problems = buildList {
                if (handed[case] != scheme.onSurface) add("text ${handed[case]}, expected ${scheme.onSurface}")
                if (layers.tint.copy(alpha = 1f) != scheme.surface) add("glass ${layers.tint}, expected ${scheme.surface}")
                layers.floor?.let { if (it.copy(alpha = 1f) != scheme.surface) add("ground $it, expected ${scheme.surface}") }
            }
            if (problems.isEmpty()) null else "$case: ${problems.joinToString("; ")}"
        }
        assertEquals("bars whose text and ground disagree", emptyList<String>(), wrong)
    }
}
