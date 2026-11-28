package de.mm20.launcher2.config

import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.elementNames

/** Material color overrides on top of the selected color scheme. An empty palette clears it. */
@Serializable
data class ThemePaletteConfig(
    val light: ThemePaletteRoles? = null,
    val dark: ThemePaletteRoles? = null,
) {
    internal fun normalized() = ThemePaletteConfig(
        light = light?.takeUnless { it == ThemePaletteRoles() },
        dark = dark?.takeUnless { it == ThemePaletteRoles() },
    )
}

/** Opaque sRGB colors written as #RRGGBB. Omitted roles inherit from the base scheme. */
@Serializable
data class ThemePaletteRoles(
    val primary: String? = null,
    val onPrimary: String? = null,
    val primaryContainer: String? = null,
    val onPrimaryContainer: String? = null,
    val secondary: String? = null,
    val onSecondary: String? = null,
    val secondaryContainer: String? = null,
    val onSecondaryContainer: String? = null,
    val tertiary: String? = null,
    val onTertiary: String? = null,
    val tertiaryContainer: String? = null,
    val onTertiaryContainer: String? = null,
    val error: String? = null,
    val onError: String? = null,
    val errorContainer: String? = null,
    val onErrorContainer: String? = null,
    val surface: String? = null,
    val onSurface: String? = null,
    val onSurfaceVariant: String? = null,
    val outline: String? = null,
    val outlineVariant: String? = null,
    val surfaceContainerLowest: String? = null,
    val surfaceContainerLow: String? = null,
    val surfaceContainer: String? = null,
    val surfaceContainerHigh: String? = null,
    val surfaceContainerHighest: String? = null,
    val surfaceDim: String? = null,
    val surfaceBright: String? = null,
    val inverseOnSurface: String? = null,
    val inverseSurface: String? = null,
    val inversePrimary: String? = null,
    val surfaceTint: String? = null,
    val background: String? = null,
    val onBackground: String? = null,
    val scrim: String? = null,
    val surfaceVariant: String? = null,
)

internal val themePaletteRoleNames: List<String> = ThemePaletteRoles.serializer().descriptor.elementNames.toList()
