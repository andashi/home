package de.mm20.launcher2.ui.launcher.search

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.homegrid.HomeGridGeometry
import de.mm20.launcher2.homegrid.SearchLayout
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.common.FavoritesRow
import de.mm20.launcher2.ui.component.Banner
import de.mm20.launcher2.ui.launcher.glass.GlassSurface
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.launcher.search.contacts.ContactResults
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavorites
import de.mm20.launcher2.ui.launcher.search.favorites.SearchFavoritesVM
import de.mm20.launcher2.ui.launcher.search.filters.SearchFilters
import de.mm20.launcher2.ui.launcher.search.shortcut.ShortcutResults
import de.mm20.launcher2.ui.launcher.sheets.HiddenItemsSheet
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.locals.LocalGridSettings
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.zip

/**
 * Whether something was typed and no provider had anything for it.
 *
 * Search used to emit nothing in that case, so the results area looked
 * exactly as it does before anyone types and the two states could not be told
 * apart - the blank screen left open whether the launcher had searched at all.
 *
 * The search actions are deliberately not among the arguments. The web search
 * chip is built for every query whatever it says, so counting it would mean a
 * query is never "not found".
 *
 * Every result category is named here rather than taken as a vararg, so the
 * list is readable at a glance. **It is not enforced:** a category added
 * elsewhere does not break this signature, and forgetting it here would say
 * "nothing matches" over results that are on screen. A new category belongs in
 * this list and in [nothingFoundOverEveryCategory]'s fixture on the same day.
 */
internal fun nothingFound(
    /**
     * Whether the lists hold the answer to the query on screen. A new query
     * is published before its search delivers, and the lists then still hold
     * the previous query's results - after a query that matched nothing,
     * empty ones. Without this the banner named the new query as not found
     * while its search was still running.
     */
    answered: Boolean,
    searchEmpty: Boolean,
    apps: Collection<*>,
    workApps: Collection<*>,
    privateApps: Collection<*>,
    shortcuts: Collection<*>,
    contacts: Collection<*>,
    hidden: Collection<*>,
): Boolean = answered && !searchEmpty &&
    apps.isEmpty() && workApps.isEmpty() && privateApps.isEmpty() &&
    shortcuts.isEmpty() && contacts.isEmpty() && hidden.isEmpty()

