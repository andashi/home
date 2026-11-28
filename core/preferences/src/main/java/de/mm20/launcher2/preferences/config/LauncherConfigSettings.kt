package de.mm20.launcher2.preferences.config

import de.mm20.launcher2.config.SearchState
import de.mm20.launcher2.config.SearchResultLayout
import de.mm20.launcher2.config.ConfigMutation
import de.mm20.launcher2.config.ConfigState
import de.mm20.launcher2.config.Gesture
import de.mm20.launcher2.config.GestureActionName
import de.mm20.launcher2.config.GestureConfig
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.config.InSearchBarPosition
import de.mm20.launcher2.config.SearchBarPosition
import de.mm20.launcher2.config.SearchDefaults
import de.mm20.launcher2.config.ThemeColors
import de.mm20.launcher2.config.ThemeShapes
import de.mm20.launcher2.config.ThemeTypography
import de.mm20.launcher2.config.ThemeColorSource
import de.mm20.launcher2.config.SearchFilterItem
import de.mm20.launcher2.preferences.KeyboardFilterBarItem
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.config.ThemeMode
import de.mm20.launcher2.config.ThemePaletteConfig
import de.mm20.launcher2.preferences.BuiltInColorSchemes
import de.mm20.launcher2.preferences.BuiltInShapes
import de.mm20.launcher2.preferences.BuiltInTypography
import de.mm20.launcher2.preferences.ColorScheme
import de.mm20.launcher2.config.SystemBarIcons
import de.mm20.launcher2.preferences.ScreenOrientation
import de.mm20.launcher2.preferences.SystemBarColors
import de.mm20.launcher2.preferences.SearchBarColors
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.preferences.LauncherDataStore
import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Fork addition (Phase 2): settings-backed projection of [ConfigState] and
 * applier for the settings-backed [ConfigMutation]s produced by
 * `ConfigDiffer`. Lives in `:core:preferences` because [LauncherSettingsData]
 * has internal visibility.
 *
 * All writes go through [LauncherDataStore.updateAndAwait] (one awaited
 * DataStore update per [apply] call); the old fire-and-forget settings
 * setters are not used here.
 *
 * The interface is public so `:services:config` can depend on (and fake) it;
 * the implementation stays internal and is provided via Koin.
 */
interface LauncherConfigSettings {

    /**
     * Reads the settings-backed portion of [ConfigState]. Fields that are not
     * backed by settings (favorites, grid layouts, wallpaper) keep their
     * [ConfigState] defaults and must be filled by their respective
     * repositories.
     */
    suspend fun readState(): ConfigState

    /**
     * Applies [mutations] in a single awaited DataStore update. Mutations
     * that are not backed by settings ([ConfigMutation.SetFavorites],
     * [ConfigMutation.SetWallpaper]) are ignored here; they are handled by
     * their respective repositories.
     * [ConfigMutation.SetGrid] is split: `columns`, `locked` and `labels` land here,
     * `layouts` go to the grid repository.
     *
     * Returns [Unit] in the interface so consumers in other modules can fake
     * it (LauncherSettingsData has an internal constructor); the
     * implementation covariantly returns the updated settings data.
     */
    suspend fun apply(mutations: List<ConfigMutation>)

    /**
     * Applies [mutations] and returns the settings-backed state as written,
     * from the update itself rather than a later read (#3 slice 4): a setting
     * changed right after the write is not part of it.
     */
    suspend fun applyAndRead(mutations: List<ConfigMutation>): ConfigState {
        apply(mutations)
        return readState()
    }

    /**
     * Emits once on collection and then whenever the settings-backed state
     * changes, for write-back to follow (#3 slice 4). A write to a setting the
     * config does not cover emits nothing. The default emits once and never
     * again (#167): nothing emitted at all would hold back every write-back
     * the store combines this into.
     */
    fun changes(): Flow<Unit> = flowOf(Unit)

    /**
     * The searchable key each gesture that opens something opens (#3 slice 2).
     * [readState] has those gestures as null: only the store can tell an app
     * the file can name from a shortcut.
     */
    suspend fun readGestureLaunchKeys(): Map<Gesture, String> = emptyMap()

    /**
     * Writes the gestures in one awaited update: [actions] by name, [launches]
     * as the searchable key to open, which the store resolved from the
     * file's apps. A gesture in neither is left alone. Returns the settings
     * state as written, a launch as null the way [readState] has it.
     */
    suspend fun applyGestures(actions: Map<Gesture, GestureActionName>, launches: Map<Gesture, String>): ConfigState

