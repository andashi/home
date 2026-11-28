package de.mm20.launcher2.ui.launcher.glass

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.config.GlassDefaults
import de.mm20.launcher2.glass.Contrast
import de.mm20.launcher2.glass.GlassInputs
import de.mm20.launcher2.glass.GlassLook
import de.mm20.launcher2.glass.GlassStyle
import de.mm20.launcher2.glass.ResolvedGlass
import de.mm20.launcher2.ui.locals.LocalPreferDarkContentOverWallpaper
import de.mm20.launcher2.ui.theme.LocalLauncherColorSchemes

/**
 * The glass values surfaces draw with, contrast applied; the contract's
 * defaults until provided. Dynamic for the same reason as
 * [LocalGlassBackdrop]: a static local's change did not reach the glass
 * inside a popup, so a menu open across a config change kept the old tint.
 */
val LocalGlassStyle = compositionLocalOf { DefaultStyle }

/** `appearance.glass` at its defaults (ADR 0002, "Glass"). */
internal val DefaultStyle = GlassStyle.resolve(
    GlassInputs(GlassDefaults.Blur, GlassDefaults.Tint, GlassDefaults.Radius, GlassDefaults.Floor, Contrast.Medium)
)

/** What a glass surface drew, for tests: the tint alpha, the corner radius, the scrim, pill or card. */
data class GlassSurfaceInfo(
    val tint: Float,
    val radiusDp: Float,
    val scrimAlpha: Float,
    val pill: Boolean,
    /** The edge lens bends the backdrop (#82). */
    val lens: Boolean = false,
    /** The directional rim is drawn (#82). */
    val rim: Boolean = false,
    /** The edges where this segment meets the next one of the same card (#91). */
    val openEdges: Set<GlassEdge> = emptySet(),
    /** The lens's corner radius in dp; null lenses the surface as a pill (#91). */
    val lensRadiusDp: Float? = null,
    /** What it painted under its content (#249). */
    val layers: GlassLayers,
)

/**
 * What a glass surface paints under its content, after the backdrop and
 * before the contrast scrim: an opaque [floor] or none, then the [tint].
 */
data class GlassLayers(val floor: Color?, val tint: Color)

/**
 * The layers of a surface: a ground in the [onGlass] scheme, then its tint in
 * that same scheme, over whatever lies beneath.
 *
 * Every layer comes from [onGlass] - the scheme the surface's text already
 * takes (#242) - so text and background are one scheme's pair whatever is
 * behind them. #249 established this for an [overlay] without a backdrop,
 * where the launcher's own content read through the tint: 43.8 % of
 * text/background pairs met 4.5:1, and an opaque ground in [onGlass] took it
 * to 100 %. It fixed one branch of this decision. The other branch - a card
 * over the wallpaper, and every search surface over the blurred backdrop -
 * kept the tint alone, and measures exactly what the overlay measured before
 * that fix: **43.8 %, the worst of them 1.00:1**, text in the colour of its
 * own background. One platform bit chooses the scheme for the whole image, so
 * a two-tone wallpaper is wrong on one of its halves by construction (#266).
 *
 * So the ground is painted everywhere, and [floorAlpha] says how much of what
 * lies beneath may reach the text: at most `1 - floorAlpha` of it. An overlay
 * with nothing drawn under it keeps a fully opaque ground - there is no
 * backdrop to preserve, and the launcher's own content behind it is noise,
 * not depth.
 *
 * The look does not rest on see-through and never did: the 24 dp blur, the
 * rim and the specular carry it, and `1 - floorAlpha` of the blurred
 * wallpaper still reaches the surface.
 */
