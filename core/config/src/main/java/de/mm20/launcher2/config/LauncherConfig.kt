package de.mm20.launcher2.config

import de.mm20.launcher2.glass.GlassLook

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class LauncherConfig(
    val schemaVersion: Int,
    val icons: IconsConfig? = null,
    val appearance: AppearanceConfig? = null,
    val home: HomeConfig? = null,
    val search: SearchConfig? = null,
    /**
     * An app's own name and visibility on this launcher (#3 slice 4). The
     * whole desired state, like `home.favorites`: an app not listed has
     * neither, and a key an entry leaves out is its default - so an empty
     * list clears every customization. Absent, nothing is managed.
     */
    val apps: List<AppConfig>? = null,
    /**
     * Which apps carry which tags, and each tag's icon (#3 slice 4). The
     * whole state of the apps' tags, as [apps] is of their names: a tag not
     * listed tags no app, and an empty list untags every app. A tag's
     * contacts and shortcuts are the phone's. Absent, nothing is managed.
     */
    val tags: List<TagConfig>? = null,
    /** What each home-screen gesture does (#3 slice 2). */
    val gestures: GesturesConfig? = null,
)

/**
 * One app's customization (#3 slice 4). Named by package and profile, as a
 * favorite is; [activity] picks one launcher entry of a package that has
 * several, and without it the package's first one is meant.
 */
@Serializable
data class AppConfig(
    val packageName: String,
    val profile: Profile = Profile.Personal,
    val activity: String? = null,
    /** The name the launcher shows instead of the app's own. */
    val label: String? = null,
    /**
     * Where the app appears. Hiding is tidying, not a lock: the hidden-items
     * button shows every hidden app to whoever holds the phone. An app a
     * zone must not have is not installed there.
     */
    @Serializable(with = AppVisibilitySerializer::class)
    val visibility: AppVisibility? = null,
    /** The icon drawn instead of the one the icons section would give it. */
    @Serializable(with = AppIconSerializer::class)
    val icon: AppIcon? = null,
)

/** `apps[].visibility`: shown normally, in search only, or not at all. */
enum class AppVisibility { Default, SearchOnly, Hidden }

internal object AppVisibilitySerializer : FieldEnumSerializer<AppVisibility>(
    "de.mm20.launcher2.config.AppVisibility", "apps[].visibility", AppVisibility.entries,
)

/**
 * `apps[].icon` (#3 slice 4): one app's icon, in every form the icon picker
 * offers - `apps` is the whole state, so a form the file could not say would
 * be reset by the next apply. None of them is an image: a pack icon names a
 * drawable of an installed pack, the rest reshape the app's own icon.
 */
sealed interface AppIcon {
    /** The app's own icon, without the pack, theming or fitting the icons section applies. */
    data object System : AppIcon

    /** The app's own icon as a monochrome silhouette, whatever the icons section says. */
    data object Themed : AppIcon

    /** The launcher's placeholder: the app's initial on a coloured ground. */
    data object Placeholder : AppIcon

    /**
     * One drawable of an icon pack, by the pack's package name. A calendar
     * icon's [drawable] is the pack's comma-separated list of its days, as
     * the pack's index holds it.
     */
    /**
     * [themed] false is the pack's unthemed variant, which the picker offers
     * next to the themed one; true, the default, is the icon as the pack
     * offers it.
     */
    data class Pack(val pack: String, val drawable: String, val themed: Boolean = true) : AppIcon

    /** A legacy icon fitted into the adaptive shape: its content at [scale], on [background]. */
    data class Adaptive(val scale: Float, val background: IconBackground) : AppIcon
}

/** What an [AppIcon.Adaptive] icon is drawn on. */
sealed interface IconBackground {
    /** A colour taken from the icon. */
    data object FromIcon : IconBackground

    /** The theme's colour. */
    data object Theme : IconBackground

    /** A fixed colour, as ARGB. */
    data class Color(val argb: Int) : IconBackground

    companion object {
        /**
         * The device stores the two words as these two colour values, so a
         * file writing either value means the word.
         */
        const val ThemeValue = 0
        const val FromIconValue = 1
    }
}

/** The words for the colour values that are words. */
fun IconBackground.normalized(): IconBackground = when (this) {
    is IconBackground.Color -> when (argb) {
        IconBackground.ThemeValue -> IconBackground.Theme
        IconBackground.FromIconValue -> IconBackground.FromIcon
        else -> this
    }
    else -> this
}

/**
 * A word, or an object that is either a pack icon (`pack` and `drawable`) or
 * an adaptive one (`scale` and `background`). A background is `icon`, `theme`
 * or `#RRGGBB` / `#AARRGGBB`. Anything else fails the parse and names the
 * field, as an unknown enum value does; the limits on the values are
 * ConfigValidator's, which reports them at their path.
 */
internal object AppIconSerializer : KSerializer<AppIcon> {
    private const val Field = "apps[].icon"
    private val words = mapOf("system" to AppIcon.System, "themed" to AppIcon.Themed, "placeholder" to AppIcon.Placeholder)
    private val backgroundWords = mapOf("icon" to IconBackground.FromIcon, "theme" to IconBackground.Theme)
    internal val Words: List<String> = words.keys.toList()
    internal val BackgroundWords: List<String> = backgroundWords.keys.toList()
    internal val colourRegex = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    @Serializable
    @SerialName("AppIcon")
    internal data class AppIconObject(
        val pack: String? = null,
        val drawable: String? = null,
        val scale: Float? = null,
        val background: String? = null,
        val themed: Boolean? = null,
    )