    /**
     * The apps whose shortcuts search leaves out, as the launcher stores
     * them: `packageName:userSerial` (#229). [readState] does not carry
     * them: only the store can tell which profile a serial is.
     */
    suspend fun readShortcutBlocklist(): Set<String> = emptySet()

    /**
     * Rewrites the stored blocklist in one awaited update: [transform] gets
     * the list as the update commits, so what it keeps is current (review
     * on #235), not a copy read before.
     */
    suspend fun updateShortcutBlocklist(transform: (Set<String>) -> Set<String>)
}

/** `appearance.theme.colors` slug to the built-in scheme's id, one entry per slug. */
private val BuiltInColorIds = mapOf(
    ThemeColors.System to BuiltInColorSchemes.System,
    ThemeColors.BlackAndWhite to BuiltInColorSchemes.BlackAndWhite,
    ThemeColors.HighContrast to BuiltInColorSchemes.HighContrast,
)

/** `appearance.theme.shapes` slug to the built-in set's id. */
private val BuiltInShapeIds = mapOf(
    ThemeShapes.Default to BuiltInShapes.Default,
    ThemeShapes.Cut to BuiltInShapes.Cut,
    ThemeShapes.ExtraRound to BuiltInShapes.ExtraRound,
    ThemeShapes.Rect to BuiltInShapes.Rect,
)

/** `appearance.theme.typography` slug to the built-in typography's id. */
private val BuiltInTypographyIds = mapOf(
    ThemeTypography.GoogleSans to BuiltInTypography.GoogleSans,
    ThemeTypography.GoogleSansRounded to BuiltInTypography.GoogleSansRounded,
    ThemeTypography.System to BuiltInTypography.System,
    ThemeTypography.Serif to BuiltInTypography.Serif,
    ThemeTypography.Monospace to BuiltInTypography.Monospace,
)