internal fun glassLayers(
    onGlass: ColorScheme,
    tintAlpha: Float,
    floorAlpha: Float,
    overlay: Boolean,
    backdrop: Boolean,
    carriesText: Boolean,
    /**
     * Whether this surface is a stronger one - a selected filter, the best
     * match, an icon chip. It used to mean nothing but a higher tint alpha,
     * which stopped being visible the moment a ground went under it: the
     * tint and the ground were the same colour, so raising the tint from
     * 0.12 to 0.32 over an opaque ground of that colour changed no pixel.
     * A selected chip and an unselected one measured **byte-identical**, and
     * only the check told them apart - while GlassChipTest went on passing,
     * because it asserts the tint this surface reports rather than what it
     * paints.
     *
     * So a stronger surface takes a different ground, not a stronger one.
     */
    boosted: Boolean,
): GlassLayers {
    // The ground exists so text does not have to be read against a photograph.
    // A surface with no text of its own has nothing to protect and pays the
    // whole cost - an app icon's chip is the most visible glass in the
    // launcher, and a ground turns it from glass into a tile.
    val alpha = when {
        overlay && !backdrop -> 1f
        !carriesText -> 0f
        else -> floorAlpha
    }
    // A stronger surface is a different colour, not more of the same one.
    // surfaceVariant is the scheme's own answer to "this belongs with the
    // surface but is not it", and onSurface is specified against both, so
    // the text keeps its pair either way.
    val base = if (boosted) onGlass.surfaceVariant else onGlass.surface
    return GlassLayers(
        // At 0 there is no ground at all, which is the behaviour before #266
        // and what `appearance.glass.floor: 0` asks for. Null rather than a
        // transparent rect, so nothing is drawn and the tests can tell the
        // two states apart.
        floor = base.copy(alpha = alpha).takeIf { alpha > 0f },
        tint = base.copy(alpha = tintAlpha),
    )
}

/**
 * An edge where a surface continues into the next segment of the same card
 * (#91): a lazily laid out result list is one card made of row slices, and
 * the slices must not show corners, rim or specular where they meet.
 */
enum class GlassEdge { Top, Bottom }

val GlassSurfaceKey = SemanticsPropertyKey<GlassSurfaceInfo>("GlassSurface")