    private val objectSerializer = AppIconObject.serializer()

    override val descriptor: SerialDescriptor = objectSerializer.descriptor

    override fun serialize(encoder: Encoder, value: AppIcon) {
        val word = words.entries.firstOrNull { it.value == value }?.key
        if (word != null) {
            encoder.encodeString(word)
            return
        }
        val obj = when (value) {
            // Only the unthemed variant is written: themed is the default.
            is AppIcon.Pack -> AppIconObject(pack = value.pack, drawable = value.drawable, themed = false.takeIf { !value.themed })
            is AppIcon.Adaptive -> AppIconObject(scale = value.scale, background = backgroundText(value.background))
            else -> error("no object form for $value")
        }
        objectSerializer.serialize(encoder, obj)
    }

    override fun deserialize(decoder: Decoder): AppIcon {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("$Field can only be read from JSON")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                if (!element.isString) throw SerializationException("$Field must be one of ${words.keys} or an object")
                words[element.content]
                    ?: throw SerializationException("'${element.content}' is not a value of $Field: one of ${words.keys}, or an object")
            }

            else -> fromObject(jsonDecoder.json.decodeFromJsonElement(objectSerializer, element))
        }
    }

    private fun fromObject(obj: AppIconObject): AppIcon {
        val isPack = obj.pack != null || obj.drawable != null
        val isAdaptive = obj.scale != null || obj.background != null
        return when {
            isPack && !isAdaptive && obj.pack != null && obj.drawable != null ->
                AppIcon.Pack(obj.pack, obj.drawable, themed = obj.themed ?: true)
            isAdaptive && !isPack && obj.themed == null && obj.scale != null && obj.background != null ->
                AppIcon.Adaptive(obj.scale, parseBackground(obj.background))

            else -> throw SerializationException(
                "$Field is either a pack icon (pack and drawable, and themed) or an adaptive one (scale and background)",
            )
        }
    }

    private fun parseBackground(text: String): IconBackground = backgroundWords[text] ?: when {
        colourRegex.matches(text) -> {
            val hex = text.substring(1)
            val argb = (if (hex.length == 6) "FF$hex" else hex).toLong(16).toInt()
            IconBackground.Color(argb)
        }

        else -> throw SerializationException("'$text' is not a value of $Field.background: icon, theme, #RRGGBB or #AARRGGBB")
    }

    private fun backgroundText(background: IconBackground): String = when (val b = background.normalized()) {
        is IconBackground.Color ->
            if (b.argb ushr 24 == 0xFF) "#%06X".format(b.argb and 0xFFFFFF) else "#%08X".format(b.argb)

        else -> backgroundWords.entries.first { it.value == b }.key
    }
}

/**
 * The customizations an entry actually asks for, or null when it asks for
 * nothing but defaults - which is the same as not being listed.
 */
fun AppConfig.normalized(): AppConfig? {
    val visibility = visibility.takeIf { it != AppVisibility.Default }
    if (label == null && visibility == null && icon == null) return null
    val icon = (icon as? AppIcon.Adaptive)?.let { it.copy(background = it.background.normalized()) } ?: icon
    return copy(visibility = visibility, icon = icon)
}

/**
 * The list as a set of real customizations, in a stable order: what two
 * lists are compared on, and what the read-back serves.
 */
fun List<AppConfig>.normalizedApps(): List<AppConfig> =
    mapNotNull { it.normalized() }
        .sortedWith(compareBy<AppConfig>({ it.profile }, { it.packageName }, { it.activity ?: "" }))

@Serializable
data class IconsConfig(
    val themed: Boolean? = null,
    val enforceThemed: Boolean? = null,
    /** A pack's package name, or [NoPack]; absent, the launcher's default (Lawnicons if installed). */
    val pack: String? = null,
    /**
     * Icon size in dp (#3 slice 1): search results, the dock and the pickers.
     * One of [IconDefaults.Sizes], the steps the settings screen offers.
     */
    val size: Int? = null,
    /** Legacy (non-adaptive) icons are fitted into an adaptive shape. */
    val adaptify: Boolean? = null,
    val badges: IconBadgesConfig? = null,
) {
    companion object {
        /** The apps' own icons, chosen: no pack and no fallback (#3 D6). */
        const val NoPack = "none"
    }
}

/** `icons.badges` (#3 slice 1): the dots and marks drawn on icons. */
@Serializable
data class IconBadgesConfig(
    /** A dot for an app with notifications. */
    val notifications: Boolean? = null,
    /** The app's badge on a shortcut's icon. */
    val shortcuts: Boolean? = null,
    /** A mark on an app that is paused (suspended). */
    val suspendedApps: Boolean? = null,
)

/** The one place the icon defaults live: today's behavior, so a file without them changes nothing. */
object IconDefaults {
    const val Size = 48
    const val MinSize = 32
    const val MaxSize = 64
    const val SizeStep = 8
    /** The sizes the settings screen offers, and so all a write-back produces. */
    val Sizes: List<Int> = (MinSize..MaxSize step SizeStep).toList()
    const val Adaptify = false
    const val Badges = true
}