internal class LauncherConfigSettingsImpl(
    private val dataStore: LauncherDataStore,
) : LauncherConfigSettings {

    // The launch keys and the shortcut blocklist too: the state carries
    // neither, the store reads them apart (#3 slice 2, #229).
    override fun changes(): Flow<Unit> =
        dataStore.data.map { Triple(stateOf(it), it.gestureLaunchKeys(), it.shortcutSearchBlocklist) }.distinctUntilChanged().map { }

    override suspend fun readState(): ConfigState = stateOf(dataStore.data.first())

    override suspend fun readGestureLaunchKeys(): Map<Gesture, String> = dataStore.data.first().gestureLaunchKeys()

    override suspend fun readShortcutBlocklist(): Set<String> = dataStore.data.first().shortcutSearchBlocklist

    override suspend fun updateShortcutBlocklist(transform: (Set<String>) -> Set<String>) {
        dataStore.updateAndAwait { it.copy(shortcutSearchBlocklist = transform(it.shortcutSearchBlocklist)) }
    }

    override suspend fun applyGestures(
        actions: Map<Gesture, GestureActionName>,
        launches: Map<Gesture, String>,
    ): ConfigState = stateOf(
        dataStore.updateAndAwait { current ->
            val written = actions.mapValues { (_, name) -> name.toGestureAction() } +
                launches.mapValues { (_, key) -> GestureAction.Launch(key) }
            written.entries.fold(current) { data, (gesture, action) -> data.withGesture(gesture, action) }
        }
    )

    private fun stateOf(data: LauncherSettingsData): ConfigState {
        return ConfigState(
            themedIcons = data.iconsThemed,
            enforceThemedIcons = data.iconsForceThemed,
            iconPack = data.iconsPack,
            iconSize = data.gridIconSize,
            adaptifyIcons = data.iconsAdaptify,
            badgeNotifications = data.badgesNotifications,
            badgeShortcuts = data.badgesShortcuts,
            badgeSuspendedApps = data.badgesSuspendedApps,
            glassBlur = data.glassBlur,
            glassTint = data.glassTint,
            glassRadius = data.glassRadius,
            glassFloor = data.glassFloor,
            glassContrast = data.glassContrast,
            glassWallpaperBlur = data.glassWallpaperBlur,
            glassSearchWallpaperBlur = data.glassSearchWallpaperBlur,
            glassScheme = data.glassScheme,
            glassSpecular = data.glassSpecular,
            glassSpecularHeight = data.glassSpecularHeight,
            glassChipTintBoost = data.glassChipTintBoost,
            glassLensBand = data.glassLensBand,
            glassLensStrength = data.glassLensStrength,
            themeMode = when (data.uiColorScheme) {
                ColorScheme.Light -> ThemeMode.Light
                ColorScheme.Dark -> ThemeMode.Dark
                ColorScheme.System -> ThemeMode.System
            },
            // A scheme a person made has no slug: null, and the file keeps its own.
            themeColors = BuiltInColorIds.entries.firstOrNull { it.value == data.uiColorsId }?.key,
            themeShapes = BuiltInShapeIds.entries.firstOrNull { it.value == data.uiShapesId }?.key,
            themeTypography = BuiltInTypographyIds.entries.firstOrNull { it.value == data.uiTypographyId }?.key,
            // The stored name says compat; what it does is pick the colour source (ColorScheme.kt).
            themeColorSource = if (data.uiCompatModeColors) ThemeColorSource.Wallpaper else ThemeColorSource.System,
            themePalette = data.uiThemePalette,
            // search (#91): upstream's own settings, which the search UI reads.
            search = SearchState(
                favorites = data.favoritesEnabled,
                allApps = data.searchAllApps,
                layout = if (data.gridList) SearchResultLayout.List else SearchResultLayout.Grid,
                labels = data.gridLabels,
                contacts = ContactsProvider in data.contactSearchProviders,
                shortcuts = data.shortcutSearchEnabled,
                filterBar = data.searchFilterBar,
                openKeyboard = data.searchBarKeyboard,
                launchOnEnter = data.searchLaunchOnEnter,
                reversed = data.searchResultsReversed,
                hiddenItemsButton = data.hiddenItemsShowButton,
                barPosition = when (data.searchBarBottomInSearch) {
                    true -> InSearchBarPosition.Bottom
                    false -> InSearchBarPosition.Top
                    null -> InSearchBarPosition.Follow
                },
                listIcons = data.gridListIcons,
                appDetails = data.appsShowDetails,
                contactsCallOnTap = data.contactSearchCallOnTap,
                frequentlyUsed = data.favoritesFrequentlyUsed,
                frequentlyUsedRows = data.favoritesFrequentlyUsedRows,
                favoritesEditButton = data.favoritesEditButton,
                compactTags = data.favoritesCompactTags,
                transliterator = when (val id = data.localeTransliterator) {
                    null -> SearchDefaults.TransliteratorOff
                    "" -> SearchDefaults.TransliteratorAuto
                    else -> id
                },
                // #229: the default filter, the four switches of SearchFilters.
                defaultFilter = data.searchFilter.toFilterItems(),
                filterBarItems = data.searchFilterBarItems.distinct().map { it.toFilterItem() },
            ),
            searchBarPosition = if (data.searchBarBottom) {
                SearchBarPosition.Bottom
            } else {
                SearchBarPosition.Top
            },
            // #3 slice 1: the fixed bar, the system bars, the rotation lock.
            searchBarFixed = data.searchBarFixed,
            searchBarHidden = data.searchBarStyle == SearchBarStyle.Hidden,
            searchBarColors = data.searchBarColors.toIcons(),
            statusBarHidden = data.systemBarsHideStatus,
            statusBarIcons = data.systemBarsStatusColors.toIcons(),
            navigationBarHidden = data.systemBarsHideNav,
            navigationBarIcons = data.systemBarsNavColors.toIcons(),
            // Anything but Auto locks portrait (LauncherScaffoldVM), a stored
            // Landscape from an older build included.
            rotationLocked = data.uiOrientation != ScreenOrientation.Auto,
            wallpaperDimmed = data.wallpaperDim,
            widgetsEnabled = data.homeScreenWidgets,
            gridColumns = data.homeGridColumns,
            gridLocked = data.homeGridLocked,
            gridLabels = data.homeGridLabels,
            gestures = Gesture.entries.associateWith { data.gesture(it).toConfig() },
        )
    }

    override suspend fun apply(mutations: List<ConfigMutation>) {
        applyAndReturn(mutations)
    }

    override suspend fun applyAndRead(mutations: List<ConfigMutation>): ConfigState = stateOf(applyAndReturn(mutations))

    /**
     * Rich variant of [apply] for in-module consumers/tests: returns the
     * updated settings data.
     */
    suspend fun applyAndReturn(mutations: List<ConfigMutation>): LauncherSettingsData {
        return dataStore.updateAndAwait { current ->
            mutations.fold(current) { acc, mutation -> acc.apply(mutation) }
        }
    }

    private fun LauncherSettingsData.apply(mutation: ConfigMutation): LauncherSettingsData {
        return when (mutation) {
            is ConfigMutation.SetIcons -> copy(
                iconsThemed = mutation.themed ?: iconsThemed,
                iconsForceThemed = mutation.enforceThemed ?: iconsForceThemed,
                iconsPack = mutation.pack ?: iconsPack,
                gridIconSize = mutation.size ?: gridIconSize,
                iconsAdaptify = mutation.adaptify ?: iconsAdaptify,
                badgesNotifications = mutation.badgeNotifications ?: badgesNotifications,
                badgesShortcuts = mutation.badgeShortcuts ?: badgesShortcuts,
                badgesSuspendedApps = mutation.badgeSuspendedApps ?: badgesSuspendedApps,
            )

            is ConfigMutation.SetSearchBarPosition -> copy(
                searchBarBottom = mutation.position == SearchBarPosition.Bottom,
            )

            is ConfigMutation.SetSearchBarFixed -> copy(searchBarFixed = mutation.fixed)

            is ConfigMutation.SetSearchBarHidden -> copy(
                searchBarStyle = if (mutation.hidden) SearchBarStyle.Hidden else SearchBarStyle.Transparent,
            )

            is ConfigMutation.SetSearchBarColors -> copy(searchBarColors = mutation.colors.toSearchBarColors())

            is ConfigMutation.SetSystemBars -> copy(
                systemBarsHideStatus = mutation.statusHidden ?: systemBarsHideStatus,
                systemBarsStatusColors = mutation.statusIcons?.toColors() ?: systemBarsStatusColors,
                systemBarsHideNav = mutation.navigationHidden ?: systemBarsHideNav,
                systemBarsNavColors = mutation.navigationIcons?.toColors() ?: systemBarsNavColors,
            )

            // What the settings screen's switch writes (HomescreenSettingsScreenVM).
            is ConfigMutation.SetRotationLock -> copy(
                uiOrientation = if (mutation.locked) ScreenOrientation.Portrait else ScreenOrientation.Auto,
            )

            is ConfigMutation.SetWidgetsEnabled -> copy(homeScreenWidgets = mutation.enabled)

            is ConfigMutation.SetWallpaperDim -> copy(wallpaperDim = mutation.dimmed)

            is ConfigMutation.SetGrid -> copy(
                homeGridColumns = mutation.columns ?: homeGridColumns,
                homeGridLocked = mutation.locked ?: homeGridLocked,
                homeGridLabels = mutation.labels ?: homeGridLabels,
            )

            is ConfigMutation.SetGlass -> copy(
                glassBlur = mutation.blur ?: glassBlur,
                glassTint = mutation.tint ?: glassTint,
                glassRadius = mutation.radius ?: glassRadius,
                glassFloor = mutation.floor ?: glassFloor,
                glassContrast = mutation.contrast ?: glassContrast,
                glassWallpaperBlur = mutation.wallpaperBlur ?: glassWallpaperBlur,
                glassSearchWallpaperBlur = mutation.searchWallpaperBlur ?: glassSearchWallpaperBlur,
                glassScheme = mutation.scheme ?: glassScheme,
                glassSpecular = mutation.specular ?: glassSpecular,
                glassSpecularHeight = mutation.specularHeight ?: glassSpecularHeight,
                glassChipTintBoost = mutation.chipTintBoost ?: glassChipTintBoost,
                glassLensBand = mutation.lensBand ?: glassLensBand,
                glassLensStrength = mutation.lensStrength ?: glassLensStrength,
            )

            is ConfigMutation.SetTheme -> copy(
                uiThemePalette = when (mutation.palette) {
                    null -> uiThemePalette
                    ThemePaletteConfig() -> null
                    else -> mutation.palette
                },
                uiColorScheme = when (mutation.mode) {
                    ThemeMode.Light -> ColorScheme.Light
                    ThemeMode.Dark -> ColorScheme.Dark
                    ThemeMode.System -> ColorScheme.System
                    null -> uiColorScheme
                },
                uiColorsId = mutation.colors?.let(BuiltInColorIds::getValue) ?: uiColorsId,
                uiShapesId = mutation.shapes?.let(BuiltInShapeIds::getValue) ?: uiShapesId,
                uiTypographyId = mutation.typography?.let(BuiltInTypographyIds::getValue) ?: uiTypographyId,
                uiCompatModeColors = mutation.colorSource?.let { it == ThemeColorSource.Wallpaper } ?: uiCompatModeColors,
            )

            is ConfigMutation.SetSearch -> with(mutation.search) {
                copy(
                    favoritesEnabled = favorites ?: favoritesEnabled,
                    searchAllApps = allApps ?: searchAllApps,
                    gridList = layout?.let { it == SearchResultLayout.List } ?: gridList,
                    gridLabels = labels ?: gridLabels,
                    // Only the device's own contacts are switched; another
                    // provider a user added stays as it is.
                    contactSearchProviders = when (contacts) {
                        true -> contactSearchProviders + ContactsProvider
                        false -> contactSearchProviders - ContactsProvider
                        null -> contactSearchProviders
                    },
                    shortcutSearchEnabled = shortcuts ?: shortcutSearchEnabled,
                    searchFilterBar = filterBar ?: searchFilterBar,
                    searchBarKeyboard = openKeyboard ?: searchBarKeyboard,
                    searchLaunchOnEnter = launchOnEnter ?: searchLaunchOnEnter,
                    searchResultsReversed = reversed ?: searchResultsReversed,
                    hiddenItemsShowButton = hiddenItemsButton ?: hiddenItemsShowButton,
                    searchBarBottomInSearch = when (barPosition) {
                        InSearchBarPosition.Bottom -> true
                        InSearchBarPosition.Top -> false
                        InSearchBarPosition.Follow -> null
                        null -> searchBarBottomInSearch
                    },
                    gridListIcons = listIcons ?: gridListIcons,
                    appsShowDetails = appDetails ?: appsShowDetails,
                    contactSearchCallOnTap = contactsCallOnTap ?: contactSearchCallOnTap,
                    favoritesFrequentlyUsed = frequentlyUsed ?: favoritesFrequentlyUsed,
                    favoritesFrequentlyUsedRows = frequentlyUsedRows ?: favoritesFrequentlyUsedRows,
                    favoritesEditButton = favoritesEditButton ?: this@apply.favoritesEditButton,
                    favoritesCompactTags = compactTags ?: favoritesCompactTags,
                    localeTransliterator = when (val id = transliterator) {
                        null -> localeTransliterator
                        SearchDefaults.TransliteratorOff -> null
                        SearchDefaults.TransliteratorAuto -> ""
                        else -> id
                    },
                    // #229: the whole value each, as the file states it.
                    searchFilter = defaultFilter?.toSearchFilters() ?: searchFilter,
                    searchFilterBarItems = filterBarItems?.map { it.toBarItem() } ?: searchFilterBarItems,
                )
            }

            // Gestures need the store to resolve their apps: applyGestures.
            is ConfigMutation.SetFavorites,
            is ConfigMutation.SetApps,
            is ConfigMutation.SetTags,
            is ConfigMutation.SetSearchActions,
            is ConfigMutation.SetWallpaper,
            is ConfigMutation.SetGestures,
            // Stored by user serial, which only the store can map: updateShortcutBlocklist.
            is ConfigMutation.SetShortcutsExcluded,
            -> this
        }
    }

}

