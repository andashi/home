package de.mm20.launcher2.homegrid

/**
 * How search is laid out in one window, derived from the home grid's
 * geometry (#91), so search shows the home grid's columns at the home grid's
 * pitch: one column of results on a phone and on the fold's cover, two panes
 * at the seam on the fold's inner display.
 */
sealed interface SearchLayout {
    /** App columns: the home grid's configured columns, in every window. */
    val columns: Int

    data class Single(override val columns: Int) : SearchLayout

    /**
     * The inner display of a fold. [apps] holds favorites and apps - the half
     * the cover shows, in the home grid's columns; [results] holds the other
     * results. Offsets and widths are dp from the grid area's left edge.
     */
    data class TwoPane(
        override val columns: Int,
        val apps: Pane,
        val results: Pane,
    ) : SearchLayout

    data class Pane(val startDp: Float, val widthDp: Float) {
        val endDp: Float get() = startDp + widthDp
    }

    companion object {
        /**
         * [otherResults] is whether anything but apps has something to put in
         * the second pane - a shortcut, a contact, a permission banner, the
         * filter panel.
         *
         * Without it the inner display split in two whatever was found, and
         * the pane that holds shortcuts and contacts is empty for most
         * queries: measured on a Pixel 10 Pro Fold, apps began at x = 438 dp
         * with the left 44 % of an 852 dp screen blank, four columns wide on
         * a display that fits eight - the same four the cover shows at half
         * the width. So with nothing for the second pane there is no seam to
         * respect and the apps take the window, at the same cell pitch: the
         * row wraps at eight instead of four, and no icon changes size.
         */
        fun from(geometry: GridGeometry, otherResults: Boolean): SearchLayout {
            val fold = geometry.spec.foldColumn
            if (fold == null || geometry.isCover || !otherResults) return Single(geometry.visibleColumns)
            // Each half is exactly the home grid's cells on that side of the
            // fold line; the gap between the halves straddles the seam.
            val half = geometry.cellDp * fold + geometry.gapDp * (fold - 1)
            val left = Pane(0f, half)
            val rightStart = half + geometry.gapDp
            val rightColumns = geometry.spec.columns - fold
            val right = Pane(rightStart, geometry.cellDp * rightColumns + geometry.gapDp * (rightColumns - 1))
            val appsOnLeft = geometry.coverFirstColumn < fold
            return TwoPane(
                columns = fold,
                apps = if (appsOnLeft) left else right,
                results = if (appsOnLeft) right else left,
            )
        }
    }
}