@Serializable
data class AppearanceConfig(
    val glass: GlassConfig? = null,
    val wallpaper: WallpaperConfig? = null,
    val theme: ThemeConfig? = null,
    /** The status and navigation bars over the launcher (#3 slice 1). */
    val systemBars: SystemBarsConfig? = null,
    /**
     * A dark scrim over the wallpaper (#229), drawn only while the launcher
     * is dark itself; in a light theme the key is kept and does nothing.
     * Not under [wallpaper], which declares an image to install.
     */
    val dimWallpaper: Boolean? = null,
)

/** `appearance.systemBars`: each bar hidden or shown, and the colour of its icons. */
@Serializable
data class SystemBarsConfig(
    val statusBar: StatusBarConfig? = null,
    val navigationBar: NavigationBarConfig? = null,
)

/**
 * One class per bar, not one shared: [SystemBarIcons] decodes with an error
 * that names its field, and the field differs per bar, so a wrong value in
 * the navigation bar does not report the status bar.
 */
@Serializable
data class StatusBarConfig(
    val hidden: Boolean? = null,
    @Serializable(with = StatusBarIconsSerializer::class)
    val icons: SystemBarIcons? = null,
)

@Serializable
data class NavigationBarConfig(
    val hidden: Boolean? = null,
    @Serializable(with = NavigationBarIconsSerializer::class)
    val icons: SystemBarIcons? = null,
)

/**
 * The colour of a bar's icons. [Auto] follows the wallpaper: dark icons over a
 * light wallpaper. Upstream's behaviour, kept: while the wallpaper is dimmed
 * (dark theme), the icons are light whatever this says.
 */
enum class SystemBarIcons { Auto, Light, Dark }

internal object SearchBarColorsSerializer : FieldEnumSerializer<SystemBarIcons>(
    "de.mm20.launcher2.config.SearchBarColors", "home.searchBar.colors", SystemBarIcons.entries,
)

internal object StatusBarIconsSerializer : FieldEnumSerializer<SystemBarIcons>(
    "de.mm20.launcher2.config.StatusBarIcons", "appearance.systemBars.statusBar.icons", SystemBarIcons.entries,
)

internal object NavigationBarIconsSerializer : FieldEnumSerializer<SystemBarIcons>(
    "de.mm20.launcher2.config.NavigationBarIcons", "appearance.systemBars.navigationBar.icons", SystemBarIcons.entries,
)

/**
 * `appearance.theme` (#3 slice 3, D7): light, dark or following the system,
 * and one of the launcher's built-in colour schemes by slug. The system
 * palette is the default for both: a zone's colour comes from the system
 * overlay, and the launcher follows it unless a file asks otherwise. The
 * optional [palette] replaces individual roles of the selected base scheme.
 */
@Serializable
data class ThemeConfig(
    val mode: ThemeMode? = null,
    val colors: ThemeColors? = null,
    val shapes: ThemeShapes? = null,
    val typography: ThemeTypography? = null,
    /**
     * Where the Material You colours come from (#229): the system palette -
     * a zone's colour - or colours extracted from the wallpaper. Stored as
     * the boolean `uiCompatModeColors`, a name for something it does not do.
     */
    val colorSource: ThemeColorSource? = null,
    val palette: ThemePaletteConfig? = null,
)

@Serializable(with = ThemeModeSerializer::class)
enum class ThemeMode { Light, Dark, System }

/** The launcher's built-in colour schemes. [System] follows the system (Monet) palette. */
@Serializable(with = ThemeColorsSerializer::class)
enum class ThemeColors { System, BlackAndWhite, HighContrast }

/** The launcher's built-in shape sets; [Default] is the one a fresh install has. */
@Serializable(with = ThemeShapesSerializer::class)
enum class ThemeShapes { Default, Cut, ExtraRound, Rect }

/**
 * The launcher's built-in typographies. [GoogleSans] is the default; [System]
 * is the system's font, not "the default", which is why the default is named
 * for what it is.
 */
@Serializable(with = ThemeTypographySerializer::class)
enum class ThemeTypography { GoogleSans, GoogleSansRounded, System, Serif, Monospace }

/** Where the Material You colours come from; [System] is the system palette and the default. */
@Serializable(with = ThemeColorSourceSerializer::class)
enum class ThemeColorSource { System, Wallpaper }

/**
 * The glass surfaces of the home screen (ADR 0004, #24): cards, dock and
 * search pill over the blurred wallpaper. Every field is optional; an absent
 * one is unmanaged, and the state starts from [GlassDefaults].
 *
 * [blur] and [radius] are dp, [tint] is the alpha of the zone's Monet surface
 * color over the backdrop. [contrast] scales blur and tint rather than
 * switching to another look. Numbers decode as floats so a generator that
 * writes `24.0` does not fail the zone's whole document.
 *
 * [floor] is the alpha of the opaque ground painted before the tint, in the
 * scheme the surface's text already takes. It is what keeps legibility from
 * depending on the wallpaper (#266); `0` restores the behaviour before that
 * fix, where whatever showed through decided.
 */
@Serializable
data class GlassConfig(
    val blur: Float? = null,
    val tint: Float? = null,
    val radius: Float? = null,
    val floor: Float? = null,
    val contrast: GlassContrast? = null,
    val wallpaperBlur: Boolean? = null,
    val searchWallpaperBlur: Boolean? = null,
    /**
     * Which of the launcher's two schemes glass is painted in, ground and
     * text together. [GlassScheme.Wallpaper] - the default - picks by the
     * wallpaper's brightness, as before; the other two pin a look. Text that
     * sits straight on the wallpaper, with no glass under it, keeps following
     * the wallpaper either way.
     */
    val scheme: GlassScheme? = null,
    val specular: Float? = null,
    val specularHeight: Float? = null,
    val chipTintBoost: Float? = null,
    val lensBand: Float? = null,
    val lensStrength: Float? = null,
)