private fun LauncherSettingsData.gesture(gesture: Gesture): GestureAction = when (gesture) {
    Gesture.SwipeDown -> gesturesSwipeDown
    Gesture.SwipeUp -> gesturesSwipeUp
    Gesture.SwipeLeft -> gesturesSwipeLeft
    Gesture.SwipeRight -> gesturesSwipeRight
    Gesture.DoubleTap -> gesturesDoubleTap
    Gesture.LongPress -> gesturesLongPress
    Gesture.HomeButton -> gesturesHomeButton
}

private fun LauncherSettingsData.withGesture(gesture: Gesture, action: GestureAction): LauncherSettingsData = when (gesture) {
    Gesture.SwipeDown -> copy(gesturesSwipeDown = action)
    Gesture.SwipeUp -> copy(gesturesSwipeUp = action)
    Gesture.SwipeLeft -> copy(gesturesSwipeLeft = action)
    Gesture.SwipeRight -> copy(gesturesSwipeRight = action)
    Gesture.DoubleTap -> copy(gesturesDoubleTap = action)
    Gesture.LongPress -> copy(gesturesLongPress = action)
    Gesture.HomeButton -> copy(gesturesHomeButton = action)
}

private fun LauncherSettingsData.gestureLaunchKeys(): Map<Gesture, String> = buildMap {
    for (gesture in Gesture.entries) (gesture(gesture) as? GestureAction.Launch)?.key?.let { put(gesture, it) }
}

