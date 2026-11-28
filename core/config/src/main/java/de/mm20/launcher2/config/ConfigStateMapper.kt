package de.mm20.launcher2.config

/**
 * Fork addition (Phase 2, ADR 0003): maps the effective launcher state back
 * into the public [LauncherConfig] schema. This is the read-back half of the
 * convergence loop: the state provider serves
 * `ConfigParser.json.encodeToString(LauncherConfig.serializer(), state.toLauncherConfig())`,
 * so a provisioning script can push a config and assert equality against the
 * same schema it writes.
 *
 * Unlike a hand-written config document, the mapped config is fully populated
 * (every section present, no null fields except genuinely unset values like
 * the icon pack). `appearance.glass` is always complete, defaults filled in,
 * so a host compares field by field without knowing them. The one optional section is
 * `appearance.wallpaper`: present only while a config-managed wallpaper is in
 * effect, absent otherwise. `home.grid` carries every item with its full
 * geometry, which is what makes the read-back a document one can paste into
 * the dotfiles (D3).
 */
fun ConfigState.toLauncherConfig(): LauncherConfig {
    return LauncherConfig(
        schemaVersion = ConfigMigrations.currentSchemaVersion,
        // Always complete, so a host compares it key by key (#91).
        search = SearchConfig(
            favorites = search.favorites,
            allApps = search.allApps,
            layout = search.layout,
            labels = search.labels,
            contacts = search.contacts,
            shortcuts = search.shortcuts,
            filterBar = search.filterBar,
            openKeyboard = search.openKeyboard,
            launchOnEnter = search.launchOnEnter,
            reversed = search.reversed,
            hiddenItemsButton = search.hiddenItemsButton,
            // Following the home bar is a value too (#3 D6), so `search` stays complete.
            barPosition = search.barPosition,
            // The actions in effect (#106).
            actions = searchActions,
            listIcons = search.listIcons,
            appDetails = search.appDetails,
            contactsCallOnTap = search.contactsCallOnTap,
            frequentlyUsed = search.frequentlyUsed,
            frequentlyUsedRows = search.frequentlyUsedRows,
            favoritesEditButton = search.favoritesEditButton,
            compactTags = search.compactTags,
            transliterator = search.transliterator,
            // In the canonical order: it is a set, and the file reads the same either way.
            defaultFilter = SearchFilterItem.entries.filter { it in search.defaultFilter },
            filterBarItems = search.filterBarItems,
            shortcutsExcluded = shortcutsExcluded.sortedWith(compareBy<Favorite>({ it.profile }, { it.packageName })),
        ),
        icons = IconsConfig(
            themed = themedIcons,
            enforceThemed = enforceThemedIcons,
            pack = iconPack,
            size = iconSize,
            adaptify = adaptifyIcons,
            // Complete, like glass (#3 slice 1).
            badges = IconBadgesConfig(
                notifications = badgeNotifications,
                shortcuts = badgeShortcuts,
                suspendedApps = badgeSuspendedApps,
            ),
        ),
        appearance = AppearanceConfig(
            glass = GlassConfig(
                blur = glassBlur,
                tint = glassTint,
                radius = glassRadius,
                floor = glassFloor,
                contrast = glassContrast,
                wallpaperBlur = glassWallpaperBlur,
                searchWallpaperBlur = glassSearchWallpaperBlur,
                scheme = glassScheme,
                specular = glassSpecular,
                specularHeight = glassSpecularHeight,
                chipTintBoost = glassChipTintBoost,
                lensBand = glassLensBand,
                lensStrength = glassLensStrength,
            ),
            // Only while a managed wallpaper is in effect; a generated config
            // without the key must compare equal to the read-back.
            wallpaper = wallpaperImage?.let { WallpaperConfig(image = it, target = wallpaperTarget) },
            // Complete, except a colour scheme a person made, which has no slug.
            theme = ThemeConfig(
                mode = themeMode, colors = themeColors, shapes = themeShapes, typography = themeTypography,
                colorSource = themeColorSource, palette = themePalette,
            ),
            // Complete, like glass (#3 slice 1).
            systemBars = SystemBarsConfig(
                statusBar = StatusBarConfig(hidden = statusBarHidden, icons = statusBarIcons),
                navigationBar = NavigationBarConfig(hidden = navigationBarHidden, icons = navigationBarIcons),
            ),
            dimWallpaper = wallpaperDimmed,
        ),
        home = HomeConfig(
            searchBar = SearchBarConfig(
                position = searchBarPosition, fixed = searchBarFixed, hidden = searchBarHidden, colors = searchBarColors,
            ),
            favorites = favorites,
            widgets = WidgetsConfig(enabled = widgetsEnabled),
            grid = GridConfig(
                columns = gridColumns,
                locked = gridLocked,
                layouts = gridLayouts,
                labels = gridLabels,
            ),
            lockRotation = rotationLocked,
        ),
        // Always present, so the read-back is a document that can be pasted
        // as it is; an empty list is a device without customizations.
        apps = apps.normalizedApps(),
        tags = tags.normalizedTags(),
        // Every gesture the file can name; one it cannot is left out (#3 slice 2).
        gestures = GesturesConfig.of(gestures),
    )
}