@Serializable(with = GlassSchemeSerializer::class)
enum class GlassScheme {
    @SerialName("wallpaper")
    Wallpaper,

    @SerialName("light")
    Light,

    @SerialName("dark")
    Dark,
}

@Serializable(with = GlassContrastSerializer::class)
enum class GlassContrast {
    @SerialName("low")
    Low,

    @SerialName("medium")
    Medium,

    @SerialName("high")
    High,
}

/**
 * Decodes an enum by its lowercase name with an error that names the field.
 * The generated enum serializer reports only the enum's class name, and
 * decoding runs over a JSON tree that carries no path, so a host would read
 * "GlassContrast does not contain element with name 'extreme'" and have to
 * guess where it was. Each such enum appears in exactly one place in the
 * contract, so the path is known here.
 */
internal abstract class FieldEnumSerializer<E : Enum<E>>(
    serialName: String,
    private val path: String,
    entries: List<E>,
) : KSerializer<E> {
    /**
     * Wire names are the entry names in kebab case: `Medium` is `medium`,
     * `BlackAndWhite` is `black-and-white`. ConfigSchemaTest pins every
     * published value, so a new or renamed entry is a visible change.
     */
    private val byName = entries.associateBy { it.name.replace(KebabBoundary, "$1-$2").lowercase() }
    private val wireNames = byName.entries.associate { (name, entry) -> entry to name }

    /** [value] as the file writes it. */
    fun nameOf(value: E): String = wireNames.getValue(value)

    /** The values the contract accepts, as written; the JSON Schema lists these. */
    val names: List<String> = byName.keys.toList()

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(serialName, PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: E) {
        encoder.encodeString(nameOf(value))
    }

    override fun deserialize(decoder: Decoder): E {
        val name = decoder.decodeString()
        return byName[name] ?: throw SerializationException(
            "'$name' is not a valid value for $path (${names.joinToString(", ")})"
        )
    }
}

private val KebabBoundary = Regex("([a-z0-9])([A-Z])")

internal object GlassContrastSerializer : FieldEnumSerializer<GlassContrast>(
    "de.mm20.launcher2.config.GlassContrast", "appearance.glass.contrast", GlassContrast.entries,
)

internal object GlassSchemeSerializer : FieldEnumSerializer<GlassScheme>(
    "de.mm20.launcher2.config.GlassScheme", "appearance.glass.scheme", GlassScheme.entries,
)

internal object ThemeModeSerializer : FieldEnumSerializer<ThemeMode>(
    "de.mm20.launcher2.config.ThemeMode", "appearance.theme.mode", ThemeMode.entries,
)

internal object ThemeColorsSerializer : FieldEnumSerializer<ThemeColors>(
    "de.mm20.launcher2.config.ThemeColors", "appearance.theme.colors", ThemeColors.entries,
)

internal object ThemeShapesSerializer : FieldEnumSerializer<ThemeShapes>(
    "de.mm20.launcher2.config.ThemeShapes", "appearance.theme.shapes", ThemeShapes.entries,
)

internal object ThemeTypographySerializer : FieldEnumSerializer<ThemeTypography>(
    "de.mm20.launcher2.config.ThemeTypography", "appearance.theme.typography", ThemeTypography.entries,
)

internal object ThemeColorSourceSerializer : FieldEnumSerializer<ThemeColorSource>(
    "de.mm20.launcher2.config.ThemeColorSource", "appearance.theme.colorSource", ThemeColorSource.entries,
)

/** The one place the glass defaults live; state, settings and read-back use it. */
object GlassDefaults {
    const val Blur = 24f
    /**
     * Lowered from 0.35 when the frosted look became liquid (#82), raised
     * from 0.12 to 0.22 with the see-through default below: with no ground,
     * the tint is all the colour the glass has.
     */
    const val Tint = 0.22f
    const val Radius = 28f
    const val Specular = GlassLook.SpecularAlpha
    const val SpecularHeight = GlassLook.SpecularHeightFraction
    const val ChipTintBoost = GlassLook.ChipTintBoost
    const val LensBand = GlassLook.LensBandDp
    const val LensStrength = GlassLook.LensStrengthDp

    /**
     * `appearance.glass.floor`: the opaque ground a surface paints before its
     * tint, so the wallpaper contributes at most `1 - floor` of what the text
     * is read against (#266). **The default is none** - the see-through look
     * ("Andashi Hell", docs/configuration/looks/), chosen by the owner on
     * 2026-11-28 over [LegibleFloor] after seeing both on the device.
     *
     * That choice has a measured price, and it is stated here so nobody
     * rediscovers it as a bug: with no ground, legibility rests on the
     * wallpaper. On the synthwave wallpaper it was chosen on, text measures
     * 7.4:1 to 13.5:1; over all colour schemes only 43.8 % of the 209,952
     * text/background pairs meet 4.5:1, the worst at 1.00:1, and a two-tone
     * wallpaper can put a surface at 1.04:1 (#266). A wallpaper that does
     * that is fixed by configuring [LegibleFloor], not by changing this.
     */
    const val Floor = 0f

