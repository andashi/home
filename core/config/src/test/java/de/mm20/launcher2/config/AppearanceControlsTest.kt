package de.mm20.launcher2.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceControlsTest {
    @Test
    fun `glass geometry and lighting keys enter the config contract`() {
        val result = ConfigParser.parse(
            """{"schemaVersion":2,"appearance":{"glass":{"specular":0.3,"specularHeight":0.5,"chipTintBoost":0.1,"lensBand":12,"lensStrength":4}}}""",
        )
        assertTrue(result.diagnostics.toString(), result.diagnostics.isEmpty())
        val glass = requireNotNull(result.config?.appearance?.glass)
        assertEquals(
            """{"specular":0.3,"specularHeight":0.5,"chipTintBoost":0.1,"lensBand":12.0,"lensStrength":4.0}""",
            ConfigParser.json.encodeToJsonElement(GlassConfig.serializer(), glass).toString(),
        )
    }

    @Test
    fun `glass rejects each out of range lighting or geometry value`() {
        val invalidValues = mapOf(
            "specular" to "1.1",
            "specularHeight" to "-0.01",
            "chipTintBoost" to "-0.1",
            "lensBand" to "65",
            "lensStrength" to "65",
        )
        for ((key, value) in invalidValues) {
            val result = ConfigParser.parse("""{"schemaVersion":2,"appearance":{"glass":{"$key":$value}}}""")
            assertTrue("rejected $key", result.diagnostics.any { it.severity == Severity.Error })
            assertTrue("reported path $key", result.diagnostics.any { it.path == "appearance.glass.$key" })
        }
    }

    @Test
    fun `a built in theme slug and an omitted glass field still read normally`() {
        val result = ConfigParser.parse(
            """{"schemaVersion":2,"appearance":{"theme":{"colors":"high-contrast"},"glass":{"blur":0}}}""",
        )
        assertTrue(result.diagnostics.toString(), result.diagnostics.isEmpty())
        assertEquals(ThemeColors.HighContrast, result.config?.appearance?.theme?.colors)
        assertEquals(GlassConfig(blur = 0f), result.config?.appearance?.glass)
    }

    @Test
    fun `an explicit palette augments a built in scheme and retains both color variants`() {
        val result = ConfigParser.parse(
            """{"schemaVersion":2,"appearance":{"theme":{"colors":"high-contrast","palette":{"light":{"primary":"#412620"},"dark":{"surface":"#21191F","onSurface":"#F9EAF2"}}}}}""",
        )
        assertTrue(result.diagnostics.toString(), result.diagnostics.isEmpty())
        val theme = requireNotNull(result.config?.appearance?.theme)
        assertEquals(ThemeColors.HighContrast, theme.colors)
        assertEquals(
            """{"colors":"high-contrast","palette":{"light":{"primary":"#412620"},"dark":{"surface":"#21191F","onSurface":"#F9EAF2"}}}""",
            ConfigParser.json.encodeToJsonElement(ThemeConfig.serializer(), theme).toString(),
        )
    }

    @Test
    fun `invalid color text is rejected with its variant and role`() {
        val result = ConfigParser.parse(
            """{"schemaVersion":2,"appearance":{"theme":{"palette":{"dark":{"primary":"#12ABZZ"}}}}}""",
        )
        assertTrue(result.diagnostics.toString(), !result.isSuccess)
        assertEquals("appearance.theme.palette.dark.primary", result.diagnostics.single().path)
    }

    @Test
    fun `an omitted palette is unmanaged, while an empty palette clears the active one`() {
        val active = ThemePaletteConfig(dark = ThemePaletteRoles(surface = "#21191F"))
        val state = ConfigState(themePalette = active)
        fun diff(theme: ThemeConfig) =
            ConfigDiffer.diff(LauncherConfig(2, appearance = AppearanceConfig(theme = theme)), state)

        assertEquals(active, state.toLauncherConfig().appearance?.theme?.palette)
        assertEquals(emptyList<ConfigMutation>(), diff(ThemeConfig()))
        assertEquals(emptyList<ConfigMutation>(), diff(ThemeConfig(palette = active)))
        assertEquals(
            listOf(ConfigMutation.SetTheme(palette = ThemePaletteConfig())),
            diff(ThemeConfig(palette = ThemePaletteConfig(light = ThemePaletteRoles()))),
        )
    }
}
