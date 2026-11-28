package de.mm20.launcher2.ui.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import de.mm20.launcher2.config.ThemePaletteRoles
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePaletteTest {
    @Test
    fun `explicit roles reach the Material scheme and other roles keep their base value`() {
        val base = lightColorScheme(primary = Color.Green, surface = Color.White, onSurface = Color.Black)
        val result = base.withPalette(ThemePaletteRoles(primary = "#713B57", onSurface = "#241721"))
        assertEquals(Color(0xff713b57), result.primary)
        assertEquals(Color(0xff241721), result.onSurface)
        assertEquals(Color.White, result.surface)
        assertEquals(base, base.withPalette(null))
    }

    @Test
    fun `the dark palette supplies the actual glass surface and text roles`() {
        val result = darkColorScheme().withPalette(ThemePaletteRoles(surface = "#21191F", onSurface = "#F9EAF2"))
        assertEquals(Color(0xff21191f), result.surface)
        assertEquals(Color(0xfff9eaf2), result.onSurface)
    }
}