    /**
     * The lightest ground at which every text/background pair GlassOverlayFloorTest
     * sweeps - all 209,952 of them - meets 4.5:1: legible over ANY wallpaper.
     * "Andashi" in docs/configuration/looks/ configures it.
     *
     * **This is the measured minimum, on purpose, and it has no margin.**
     * 0.70 leaves 746 pairs under 4.5:1, 0.72 leaves 242, 0.74 leaves 62, and
     * 0.76 is the first value where none is left. Sitting on a threshold is
     * only safe while something watches it: the sweep is a gate, not a note.
     * **Re-run it after any change to the colour schemes.**
     *
     * The way out is not a smaller number. While the text colour comes from
     * one platform bit for the whole wallpaper, a ground is the only thing
     * holding legibility up. Choose colour per surface from the pixels behind
     * it and the ground can fall much further, with the measurement intact.
     */
    const val LegibleFloor = 0.76f
    val Contrast = GlassContrast.Medium
    val Scheme = GlassScheme.Wallpaper
    const val WallpaperBlur = true

    /**
     * `appearance.glass.searchWallpaperBlur` (#91): search is an overlay, so
     * the wallpaper behind it is blurred whatever [WallpaperBlur] says for
     * the home screen.
     */
    const val SearchWallpaperBlur = true

    /** `home.grid.labels`: labels under grid items, never on the dock. */
    const val Labels = true
}

/**
 * The wallpaper of this profile. [image] names a file previously uploaded
 * through the ingest provider (`content://<applicationId>.config-ingest/wallpapers/<image>`);
 * [target] defaults to [WallpaperTarget.Both].
 */
@Serializable
data class WallpaperConfig(
    val image: String? = null,
    val target: WallpaperTarget? = null,
)

@Serializable
enum class WallpaperTarget {
    @SerialName("home")
    Home,

    @SerialName("lock")
    Lock,

    @SerialName("both")
    Both,
}

@Serializable
data class HomeConfig(
    val searchBar: SearchBarConfig? = null,
    /**
     * The one pin list, shared by search and the favorites widget on the grid
     * (D2). Where the widget sits is a `"widget": "favorites"` item in
     * [grid]; whether it is on the grid at all is whether such an item exists.
     */
    val favorites: List<Favorite>? = null,
    val widgets: WidgetsConfig? = null,
    val grid: GridConfig? = null,
    /**
     * The launcher stays in portrait (#3 slice 1). The launcher only knows
     * locked or free: any stored orientation but Auto locks portrait.
     */
    val lockRotation: Boolean? = null,
)

@Serializable
data class SearchBarConfig(
    val position: SearchBarPosition? = null,
    /** The bar stays in place instead of scrolling away with the home screen (#3 slice 1). */
    val fixed: Boolean? = null,
    /**
     * The bar is not drawn on the home screen at rest (#229). Unlike a hidden
     * system bar it reserves no space and slides in when search opens.
     */
    val hidden: Boolean? = null,
    /**
     * The resting bar's text and icon colour (#229), in the system bars'
     * words: `dark` is dark content. `auto` follows the wallpaper.
     */
    @Serializable(with = SearchBarColorsSerializer::class)
    val colors: SystemBarIcons? = null,
)

@Serializable
enum class SearchBarPosition {
    @SerialName("top")
    Top,

    @SerialName("bottom")
    Bottom,
}

@Serializable(with = FavoriteSerializer::class)
data class Favorite(
    val packageName: String,
    val profile: Profile = Profile.Personal,
)

/**
 * Accepts a favorite written either as an object or as a bare package name.
 *
 *     "favorites": [{ "packageName": "com.example", "profile": "work" }]
 *     "favorites": ["com.example"]
 *
 * The short form means the personal profile, which is what a single string can
 * mean. It exists because it is what config generators naturally emit, and
 * because the alternative is worse than verbose: this parser does not set
 * `coerceInputValues`, so one bare string among the favorites would fail the
 * decode and take the zone's entire configuration with it - wallpaper, dock,
 * icons and all. A contract that loses everything over a shorthand is a trap,
 * not a specification.
 *
 * Writing always uses the object form, so a round trip normalises.
 */
internal object FavoriteSerializer : KSerializer<Favorite> {
    private val objectSerializer = FavoriteObject.serializer()

    @Serializable
    @SerialName("Favorite")
    private data class FavoriteObject(
        val packageName: String,
        val profile: Profile = Profile.Personal,
    )

    override val descriptor: SerialDescriptor = objectSerializer.descriptor

    override fun serialize(encoder: Encoder, value: Favorite) {
        objectSerializer.serialize(encoder, FavoriteObject(value.packageName, value.profile))
    }

    override fun deserialize(decoder: Decoder): Favorite {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return objectSerializer.deserialize(decoder).let { Favorite(it.packageName, it.profile) }
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                if (!element.isString) {
                    throw SerializationException("A favorite must be a package name or an object")
                }
                Favorite(element.content)
            }

            else -> jsonDecoder.json.decodeFromJsonElement(objectSerializer, element)
                .let { Favorite(it.packageName, it.profile) }
        }
    }
}

@Serializable
enum class Profile {
    @SerialName("personal")
    Personal,

    @SerialName("work")
    Work,