/**
 * A glass surface (ADR 0004, #75): the backdrop region under it, clipped to
 * the glass radius (or a pill), a tint of the zone's surface color, the
 * contrast scrim, a 1 dp inner highlight and a top-edge specular. Nothing
 * else - no refraction, no motion.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    pill: Boolean = false,
    /** A shape of its own (the icon chip's squircle); null is the glass radius or the pill. */
    shape: Shape? = null,
    /** Added to the tint: an icon chip is a little stronger than a card (#76). */
    tintBoost: Float = 0f,
    /** Edges that continue into the next segment of the same card (#91). */
    openEdges: Set<GlassEdge> = emptySet(),
    /**
     * The lens's corner radius for a custom [shape] that is not the icon
     * chip's squircle: 0 for a rectangle, the shape's radius otherwise.
     * Null lenses [shape] as a pill, which is right only for the squircle.
     */
    lensRadius: Dp? = null,
    /**
     * An overlay over the launcher's own content - a menu, a sheet, a popup -
     * rather than a card over the wallpaper. Without a backdrop it gets an
     * opaque floor, so its text reads whatever lies under it (#249).
     */
    overlay: Boolean = false,
    /**
     * Whether anything on this surface is read. False only where the content
     * is a picture: an app icon's chip holds a bitmap and its label sits
     * outside it, so the ground that keeps text off the wallpaper (#266) buys
     * nothing there and costs the look the glass exists for.
     *
     * It is phrased as the fact rather than as "no ground", so that whoever
     * puts a word on such a surface meets a flag that has become untrue.
     */
    carriesText: Boolean = true,
    content: @Composable () -> Unit,
) {
    val style = LocalGlassStyle.current
    val outline = glassOutline(style.radiusDp, pill, shape, openEdges)
    val tintAlpha = (style.tint + tintBoost).coerceIn(0f, 1f)
    val schemes = LocalLauncherColorSchemes.current
    // Text on glass takes the scheme that matches the wallpaper showing
    // through it, the rule the home grid and the resting search bar already
    // follow. The theme's scheme was illegible whenever theme and wallpaper
    // disagreed in brightness: 1.02 to 1.51:1 in search (#242).
    val onGlass = schemes?.let { if (LocalPreferDarkContentOverWallpaper.current) it.light else it.dark }
        ?: MaterialTheme.colorScheme
    val layers = glassLayers(
        onGlass = onGlass,
        tintAlpha = tintAlpha,
        floorAlpha = style.floor,
        overlay = overlay,
        backdrop = LocalGlassBackdrop.current != null,
        carriesText = carriesText,
        boosted = tintBoost > 0f,
    )
    // The lens follows the real outline: the glass radius, the pill, or a
    // custom shape's own radius; only the icon chip's squircle - and a
    // custom shape that names none - is lensed as a pill, which it is within
    // a pixel or two at icon size.
    val lensAsPill = pill || (shape != null && lensRadius == null)
    val lensCorner = when {
        lensAsPill -> null
        shape != null -> lensRadius
        else -> style.radiusDp.dp
    }
    val info = GlassSurfaceInfo(
        tintAlpha, style.radiusDp, style.scrimAlpha, pill, lens = true, rim = false, openEdges = openEdges,
        lensRadiusDp = lensCorner?.value, layers = layers,
    )
    Box(
        modifier = modifier
            .semantics { this[GlassSurfaceKey] = info }
            .clip(outline)
            // Drawn first: the blurred wallpaper under this surface.
            .glassBackdrop(
                lens = true,
                cornerRadius = lensCorner ?: 0.dp,
                pill = lensAsPill,
                openEdges = openEdges,
            )
            .drawBehind {
                layers.floor?.let { drawRect(it) }
                drawRect(layers.tint)
                if (style.scrimAlpha > 0f) drawRect(Color.Black.copy(alpha = style.scrimAlpha))
                // The top-edge specular: a short fade from white to nothing,
                // only on the card's real top edge.
                if (GlassEdge.Top in openEdges) return@drawBehind
                // Capped against the surface as well as in dp. 24 dp is a
                // sliver on a card and three quarters of a 32 dp chip, where
                // it stopped reading as a lit edge and became a gradient
                // painted over the whole pill.
                val height = minOf(size.height * SpecularMaxFraction, SpecularHeight.toPx())
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = SpecularAlpha),
                        1f to Color.Transparent,
                        startY = 0f,
                        endY = height,
                    ),
                    size = Size(size.width, height),
                )
            }
            // No rim. #82 drew one all the way round - white from 8 % along
            // the sides to 55 % at the top-left, as a sweep gradient - to
            // suggest a lit edge. On a card it reads as light; on a 32 dp
            // chip the same stroke is a ring with a visible gradient in it,
            // and the launcher is mostly chips. An outline is also not what
            // this material is: glass is told from its surroundings by what
            // shows through it and by the light that catches its top edge,
            // not by being drawn around.
            //
            // The specular stays, and it is now the whole of the edge light.
            // Kept as one removal rather than a per-surface exception, so
            // there is one look to reason about (ADR 0004).
            ,
        propagateMinConstraints = true,
    ) {
        MaterialTheme(
            colorScheme = onGlass,
            motionScheme = MaterialTheme.motionScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            CompositionLocalProvider(LocalContentColor provides onGlass.onSurface) {
                content()
            }
        }
    }
}

private val SpecularHeight = 24.dp

/**
 * The most of a surface's height the specular may cover. Light catches an
 * edge; past about a quarter it stops being an edge and becomes a wash, which
 * is what a 24 dp fade did to a 32 dp chip.
 */
private const val SpecularMaxFraction = 0.25f
private const val SpecularAlpha = 0.18f
internal val RimBrush = Brush.sweepGradient(
    colorStops = GlassLook.RimStops.map { (at, alpha) -> at to Color.White.copy(alpha = alpha) }.toTypedArray(),
)