/** The contract's action names; two types, since :core:config does not see :core:preferences. */
private val GestureActions: Map<GestureActionName, GestureAction> = mapOf(
    GestureActionName.None to GestureAction.NoAction,
    GestureActionName.Search to GestureAction.Search,
    GestureActionName.Notifications to GestureAction.Notifications,
    GestureActionName.QuickSettings to GestureAction.QuickSettings,
    GestureActionName.ScreenLock to GestureAction.ScreenLock,
    GestureActionName.PowerMenu to GestureAction.PowerMenu,
    GestureActionName.Recents to GestureAction.Recents,
    GestureActionName.LauncherSettings to GestureAction.LauncherSettings,
)

private fun GestureActionName.toGestureAction(): GestureAction = GestureActions.getValue(this)

/**
 * A stored action as the file names it. Null for what the file cannot name:
 * a launch (resolved by the store), the feed, the deprecated widget pages.
 */
private fun GestureAction.toConfig(): GestureConfig? = GestureNames[this]?.let { GestureConfig.Action(it) }

private val GestureNames: Map<GestureAction, GestureActionName> = GestureActions.entries.associate { (name, action) -> action to name }

/** The contact search provider for the device's own contacts (upstream's `local`). */
private const val ContactsProvider = "local"

/** The contract's name for upstream's bar icon colour; two enums, since :core:config does not see :core:preferences. */
private fun SystemBarColors.toIcons(): SystemBarIcons = when (this) {
    SystemBarColors.Auto -> SystemBarIcons.Auto
    SystemBarColors.Light -> SystemBarIcons.Light
    SystemBarColors.Dark -> SystemBarIcons.Dark
}

