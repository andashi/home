package de.mm20.launcher2.ui.component

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.layout.BottomReversed
import de.mm20.launcher2.ui.launcher.glass.GlassSurface
import de.mm20.launcher2.ui.locals.LocalGlassPrefersDarkContent

@Composable
fun SearchBar(
    modifier: Modifier = Modifier,
    style: SearchBarStyle,
    level: SearchBarLevel,
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocus: () -> Unit = {},
    onUnfocus: () -> Unit = {},
    reverse: Boolean = false,
    darkColors: Boolean = false,
    readOnly: Boolean = false,
    menu: @Composable RowScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit = {},
    onKeyboardActionGo: (KeyboardActionScope.() -> Unit)? = null,
    /** The home screen's search pill is a glass surface (ADR 0004, #75). */
    glass: Boolean = false,
) {

    val transition = updateTransition(level, label = "Searchbar")
    val context = LocalContext.current

    val elevation by transition.animateDp(
        label = "elevation",
        transitionSpec = {
            when {
                initialState == SearchBarLevel.Resting -> tween(
                    durationMillis = 200,
                    delayMillis = 200
                )

                targetState == SearchBarLevel.Resting -> tween(durationMillis = 200)
                else -> tween(durationMillis = 500)
            }
        }
    ) {
        if (it == SearchBarLevel.Raised) 8.dp else 0.dp
    }

    val backgroundOpacity by transition.animateFloat(label = "backgroundOpacity",
        transitionSpec = {
            when {
                initialState == SearchBarLevel.Resting -> tween(durationMillis = 200)
                targetState == SearchBarLevel.Resting -> tween(
                    durationMillis = 200,
                    delayMillis = 200
                )

                else -> tween(durationMillis = 200)
            }
        }) {
        when {
            // Opaque: the scheme's default surface alpha was 1 (#97).
            it == SearchBarLevel.Active -> 1f
            style != SearchBarStyle.Transparent -> 1f
            it == SearchBarLevel.Resting -> 0f
            else -> 1f
        }
    }

    val contentColor by transition.animateColor(label = "textColor",
        transitionSpec = {
            when {
                initialState == SearchBarLevel.Resting -> tween(durationMillis = 200)
                targetState == SearchBarLevel.Resting -> tween(
                    durationMillis = 200,
                    delayMillis = 200
                )

                else -> tween(durationMillis = 500)
            }
        }) {
        // The card's text colour (not the glass bar's, which takes its
        // glass's): at rest a card is transparent and its text sits on the
        // wallpaper, so the colour comes from the wallpaper (#229).
        when (it) {
            SearchBarLevel.Resting -> if (darkColors) Color(0, 0, 0, 180) else Color.White
            else -> MaterialTheme.colorScheme.onSurface
        }
    }

    val opacity by transition.animateFloat(label = "opacity") {
        if (style == SearchBarStyle.Hidden && it == SearchBarLevel.Resting) 0f
        else 1f
    }

    val container: @Composable (@Composable () -> Unit) -> Unit = if (glass) {
        { inner ->
            // The bar's colour choice picks which scheme its glass IS, ground
            // and text together. It used to recolour only the text, over a
            // ground the glass had picked by the wallpaper, and wherever the
            // two disagreed the bar was unreadable (#266).
            CompositionLocalProvider(LocalGlassPrefersDarkContent provides darkColors) {
                // One shape for every height: corners of half a row are a
                // pill while the bar is one row, and stay those corners when
                // a row of actions grows under it. Choosing pill by level
                // made the ends half-circles of the grown bar, because typing
                // leaves the bar raised, not active (SearchBarShapeTest).
                GlassSurface(
                    modifier = modifier.alpha(opacity),
                    shape = SearchBarDefaults.Shape,
                    lensRadius = SearchBarDefaults.CornerRadius,
                    content = inner,
                )
            }
        }
    } else {
        { inner ->
            LauncherCard(
                modifier = modifier.alpha(opacity),
                backgroundOpacity = backgroundOpacity,
                elevation = elevation,
                content = inner,
            )
        }
    }

    container {
        // On glass the text sits on the glass's own ground, so it takes the
        // colour the glass hands it - the onSurface of the scheme that ground
        // is painted in. [contentColor] is the card's rule, for a bar with no
        // ground of its own: the wallpaper's colour at rest, the theme's once
        // raised over the content.
        val textColor = if (glass) LocalContentColor.current else contentColor
        CompositionLocalProvider(
            LocalContentColor provides textColor
        ) {
            Column(
                verticalArrangement = if (reverse) Arrangement.BottomReversed else Arrangement.Top
            ) {
                Row(
                    modifier = Modifier.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        modifier = Modifier.padding(
                            horizontal = SearchBarDefaults.ContentInset,
                            vertical = 12.dp,
                        ),
                        painter = painterResource(R.drawable.search_24px),
                        contentDescription = null,
                        tint = textColor
                    )
                    Box(
                        modifier = Modifier.weight(1f)
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_bar_placeholder),
                                style = MaterialTheme.typography.titleMedium,
                                color = textColor
                            )
                        }
                        BasicTextField(
                            modifier = Modifier
                                .onFocusChanged {
                                    if (it.hasFocus) onFocus()
                                }
                                .focusRequester(focusRequester)
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = context.getString(R.string.search_bar_placeholder)
                                },
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                color = textColor
                            ),
                            singleLine = true,
                            value = value,
                            onValueChange = onValueChange,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Go,
                                autoCorrectEnabled = false,
                                capitalization = KeyboardCapitalization.None,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = onKeyboardActionGo,
                            ),
                            readOnly = readOnly,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(
                            end = SearchBarDefaults.ContentInset -
                                SearchBarDefaults.IconButtonGlyphInset,
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        menu()
                    }
                }
                this.actions()
            }
        }
    }
}

/** The one place the search bar's edge distances live. */
object SearchBarDefaults {
    /**
     * What every item in the bar keeps from the container's edge.
     *
     * The bar is a pill while search is closed, so its corner radius is half
     * its height: 24 dp on a 48 dp bar. At the 12 dp this was, an icon sat
     * inside the turn of that curve with no glass beside it at the height the
     * eye reads it, and the leading icon, the trailing buttons and the action
     * chips each carried their own copy of the number.
     */
    val ContentInset = 16.dp

    /** What a Material icon button already keeps between its edge and its glyph. */
    val IconButtonGlyphInset = 12.dp

    /**
     * Half the bar's 48 dp row: a pill while the bar is one row, the same
     * corners when it grows. [ContentInset] keeps every item clear of them.
     */
    val CornerRadius = 24.dp

    val Shape = RoundedCornerShape(CornerRadius)
}

enum class SearchBarLevel: Comparable<SearchBarLevel> {
    /**
     * The default, "hidden" state, when the launcher is in its initial state (scroll position is 0
     * and search is closed)
     */
    Resting,

    /**
     * When the search is open but there is no content behind the search bar (scroll position is 0)
     */
    Active,

    /**
     * When there is content below the search bar which requires the search bar to be raised above
     * this content (scroll position is not 0)
     */
    Raised
}