/** How a surface draws its rim (#122). */
internal enum class GlassRimKind {
    /** Modifier.border: a rounded rectangle or a pill, drawn directly. */
    Border,

    /** A stroke of the outline, clipped to the surface ([drawGlassRim]). */
    Stroke,
}

/**
 * The rim for [shape]. A segment strokes around its seams (#91). A closed
 * card or pill keeps Modifier.border, which draws a corner-based shape
 * directly. Any other shape - the icon chip's squircle - is stroked too:
 * Modifier.border builds a generic shape's rim with Path.op and rasterizes
 * it on the CPU, again on every size change, and on unfold that was most of
 * the launcher's first frame (#122).
 */
internal fun glassRimKind(shape: Shape, openEdges: Set<GlassEdge>): GlassRimKind = when {
    openEdges.isNotEmpty() -> GlassRimKind.Stroke
    shape is CornerBasedShape -> GlassRimKind.Border
    else -> GlassRimKind.Stroke
}

/** The directional rim on its own, for tests: the same stroke every surface draws. */
internal fun Modifier.glassRim(shape: androidx.compose.ui.graphics.Shape): Modifier =
    border(GlassLook.RimWidthDp.dp, RimBrush, shape)

/** The outline of a surface: the pill, the given [shape] or the glass radius, square on [openEdges]. */
internal fun glassOutline(radiusDp: Float, pill: Boolean, shape: Shape?, openEdges: Set<GlassEdge>): Shape {
    if (shape != null) return shape
    if (pill) return RoundedCornerShape(percent = 50)
    val top = if (GlassEdge.Top in openEdges) 0.dp else radiusDp.dp
    val bottom = if (GlassEdge.Bottom in openEdges) 0.dp else radiusDp.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** A rim stroke laid out for one size: [glassRimStroke] builds it, [drawGlassRim] draws it. */
internal class GlassRimStroke(
    val outline: Outline,
    val stroke: Stroke,
    val above: Float,
)

/**
 * The rim of [shape] at [size]. On an open edge the outline is stroked as if
 * it went on past the edge and then clipped to the surface: the sides run to
 * the seam without a gap, and the stroke along the seam falls outside.
 */
internal fun glassRimStroke(
    shape: Shape,
    openEdges: Set<GlassEdge>,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): GlassRimStroke {
    val stroke = with(density) { GlassLook.RimWidthDp.dp.toPx() }
    val above = if (GlassEdge.Top in openEdges) stroke * 2 else 0f
    val below = if (GlassEdge.Bottom in openEdges) stroke * 2 else 0f
    // Inset by half the stroke, as Modifier.border does, so the whole rim
    // lies inside the surface's clip.
    val extended = Size(size.width - stroke, size.height + above + below - stroke)
    return GlassRimStroke(shape.createOutline(extended, layoutDirection, density), Stroke(stroke), above)
}

/** Draws [rim] into this scope, clipped to it (tests draw it into a bitmap). */
internal fun DrawScope.drawGlassRim(rim: GlassRimStroke) {
    val inset = rim.stroke.width / 2f
    clipRect {
        translate(left = inset, top = inset - rim.above) {
            drawOutline(rim.outline, RimBrush, style = rim.stroke)
        }
    }
}

/**
 * The open edges of segment [index] of [count] in one card (#91). With
 * [reverse] the list is laid out bottom up (search bar at the bottom), so the
 * first segment is the card's bottom.
 */
fun segmentEdges(index: Int, count: Int, reverse: Boolean = false): Set<GlassEdge> {
    val first = index == 0
    val last = index == count - 1
    val top = if (reverse) last else first
    val bottom = if (reverse) first else last
    return buildSet {
        if (!top) add(GlassEdge.Top)
        if (!bottom) add(GlassEdge.Bottom)
    }
}