/** `home.searchBar.colors` (#229): the resting bar's content, in the system bars' words. */
private fun SearchBarColors.toIcons(): SystemBarIcons = when (this) {
    SearchBarColors.Auto -> SystemBarIcons.Auto
    SearchBarColors.Light -> SystemBarIcons.Light
    SearchBarColors.Dark -> SystemBarIcons.Dark
}

private fun SystemBarIcons.toSearchBarColors(): SearchBarColors = when (this) {
    SystemBarIcons.Auto -> SearchBarColors.Auto
    SystemBarIcons.Light -> SearchBarColors.Light
    SystemBarIcons.Dark -> SearchBarColors.Dark
}

private fun SystemBarIcons.toColors(): SystemBarColors = when (this) {
    SystemBarIcons.Auto -> SystemBarColors.Auto
    SystemBarIcons.Light -> SystemBarColors.Light
    SystemBarIcons.Dark -> SystemBarColors.Dark
}

// #229: the file's filter words and the settings' own types. The default filter
// is SearchFilters' four switches; the bar is KeyboardFilterBarItem, whose
// hidden-items entry the file calls `hidden`.

private fun SearchFilters.toFilterItems(): List<SearchFilterItem> = buildList {
    if (apps) add(SearchFilterItem.Apps)
    if (shortcuts) add(SearchFilterItem.Shortcuts)
    if (contacts) add(SearchFilterItem.Contacts)
    if (hiddenItems) add(SearchFilterItem.Hidden)
}

private fun List<SearchFilterItem>.toSearchFilters() = SearchFilters(
    apps = SearchFilterItem.Apps in this,
    shortcuts = SearchFilterItem.Shortcuts in this,
    contacts = SearchFilterItem.Contacts in this,
    hiddenItems = SearchFilterItem.Hidden in this,
)

private fun KeyboardFilterBarItem.toFilterItem() = when (this) {
    KeyboardFilterBarItem.Apps -> SearchFilterItem.Apps
    KeyboardFilterBarItem.Shortcuts -> SearchFilterItem.Shortcuts
    KeyboardFilterBarItem.Contacts -> SearchFilterItem.Contacts
    KeyboardFilterBarItem.HiddenResults -> SearchFilterItem.Hidden
}

private fun SearchFilterItem.toBarItem() = when (this) {
    SearchFilterItem.Apps -> KeyboardFilterBarItem.Apps
    SearchFilterItem.Shortcuts -> KeyboardFilterBarItem.Shortcuts
    SearchFilterItem.Contacts -> KeyboardFilterBarItem.Contacts
    SearchFilterItem.Hidden -> KeyboardFilterBarItem.HiddenResults
}