    /** Private Space; treated as just another profile for config purposes (ADR 0006). */
    @SerialName("private")
    Private,
}

/** `enabled` is the master switch for the home grid (ADR 0001). */
@Serializable
data class WidgetsConfig(
    val enabled: Boolean? = null,
)

/**
 * The single-page home grid (ADR 0001, revised 2026-09-22).
 *
 * [columns] is the column count of one cover-width page; the `fold` layout
 * is twice as wide and the cover display renders its columns `columns until
 * 2 * columns`, the right half (D7, #93). Rows are derived from the screen, not configured (D1).
 * [locked] forbids edit mode, so nothing is ever written back for a locked
 * profile (D3). [layouts] is keyed by [GridLayouts.Phone] or
 * [GridLayouts.Fold]; a device uses exactly one of them.
 */
@Serializable
data class GridConfig(
    val columns: Int? = null,
    val locked: Boolean? = null,
    val layouts: Map<String, GridLayoutConfig>? = null,
    val labels: Boolean? = null,
)

object GridLayouts {
    const val Phone = "phone"
    const val Fold = "fold"
    val All: Set<String> = setOf(Phone, Fold)
}

@Serializable
data class GridLayoutConfig(
    val items: List<GridItemConfig>,
)

/**
 * One item of a layout. [id] is stable across devices and reloads and is
 * what write-back and the database match on, never the array position.
 * [widget] is [GridItemConfig.Favorites] or a flattened provider
 * `ComponentName` (`pkg/cls`). Geometry ([x], [y], [w], [h], in cells) may
 * be omitted once: the launcher places the item and writes the geometry back.
 */
@Serializable
data class GridItemConfig(
    val id: String,
    val widget: String,
    val x: Int? = null,
    val y: Int? = null,
    val w: Int? = null,
    val h: Int? = null,
    val profile: Profile? = null,
    val borderless: Boolean? = null,
    val background: Boolean? = null,
    val themeColors: Boolean? = null,
    /**
     * An external widget's own colours turned grey (#78): each pixel becomes
     * the grey of its own luminance, so its contrast is kept. The favorites
     * dock is glass-native and ignores it (the validator says so).
     */
    val mute: Boolean? = null,
) {
    val isFavorites: Boolean get() = widget == Favorites
    val hasGeometry: Boolean get() = x != null && y != null && w != null && h != null

    /**
     * A position is `x` and `y` together. With one, the item anchors there
     * and a missing size comes from the provider; a lone coordinate is not
     * a position (the validator warns, the differ ignores it).
     */
    val hasPosition: Boolean get() = x != null && y != null

    /** The options by key, as [OptionDefaults] names them; null where the file leaves one out. */
    val options: Map<String, Boolean?> get() = mapOf(
        "borderless" to borderless,
        "background" to background,
        "themeColors" to themeColors,
        "mute" to mute,
    )

    companion object {
        const val Favorites = "favorites"

        /**
         * What an absent option means: the one place in the contract where
         * absent is a default, not unmanaged (ADR 0002). Apply stores these,
         * read-back serves them, and a write-back leaves them out again.
         */
        val OptionDefaults: Map<String, Boolean> = mapOf(
            "borderless" to false,
            "background" to true,
            "themeColors" to true,
            "mute" to false,
        )
    }
}

/**
 * `search` (#91): how search behaves. Every key is optional; a key that is
 * left out stays unmanaged. The look of search is `appearance.glass`, its
 * columns are `home.grid.columns` - this section is behavior only.
 */
@Serializable
data class SearchConfig(
    /** The favorites row at the top of search. */
    val favorites: Boolean? = null,
    /** All apps while the query is empty. */
    val allApps: Boolean? = null,
    val layout: SearchResultLayout? = null,
    /** Labels under app icons in search. */
    val labels: Boolean? = null,
    /** Contacts in the results; without the permission a banner asks for it. */
    val contacts: Boolean? = null,
    /** App shortcuts in the results. */
    val shortcuts: Boolean? = null,
    /** The filter bar above the keyboard. */
    val filterBar: Boolean? = null,
    /** The keyboard opens with search. */
    val openKeyboard: Boolean? = null,
    /** Enter launches the best match. */
    val launchOnEnter: Boolean? = null,
    /** Results from the bottom up, the best match nearest a bottom search bar. */
    val reversed: Boolean? = null,
    /** A button in the search bar that shows hidden items. */
    val hiddenItemsButton: Boolean? = null,
    /**
     * Where the search bar sits while search is open (#107); `follow` (the
     * default) puts it where `home.searchBar.position` does (#3 D6).
     */
    @Serializable(with = SearchBarPositionInSearchSerializer::class)
    val barPosition: InSearchBarPosition? = null,
    /**
     * The search actions, in order (#106): the chips under the search bar
     * and the recognisers for numbers, addresses and the like. Present, it
     * replaces the device's list; `[]` means none; absent, the device keeps
     * its own.
     */
    val actions: List<SearchActionConfig>? = null,
    /** Icons in front of apps while results are a list (#3 slice 1). */
    val listIcons: Boolean? = null,
    /** An expanded app shows its version and package details. */
    val appDetails: Boolean? = null,
    /**
     * A tap on a contact's number calls it instead of opening the dialer.
     * Needs CALL_PHONE; without it the tap dials, and the report says so.
     */
    val contactsCallOnTap: Boolean? = null,
    /**
     * The favorites row appends the most used apps after the pins (#3 slice 1).
     * Search's row only: the dock shows its pins alone (#187).
     */
    val frequentlyUsed: Boolean? = null,
    /** How many rows of frequently used apps, [SearchDefaults.MinFrequentlyUsedRows] to [SearchDefaults.MaxFrequentlyUsedRows]. */
    val frequentlyUsedRows: Int? = null,
    /** An edit button at the end of the favorites row. */
    val favoritesEditButton: Boolean? = null,
    /** The favorites row's tags as small chips. */
    val compactTags: Boolean? = null,
    /**
     * How search matches across scripts: [SearchDefaults.TransliteratorAuto]
     * (picked from the device's languages), [SearchDefaults.TransliteratorOff],
     * or one ICU transliterator id. Whether this device's ICU has the id is
     * the device's question, reported, not the parser's.
     */
    val transliterator: String? = null,
    /**
     * The filters a query starts with (#229), as a set: the categories among
     * `apps`, `shortcuts`, `contacts`, and `hidden` for hidden items. At
     * least one category - the launcher never lets the last one go.
     */
    val defaultFilter: List<@Serializable(with = DefaultFilterItemSerializer::class) SearchFilterItem>? = null,
    /** Which filters the bar above the keyboard shows, in order (#229); `search.filterBar` switches the bar. */
    val filterBarItems: List<@Serializable(with = FilterBarItemSerializer::class) SearchFilterItem>? = null,
    /**
     * The apps whose shortcuts search leaves out (#229), per package and
     * profile, named as favorites are. The whole state, as a set; the store
     * applies it, since the stored form carries the profile's device serial.
     */
    val shortcutsExcluded: List<Favorite>? = null,
)

