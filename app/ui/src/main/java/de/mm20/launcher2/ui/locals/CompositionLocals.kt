package de.mm20.launcher2.ui.locals

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.preferences.ui.CardStyle
import de.mm20.launcher2.preferences.ui.GridSettings
import de.mm20.launcher2.ui.theme.WallpaperColors

val LocalWindowSize = compositionLocalOf { Size(0f, 0f) }

val LocalBackStack = staticCompositionLocalOf< NavBackStack<NavKey>> { throw IllegalStateException("No backstack provided") }

val LocalCardStyle = compositionLocalOf { CardStyle() }


val LocalShowAppDetails = compositionLocalOf { false }

val LocalGridSettings = compositionLocalOf { GridSettings() }


val LocalSnackbarHostState = compositionLocalOf { SnackbarHostState() }

val LocalDarkTheme = compositionLocalOf { false }

/**
 * Workaround a bug in Jetpack Compose which incorrectly places popups
 * that are nested inside other popups.
 */
val LocalWindowPosition = compositionLocalOf { 0f }

val LocalWallpaperColors = compositionLocalOf { WallpaperColors() }

val LocalPreferDarkContentOverWallpaper = compositionLocalOf { false }

/**
 * Whether GLASS is painted in the light scheme (dark text on a light ground),
 * as `appearance.glass.scheme` decides. Null means "as the wallpaper", which
 * is the default and what every caller that provides nothing gets. Kept apart
 * from [LocalPreferDarkContentOverWallpaper] on purpose: text with no glass
 * under it sits on the wallpaper and must keep following the wallpaper, so a
 * pinned look cannot be one bit for both.
 */
val LocalGlassPrefersDarkContent = compositionLocalOf<Boolean?> { null }

/** The glass scheme in effect: pinned by config, else the wallpaper's. */
val glassPrefersDarkContent: Boolean
    @androidx.compose.runtime.Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalGlassPrefersDarkContent.current ?: LocalPreferDarkContentOverWallpaper.current