package de.mm20.launcher2.config

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigStateMapperTest {

    private val dock = GridItemConfig(id = "dock", widget = "favorites", x = 0, y = 5, w = 4, h = 1)
    private val clock = GridItemConfig(
        id = "clock",
        widget = "com.android.deskclock/.DigitalAppWidgetProvider",
        x = 0, y = 0, w = 4, h = 2,
        profile = Profile.Personal,
        borderless = true, background = false, themeColors = true,
    )

    @Test
    fun `maps every state field into the config schema`() {
        val state = ConfigState(
            themedIcons = true,
            enforceThemedIcons = true,
            iconPack = "com.example.icons",
            iconSize = 56,
            adaptifyIcons = true,
            badgeNotifications = false,
            badgeShortcuts = false,
            badgeSuspendedApps = false,
            glassBlur = 16f,
            glassTint = 0.5f,
            glassRadius = 20f,
            // Deliberately not GlassDefaults.Floor: a fixture that equals the
            // default cannot tell "the mapper carried it" from "the mapper
            // dropped it and the default filled in".
            glassFloor = 0.6f,
            glassContrast = GlassContrast.High,
            glassWallpaperBlur = false,
            glassSearchWallpaperBlur = false,
            glassSpecular = 0.3f,
            glassSpecularHeight = 0.4f,
            glassChipTintBoost = 0.1f,
            glassLensBand = 12f,
            glassLensStrength = 4f,
            searchBarPosition = SearchBarPosition.Bottom,
            favorites = listOf(
                Favorite("com.example.app", Profile.Personal),
                Favorite("com.example.work", Profile.Work),
            ),
            widgetsEnabled = true,
            gridColumns = 5,
            gridLocked = true,
            gridLabels = false,
            gridLayouts = mapOf(
                "phone" to GridLayoutConfig(listOf(dock, clock)),
                "fold" to GridLayoutConfig(emptyList()),
            ),
        )

        val config = state.toLauncherConfig()

        assertEquals(ConfigMigrations.currentSchemaVersion, config.schemaVersion)
        assertEquals(
            IconsConfig(
                true, true, "com.example.icons", size = 56, adaptify = true,
                badges = IconBadgesConfig(notifications = false, shortcuts = false, suspendedApps = false),
            ),
            config.icons,
        )
        assertEquals(
            GlassConfig(
                16f, 0.5f, 20f, 0.6f, GlassContrast.High, wallpaperBlur = false, searchWallpaperBlur = false,
                scheme = GlassScheme.Wallpaper, specular = 0.3f, specularHeight = 0.4f, chipTintBoost = 0.1f,
                lensBand = 12f, lensStrength = 4f,
            ),
            config.appearance?.glass,
        )
        assertEquals(false, config.home?.grid?.labels)
        assertEquals(SearchBarPosition.Bottom, config.home?.searchBar?.position)
        assertEquals(state.favorites, config.home?.favorites)
        assertEquals(true, config.home?.widgets?.enabled)
        assertEquals(5, config.home?.grid?.columns)
        assertEquals(true, config.home?.grid?.locked)
        assertEquals(state.gridLayouts, config.home?.grid?.layouts)
    }

    @Test
    fun `wallpaper section is present only while a managed wallpaper is in effect`() {
        assertEquals(null, ConfigState().toLauncherConfig().appearance?.wallpaper)
        assertEquals(
            WallpaperConfig("home.jpg", WallpaperTarget.Lock),
            ConfigState(wallpaperImage = "home.jpg", wallpaperTarget = WallpaperTarget.Lock)
                .toLauncherConfig().appearance?.wallpaper,
        )
    }

    @Test
    fun `default state maps to defaults of the schema`() {
        val config = ConfigState().toLauncherConfig()

        assertNotNull(config.icons)
        // Fully populated with the defaults, so provisioning's read-back can
        // compare field by field without knowing them (#73).
        assertEquals(
            GlassConfig(
                GlassDefaults.Blur, GlassDefaults.Tint, GlassDefaults.Radius, GlassDefaults.Floor,
                GlassDefaults.Contrast, GlassDefaults.WallpaperBlur, GlassDefaults.SearchWallpaperBlur, GlassDefaults.Scheme,
                GlassDefaults.Specular, GlassDefaults.SpecularHeight, GlassDefaults.ChipTintBoost,
                GlassDefaults.LensBand, GlassDefaults.LensStrength,
            ),
            config.appearance?.glass,
        )
        assertEquals(GlassDefaults.Labels, config.home?.grid?.labels)
        assertNotNull(config.home?.searchBar)
        assertNotNull(config.home?.favorites)
        assertNotNull(config.home?.widgets)
        assertNotNull(config.home?.grid)
        assertEquals(4, config.home?.grid?.columns)
        assertEquals(false, config.home?.grid?.locked)
        assertNotNull(config.home?.grid?.layouts)
    }

    /** Served complete, like glass: a host compares field by field without knowing the defaults. */
    @Test
    fun `the icons read-back carries size, adaptify and every badge by default`() {
        assertEquals(
            IconsConfig(
                themed = true, enforceThemed = false, pack = null, size = 48, adaptify = false,
                badges = IconBadgesConfig(notifications = true, shortcuts = true, suspendedApps = true),
            ),
            ConfigState().toLauncherConfig().icons,
        )
    }

    /** Served complete, like glass: a host compares field by field without knowing the defaults. */
    @Test
    fun `the home and system bar read-back carries every key, defaults and set values alike`() {
        val defaults = ConfigState().toLauncherConfig()
        assertEquals(false, defaults.home?.searchBar?.fixed)
        assertEquals(false, defaults.home?.lockRotation)
        assertEquals(
            SystemBarsConfig(
                statusBar = StatusBarConfig(hidden = false, icons = SystemBarIcons.Auto),
                navigationBar = NavigationBarConfig(hidden = false, icons = SystemBarIcons.Auto),
            ),
            defaults.appearance?.systemBars,
        )

        val set = ConfigState(
            searchBarFixed = true, rotationLocked = true,
            statusBarHidden = true, statusBarIcons = SystemBarIcons.Dark,
            navigationBarHidden = true, navigationBarIcons = SystemBarIcons.Light,
        ).toLauncherConfig()
        assertEquals(true, set.home?.searchBar?.fixed)
        assertEquals(true, set.home?.lockRotation)
        assertEquals(
            SystemBarsConfig(
                statusBar = StatusBarConfig(hidden = true, icons = SystemBarIcons.Dark),
                navigationBar = NavigationBarConfig(hidden = true, icons = SystemBarIcons.Light),
            ),
            set.appearance?.systemBars,
        )
    }

    @Test
    fun `serialized mapping round-trips through the parser and diffs to nothing`() {
        val state = ConfigState(
            themedIcons = true,
            iconPack = "com.example.icons",
            glassTint = 0.2f,
            glassContrast = GlassContrast.Low,
            gridLabels = false,
            favorites = listOf(Favorite("com.example.app")),
            widgetsEnabled = true,
            gridLayouts = mapOf("phone" to GridLayoutConfig(listOf(dock, clock))),
        )

        val serialized = ConfigParser.json.encodeToString(
            LauncherConfig.serializer(),
            state.toLauncherConfig(),
        )
        val parseResult = ConfigParser.parse(serialized)

        assertNotNull(parseResult.config)
        assertTrue(parseResult.diagnostics.none { it.severity == Severity.Error })
        assertEquals(emptyList<ConfigMutation>(), ConfigDiffer.diff(parseResult.config!!, state))
    }

    @Test
    fun `the read-back carries every item with full geometry`() {
        // D3: the read-back is a document one can paste into the dotfiles, so
        // nothing in it may be left for the launcher to fill in.
        val state = ConfigState(gridLayouts = mapOf("phone" to GridLayoutConfig(listOf(dock, clock))))

        val items = state.toLauncherConfig().home?.grid?.layouts?.get("phone")?.items

        assertNotNull(items)
        assertTrue(items!!.all { it.hasGeometry })
    }

    @Test
    fun `the read-back no longer serves transparency`() {
        val serialized = ConfigParser.json.encodeToString(LauncherConfig.serializer(), ConfigState().toLauncherConfig())

        assertTrue(serialized, !serialized.contains("transparency"))
    }

    /**
     * `appearance.theme` reads back complete; a custom colour scheme the file
     * cannot name reads back without `colors`, so write-back leaves the key
     * as the file wrote it (#3 slice 3).
     */
    @Test
    fun `the theme reads back, a custom colour scheme without colors`() {
        assertEquals(
            ThemeConfig(ThemeMode.System, ThemeColors.System, ThemeShapes.Default, ThemeTypography.GoogleSans, ThemeColorSource.System),
            ConfigState().toLauncherConfig().appearance?.theme,
        )
        assertEquals(
            ThemeConfig(ThemeMode.Dark, ThemeColors.HighContrast, ThemeShapes.Default, ThemeTypography.GoogleSans, ThemeColorSource.System),
            ConfigState(themeMode = ThemeMode.Dark, themeColors = ThemeColors.HighContrast).toLauncherConfig().appearance?.theme,
        )
        val custom = ConfigState(themeColors = null).toLauncherConfig()
        assertEquals(ThemeConfig(ThemeMode.System, null, ThemeShapes.Default, ThemeTypography.GoogleSans, ThemeColorSource.System), custom.appearance?.theme)
        // The theme's key only: home.searchBar.colors is another key of that name (#229).
        val served = ConfigParser.json.encodeToJsonElement(LauncherConfig.serializer(), custom)
            .jsonObject.getValue("appearance").jsonObject.getValue("theme").jsonObject
        assertTrue(served.toString(), "colors" !in served)
    }

    /** Shapes and typography as the colours: the default set, and none for a person's own. */
    @Test
    fun `shapes and typography read back, a person's own set without the key`() {
        val theme = ConfigState().toLauncherConfig().appearance?.theme
        assertEquals(ThemeShapes.Default, theme?.shapes)
        assertEquals(ThemeTypography.GoogleSans, theme?.typography)
        assertEquals(
            ThemeShapes.Cut to ThemeTypography.Monospace,
            ConfigState(themeShapes = ThemeShapes.Cut, themeTypography = ThemeTypography.Monospace).toLauncherConfig()
                .appearance?.theme?.let { it.shapes to it.typography },
        )
        val own = ConfigParser.json.encodeToString(
            LauncherConfig.serializer(), ConfigState(themeShapes = null, themeTypography = null).toLauncherConfig(),
        )
        assertTrue(own, !own.contains("\"shapes\"") && !own.contains("\"typography\""))
    }

    /** The documented defaults (#73, #24) are what an empty state reads back as. */
    @Test
    fun `the glass defaults are the documented ones`() {
        assertEquals(24f, GlassDefaults.Blur)
        // 0.35 before #82, 0.12 until the see-through default (2026-11-28).
        assertEquals(0.22f, GlassDefaults.Tint)
        // No ground by default; the measured legible value stays named.
        assertEquals(0f, GlassDefaults.Floor)
        assertEquals(0.76f, GlassDefaults.LegibleFloor)
        assertEquals(true, GlassDefaults.WallpaperBlur)
        // Search is an overlay: blurred by default even when home is sharp (#91).
        assertEquals(true, GlassDefaults.SearchWallpaperBlur)
        assertEquals(28f, GlassDefaults.Radius)
        assertEquals(GlassContrast.Medium, GlassDefaults.Contrast)
        assertEquals(true, GlassDefaults.Labels)
    }

    /** `search` (#91) is always served complete, so a host compares it key by key. */
    @Test
    fun `search is fully populated, defaults and set values alike`() {
        val defaults = ConfigState().toLauncherConfig().search
        assertEquals(
            SearchConfig(
                favorites = true, allApps = true, layout = SearchResultLayout.Grid, labels = true,
                contacts = true, shortcuts = true, filterBar = true, openKeyboard = true,
                launchOnEnter = true, reversed = false, hiddenItemsButton = false,
                barPosition = InSearchBarPosition.Follow, listIcons = true, appDetails = true,
                contactsCallOnTap = false,
                frequentlyUsed = true, frequentlyUsedRows = 1, favoritesEditButton = true,
                compactTags = false, transliterator = "auto",
                defaultFilter = listOf(SearchFilterItem.Apps, SearchFilterItem.Shortcuts, SearchFilterItem.Contacts),
                filterBarItems = SearchFilterItem.entries,
                shortcutsExcluded = emptyList(),
            ),
            defaults,
        )
        val set = ConfigState(
            search = SearchState(
                layout = SearchResultLayout.List, reversed = true, listIcons = false, appDetails = false,
                contactsCallOnTap = true,
                frequentlyUsed = false, frequentlyUsedRows = 3, favoritesEditButton = false,
                compactTags = true, transliterator = "Any-Latin",
            ),
        ).toLauncherConfig().search
        assertEquals(SearchResultLayout.List, set?.layout)
        assertEquals(true, set?.reversed)
        assertEquals(false, set?.listIcons)
        assertEquals(false, set?.appDetails)
        assertEquals(true, set?.contactsCallOnTap)
        assertEquals(false, set?.frequentlyUsed)
        assertEquals(3, set?.frequentlyUsedRows)
        assertEquals(false, set?.favoritesEditButton)
        assertEquals(true, set?.compactTags)
        assertEquals("Any-Latin", set?.transliterator)
    }

    /** #3 D6: following is a value now, so the read-back serves it and `search` is complete. */
    @Test
    fun `search barPosition reads back follow while search follows the home bar`() {
        val served = ConfigParser.json.encodeToString(LauncherConfig.serializer(), ConfigState().toLauncherConfig())

        assertTrue(served, Regex(""""barPosition":\s*"follow"""").containsMatchIn(served))
    }

    /** #107, #3 D6: a set position is served as set (follow, the default, is checked above). */
    @Test
    fun `search barPosition is served as set`() {
        assertEquals(
            InSearchBarPosition.Bottom,
            ConfigState(search = SearchState(barPosition = InSearchBarPosition.Bottom)).toLauncherConfig().search?.barPosition,
        )
    }

    /** Today's behavior: a file without `search` changes nothing (#91). */
    @Test
    fun `the search defaults are today's behavior`() {
        assertEquals(true, SearchDefaults.Favorites)
        assertEquals(true, SearchDefaults.AllApps)
        assertEquals(SearchResultLayout.Grid, SearchDefaults.Layout)
        assertEquals(true, SearchDefaults.Labels)
        assertEquals(true, SearchDefaults.Contacts)
        assertEquals(true, SearchDefaults.Shortcuts)
        assertEquals(true, SearchDefaults.FilterBar)
        assertEquals(true, SearchDefaults.OpenKeyboard)
        assertEquals(true, SearchDefaults.LaunchOnEnter)
        assertEquals(false, SearchDefaults.Reversed)
        assertEquals(false, SearchDefaults.HiddenItemsButton)
    }
}