/**
 * One search filter (#229): the three categories and hidden items. The words
 * of `search.defaultFilter` and `search.filterBarItems`.
 */
enum class SearchFilterItem {
    Apps, Shortcuts, Contacts, Hidden;

    val isCategory: Boolean get() = this != Hidden
}

internal object DefaultFilterItemSerializer : FieldEnumSerializer<SearchFilterItem>(
    "de.mm20.launcher2.config.SearchDefaultFilterItem", "search.defaultFilter", SearchFilterItem.entries,
)

internal object FilterBarItemSerializer : FieldEnumSerializer<SearchFilterItem>(
    "de.mm20.launcher2.config.SearchFilterBarItem", "search.filterBarItems", SearchFilterItem.entries,
)

/**
 * `search.barPosition`: a position of its own, or [Follow] the home bar's.
 * Separate from [SearchBarPosition] so that `home.searchBar.position` cannot
 * take `follow`, which would have nothing to follow.
 */
enum class InSearchBarPosition { Top, Bottom, Follow }

internal object SearchBarPositionInSearchSerializer : FieldEnumSerializer<InSearchBarPosition>(
    "de.mm20.launcher2.config.SearchBarPositionInSearch", "search.barPosition", InSearchBarPosition.entries,
)

@Serializable(with = SearchResultLayoutSerializer::class)
enum class SearchResultLayout {
    @SerialName("grid")
    Grid,

    @SerialName("list")
    List,
}

/**
 * One search action (#106). [type] is one of [SearchActionTypes.Configurable]:
 * `url` (a web search by URL template, [label] and [url] with `${'$'}{1}` for the
 * query, optionally pinned to the app [packageName] and with its [encoding]),
 * `app` (search inside the app [packageName], shown as [label]) or a built-in
 * by name, which takes no other field.
 */
@Serializable
data class SearchActionConfig(
    val type: String,
    val label: String? = null,
    val url: String? = null,
    @SerialName("package")
    val packageName: String? = null,
    val encoding: String? = null,
)

object SearchActionTypes {
    const val Url = "url"
    /** Where a `url` action's url takes the query. */
    const val QueryPlaceholder = "\${1}"
    const val App = "app"
    const val WebSearch = "websearch"

    /**
     * A custom intent action a user made on the device: read back as its type
     * and label, kept where it is when a pulled file names it, never created
     * by a file (review on #116).
     */
    const val Intent = "intent"

    /** The launcher's own actions, by the name the database stores them under. */
    val BuiltIn = setOf(
        "call", "message", "email", "contact", "alarm", "timer", "calendar", "website",
        WebSearch, "share", "private_space",
    )
    val Configurable = BuiltIn + setOf(Url, App)

    /** How a `url` action encodes the query; `url` is the default. */
    val Encodings = setOf("url", "form", "none")
    const val DefaultEncoding = "url"
}

internal object SearchResultLayoutSerializer : FieldEnumSerializer<SearchResultLayout>(
    "de.mm20.launcher2.config.SearchResultLayout", "search.layout", SearchResultLayout.entries,
)

/** The one place the search defaults live: today's behavior, so a file without `search` changes nothing. */
object SearchDefaults {
    const val Favorites = true
    const val AllApps = true
    val Layout = SearchResultLayout.Grid
    const val Labels = true
    const val Contacts = true
    const val Shortcuts = true
    const val FilterBar = true
    const val OpenKeyboard = true
    const val LaunchOnEnter = true
    const val Reversed = false
    const val HiddenItemsButton = false
    const val ListIcons = true
    const val AppDetails = true
    const val ContactsCallOnTap = false
    const val FrequentlyUsed = true
    const val FrequentlyUsedRows = 1
    const val MinFrequentlyUsedRows = 1
    /** What the settings screen offers. */
    const val MaxFrequentlyUsedRows = 4
    const val FavoritesEditButton = true
    const val CompactTags = false
    const val TransliteratorAuto = "auto"
    const val TransliteratorOff = "off"
    const val Transliterator = TransliteratorAuto
}