@Composable
fun SearchColumn(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    /** The results pane's list on a fold's inner display (#91); unused in one column. */
    resultsState: LazyListState = rememberLazyListState(),
    /** Whether two panes are shown, so the caller counts [resultsState] only then. */
    onTwoPaneChange: (Boolean) -> Unit = {},
    reverse: Boolean = false,
    userScrollEnabled: Boolean = true,
    onHideKeyboard: () -> Unit = {},
) {

    val showList = LocalGridSettings.current.showList
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: SearchVM = viewModel()
    val homeGridColumns by viewModel.homeGridColumns.collectAsState(4)

    val favoritesVM: SearchFavoritesVM = viewModel()
    val favoritesRow by favoritesVM.row.collectAsState(FavoritesRow.Empty)

    val hideFavs by viewModel.hideFavorites
    val favoritesEnabled by viewModel.favoritesEnabled.collectAsState(false)
    val allAppsEnabled by viewModel.allAppsEnabled.collectAsState(false)

    val apps = viewModel.appResults
    val workApps = viewModel.workAppResults
    val privateApps = viewModel.privateSpaceAppResults
    val profiles by viewModel.profiles.collectAsState(emptyList())
    val profileStates by viewModel.profileStates.collectAsState(emptyMap())

    val appShortcuts = viewModel.appShortcutResults
    val contacts = viewModel.contactResults
    val hiddenResults = viewModel.hiddenResults

    val bestMatch by viewModel.bestMatch

    val query by viewModel.searchQuery
    val isSearchEmpty by viewModel.isSearchEmpty

    val missingShortcutsPermission by viewModel.missingAppShortcutPermission.collectAsState(false)
    val missingContactsPermission by viewModel.missingContactsPermission.collectAsState(false)
    val hasProfilesPermission by viewModel.hasProfilesPermission.collectAsState(false)

    val pinnedTags by favoritesVM.pinnedTags.collectAsState(emptyList())
    val selectedTag by favoritesVM.selectedTag.collectAsState(null)
    val compactTags by favoritesVM.compactTags.collectAsState(false)
    val favoritesEditButton by favoritesVM.showEditButton.collectAsState(false)
    val favoritesTagsExpanded by favoritesVM.tagsExpanded.collectAsState(false)

    val expandedCategory: SearchCategory? by viewModel.expandedCategory

    var selectedAppProfileIndex by remember { mutableIntStateOf(-1) }
    var selectedAppIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedContactIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedShortcutIndex: Int by remember(query) { mutableIntStateOf(-1) }

    val showFilters by viewModel.showFilters

    LaunchedEffect(profiles) {
        var previousState: Profile.State? = null
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.profileStates.map { it[Profile.Type.Private] }.collect {

                if (it == previousState) return@collect
                previousState = it

                viewModel.search("")

                if (it?.locked == false && !it.hidden) {
                    val index = profiles.indexOfFirst { p -> p.type == Profile.Type.Private }
                    if (index != -1) {
                        selectedAppProfileIndex = index
                    }
                }
            }
        }
    }

    // Search lays out on the home grid (#91): the same width the home grid
    // derives its geometry from - this column's inner width, minus the
    // system insets - gives the same columns at the same pitch.
    BoxWithConstraints(modifier.padding(horizontal = 8.dp)) {
        val layoutDirection = LocalLayoutDirection.current
        val insetStart = paddingValues.calculateStartPadding(layoutDirection)
        val insetEnd = paddingValues.calculateEndPadding(layoutDirection)
        // Exactly what the results pane below would put on screen. The second
        // pane exists to keep shortcuts and contacts off the apps' half of the
        // hinge; with nothing to keep there, it only took the half away.
        val otherResults = showFilters || (
            !isSearchEmpty && (
                appShortcuts.isNotEmpty() || contacts.isNotEmpty() ||
                    missingShortcutsPermission || missingContactsPermission
                )
            )
        val nothingFound = nothingFound(
            answered = viewModel.answeredQuery.value == query,
            searchEmpty = isSearchEmpty,
            apps = apps,
            workApps = workApps,
            privateApps = privateApps,
            shortcuts = appShortcuts,
            contacts = contacts,
            hidden = hiddenResults,
        )
        val layout = remember(
            viewModel.formFactor, homeGridColumns, maxWidth, insetStart, insetEnd, otherResults,
        ) {
            SearchLayout.from(
                HomeGridGeometry.derive(
                    viewModel.formFactor,
                    homeGridColumns,
                    (maxWidth - insetStart - insetEnd).value,
                    maxHeight.value,
                ),
                otherResults = otherResults,
            )
        }
        val twoPane = layout is SearchLayout.TwoPane
        LaunchedEffect(twoPane) { onTwoPaneChange(twoPane) }
        // The panes are placed in the grid area; the vertical insets stay
        // content padding, so results scroll under the system bars.
        val verticalPadding = PaddingValues(
            top = paddingValues.calculateTopPadding(),
            bottom = paddingValues.calculateBottomPadding(),
        )
        ProvideSearchGrid(layout) {
            val columns = LocalGridSettings.current.columnCount
            // The favorites row is drawn in these columns, and cut to them
            // here, in the frame the width is known - not to upstream's grid
            // setting, and not after a fetch for the new width.
            val favorites = favoritesRow.forColumns(columns)
            AnimatedContent(showFilters && !twoPane) { fullScreenFilters ->
                if (fullScreenFilters) {
                    BackHandler {
                        viewModel.showFilters.value = false
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentAlignment = if (reverse) Alignment.BottomCenter else Alignment.TopCenter,
                    ) {
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        ) {
                            SearchFilters(
                                modifier = Modifier.padding(12.dp),
                                filters = viewModel.filters.value,
                                onFiltersChange = {
                                    viewModel.setFilters(it)
                                }
                            )
                        }
                    }
                } else {
                    SearchPanes(
                        layout = layout,
                        appsState = state,
                        resultsState = resultsState,
                        contentPadding = verticalPadding,
                        reverse = reverse,
                        userScrollEnabled = userScrollEnabled,
                        modifier = Modifier.padding(start = insetStart, end = insetEnd),
                        apps = {
            if (!hideFavs && favoritesEnabled) {
                SearchFavorites(
                    favorites = favorites,
                    selectedTag = selectedTag,
                    pinnedTags = pinnedTags,
                    tagsExpanded = favoritesTagsExpanded,
                    onSelectTag = { favoritesVM.selectTag(it) },
                    reverse = reverse,
                    onExpandTags = {
                        favoritesVM.setTagsExpanded(it)
                    },
                    compactTags = compactTags,
                    editButton = favoritesEditButton
                )
            } else {
                // Empty item to maintain scroll position
                item(key = "favorites") {
                }
            }

            if (isSearchEmpty && profiles.size > 1 && allAppsEnabled) {
                val visibleProfiles by derivedStateOf {
                    profiles.filter { profileStates[it.type]?.hidden == false }
                }
                val selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex) ?: visibleProfiles.firstOrNull()
                AppResults(
                    apps = when (selectedProfile?.type) {
                        Profile.Type.Private -> privateApps
                        Profile.Type.Work -> workApps
                        else -> apps
                    },
                    highlightedItem = bestMatch as? Application,
                    profiles = visibleProfiles,
                    profileStates = profileStates,
                    selectedProfile = visibleProfiles.getOrNull(selectedAppProfileIndex),
                    onProfileSelected = {
                        selectedAppProfileIndex = visibleProfiles.indexOf(it)
                        onHideKeyboard()
                    },
                    onProfileLockChange = { p, l ->
                        viewModel.setProfileLock(p, l)
                    },
                    columns = columns,
                    reverse = reverse,
                    showProfileLockControls = hasProfilesPermission,
                    showList = showList,
                    selectedIndex = selectedAppIndex,
                    onSelect = { selectedAppIndex = it },
                )
            } else if (!isSearchEmpty || allAppsEnabled) {
                AppResults(
                    apps = apps,
                    highlightedItem = bestMatch as? Application,
                    columns = columns,
                    reverse = reverse,
                    showList = showList,
                    selectedIndex = selectedAppIndex,
                    onSelect = { selectedAppIndex = it },
                )
            }
            if (nothingFound) {
                // Until now a query that matched nothing emitted nothing: the
                // results area stayed as blank as it is before anyone types,
                // and the two states were indistinguishable. Saying so costs
                // one row and answers the question the blank screen raised -
                // whether the launcher had searched at all.
                item(key = "no-results") {
                    Banner(
                        modifier = Modifier.padding(16.dp),
                        text = stringResource(R.string.search_no_results, query),
                        icon = R.drawable.search_24px,
                    )
                }
            }
                        },
                        results = {
                            if (twoPane && showFilters) {
                                // On a fold's inner display the filters take
                                // the results pane, not both halves.
                                item(key = "filters") {
                                    BackHandler {
                                        viewModel.showFilters.value = false
                                    }
                                    GlassSurface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    ) {
                                        SearchFilters(
                                            modifier = Modifier.padding(12.dp),
                                            filters = viewModel.filters.value,
                                            onFiltersChange = {
                                                viewModel.setFilters(it)
                                            }
                                        )
                                    }
                                }
                            } else if (!isSearchEmpty) {
                ShortcutResults(
                    shortcuts = appShortcuts,
                    missingPermission = missingShortcutsPermission,
                    onPermissionRequest = {
                        viewModel.requestAppShortcutPermission(context as AppCompatActivity)
                    },
                    onPermissionRequestRejected = {
                        viewModel.disableAppShortcutSearch()
                    },
                    reverse = reverse,
                    selectedIndex = selectedShortcutIndex,
                    onSelect = { selectedShortcutIndex = it },
                    highlightedItem = bestMatch as? AppShortcut,
                    truncate = expandedCategory != SearchCategory.Shortcuts,
                    onShowAll = {
                        viewModel.expandCategory(SearchCategory.Shortcuts)
                    },
                )

                ContactResults(
                    contacts = contacts,
                    missingPermission = missingContactsPermission,
                    onPermissionRequest = {
                        viewModel.requestContactsPermission(context as AppCompatActivity)
                    },
                    onPermissionRequestRejected = {
                        viewModel.disableContactsSearch()
                    },
                    reverse = reverse,
                    selectedIndex = selectedContactIndex,
                    onSelect = { selectedContactIndex = it },
                    highlightedItem = bestMatch as? Contact,
                    truncate = expandedCategory != SearchCategory.Contacts,
                    onShowAll = {
                        viewModel.expandCategory(SearchCategory.Contacts)
                    },
                )
                            }
                        },
                    )
                }
            }
        }
    }


    val sheetManager = LocalBottomSheetManager.current
    HiddenItemsSheet(
        expanded = sheetManager.hiddenItemsSheetShown.value,
        items = hiddenResults,
        onDismiss = { sheetManager.dismissHiddenItemsSheet() })
}