/**
 * `gestures` (#3 slice 2): what each gesture on the home screen does. A key
 * present manages that gesture; an absent one leaves the device's own.
 */
@Serializable
data class GesturesConfig(
    val swipeDown: GestureConfig? = null,
    val swipeUp: GestureConfig? = null,
    val swipeLeft: GestureConfig? = null,
    val swipeRight: GestureConfig? = null,
    val doubleTap: GestureConfig? = null,
    val longPress: GestureConfig? = null,
    val homeButton: GestureConfig? = null,
) {
    /** The gestures this names, by gesture. */
    fun byGesture(): Map<Gesture, GestureConfig> = buildMap {
        for (gesture in Gesture.entries) gesture.of(this@GesturesConfig)?.let { put(gesture, it) }
    }

    companion object {
        /** The config naming exactly [gestures]; a null value is left out. */
        fun of(gestures: Map<Gesture, GestureConfig?>) = GesturesConfig(
            swipeDown = gestures[Gesture.SwipeDown],
            swipeUp = gestures[Gesture.SwipeUp],
            swipeLeft = gestures[Gesture.SwipeLeft],
            swipeRight = gestures[Gesture.SwipeRight],
            doubleTap = gestures[Gesture.DoubleTap],
            longPress = gestures[Gesture.LongPress],
            homeButton = gestures[Gesture.HomeButton],
        )
    }
}

/** The seven gestures, each with its key under `gestures`. */
enum class Gesture(val key: String) {
    SwipeDown("swipeDown"),
    SwipeUp("swipeUp"),
    SwipeLeft("swipeLeft"),
    SwipeRight("swipeRight"),
    DoubleTap("doubleTap"),
    LongPress("longPress"),
    HomeButton("homeButton");

    /** Where this gesture sits in the file: `gestures.swipeLeft`. */
    val path: String get() = "gestures.$key"

    fun of(config: GesturesConfig): GestureConfig? = when (this) {
        SwipeDown -> config.swipeDown
        SwipeUp -> config.swipeUp
        SwipeLeft -> config.swipeLeft
        SwipeRight -> config.swipeRight
        DoubleTap -> config.doubleTap
        LongPress -> config.longPress
        HomeButton -> config.homeButton
    }
}

/**
 * One gesture's effect: one of the launcher's own [Action]s by name, or
 * launching an [App]. An app is always the object form of a favorite, so a
 * package name can never be read as an action.
 */
@Serializable(with = GestureConfigSerializer::class)
sealed interface GestureConfig {
    data class Action(val action: GestureActionName) : GestureConfig
    data class App(val app: Favorite) : GestureConfig
}

/**
 * The actions a file can give a gesture. Not the feed: it is hidden in
 * release builds (FeatureFlags.feed), and a configuration file must never be
 * a route around a feature flag. Not the widget pages either, which are gone
 * (Migration6).
 */
enum class GestureActionName { None, Search, Notifications, QuickSettings, ScreenLock, PowerMenu, Recents, LauncherSettings }

internal object GestureActionNameSerializer : FieldEnumSerializer<GestureActionName>(
    "de.mm20.launcher2.config.GestureActionName", "a gesture", GestureActionName.entries,
)

/** The action as the file names it: `screen-lock` for [GestureActionName.ScreenLock]. */
val GestureActionName.fileName: String get() = GestureActionNameSerializer.nameOf(this)

/** A string is an action by name; an object is an app, decoded as a favorite's object form. */
internal object GestureConfigSerializer : KSerializer<GestureConfig> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("de.mm20.launcher2.config.GestureConfig", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: GestureConfig) = when (value) {
        is GestureConfig.Action -> GestureActionNameSerializer.serialize(encoder, value.action)
        is GestureConfig.App -> Favorite.serializer().serialize(encoder, value.app)
    }

    override fun deserialize(decoder: Decoder): GestureConfig {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("A gesture can only be read from JSON")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonObject -> GestureConfig.App(jsonDecoder.json.decodeFromJsonElement(Favorite.serializer(), element))
            is JsonPrimitive if element.isString ->
                GestureConfig.Action(jsonDecoder.json.decodeFromJsonElement(GestureActionNameSerializer, element))
            else -> throw SerializationException("A gesture must be an action name or an app object")
        }
    }
}

/** The one place the gesture defaults live: the device's, so a file without `gestures` changes nothing. */
object GestureDefaults {
    val All: Map<Gesture, GestureConfig?> = mapOf(
        Gesture.SwipeDown to GestureConfig.Action(GestureActionName.Search),
        Gesture.SwipeUp to GestureConfig.Action(GestureActionName.Search),
        Gesture.SwipeLeft to GestureConfig.Action(GestureActionName.None),
        Gesture.SwipeRight to GestureConfig.Action(GestureActionName.None),
        Gesture.DoubleTap to GestureConfig.Action(GestureActionName.ScreenLock),
        Gesture.LongPress to GestureConfig.Action(GestureActionName.None),
        Gesture.HomeButton to GestureConfig.Action(GestureActionName.None),
    )
}
