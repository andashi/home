package de.mm20.launcher2.homegrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search follows the home grid (#91): its columns, its pitch, and the fold's seam. */
class SearchLayoutTest {

    private fun geometry(formFactor: FormFactor, widthDp: Float, columns: Int = 4) =
        HomeGridGeometry.derive(formFactor, columns, widthDp, heightDp = 800f)

    @Test
    fun `a phone shows the home grid's columns in one column of results`() {
        assertEquals(SearchLayout.Single(4), SearchLayout.from(geometry(FormFactor.Phone, 396f), otherResults = true))
        assertEquals(SearchLayout.Single(5), SearchLayout.from(geometry(FormFactor.Phone, 396f, columns = 5), otherResults = true))
    }

    @Test
    fun `the fold's cover shows the configured columns, not the fold layout's eight`() {
        assertEquals(SearchLayout.Single(4), SearchLayout.from(geometry(FormFactor.Fold, 396f), otherResults = true))
    }

    @Test
    fun `the fold's inner display has two panes that meet at the seam`() {
        val g = geometry(FormFactor.Fold, 774f)
        val layout = SearchLayout.from(g, otherResults = true) as SearchLayout.TwoPane
        val half = g.cellDp * 4 + g.gapDp * 3

        assertEquals(4, layout.columns)
        // #93: the apps pane is the cover's half, the right one, exactly four
        // home cells wide; the results pane is the left half.
        assertEquals(SearchLayout.Pane(0f, half), layout.results)
        assertEquals(half + g.gapDp, layout.apps.startDp, 0.001f)
        assertEquals(774f, layout.apps.endDp, 0.001f)
    }

    @Test
    fun `nothing crosses the seam`() {
        val g = geometry(FormFactor.Fold, 774f)
        val layout = SearchLayout.from(g, otherResults = true) as SearchLayout.TwoPane
        val seam = g.cellDp * 4 + g.gapDp * 3 + g.gapDp / 2

        assertTrue(layout.results.endDp <= seam)
        assertTrue(layout.apps.startDp >= seam)
    }

    /** Control: a geometry whose cover were the left half puts the apps there. */
    @Test
    fun `the apps pane follows the cover's half`() {
        val g = geometry(FormFactor.Fold, 774f).copy(coverFirstColumn = 0)
        val layout = SearchLayout.from(g, otherResults = true) as SearchLayout.TwoPane
        val half = g.cellDp * 4 + g.gapDp * 3

        assertEquals(SearchLayout.Pane(0f, half), layout.apps)
        assertEquals(half + g.gapDp, layout.results.startDp, 0.001f)
    }

    @Test
    fun `with nothing for the second pane the inner display is one list across the window`() {
        // Measured on a Pixel 10 Pro Fold: apps began at x = 438 dp of an
        // 852 dp screen with the left 44 % blank, four columns wide on a
        // display that fits eight - the same four the cover shows at half
        // the width. With nothing for the second pane there is no seam to
        // respect.
        assertEquals(
            SearchLayout.Single(8),
            SearchLayout.from(geometry(FormFactor.Fold, 774f), otherResults = false),
        )
    }

    @Test
    fun `the collapse widens the row, it does not resize a cell`() {
        // Both layouts are cut from one geometry, so the cell pitch is the
        // same number in both: what changes is where the row wraps, four
        // columns against eight. An icon that changed size whenever a contact
        // appeared and vanished would be worse than the blank half.
        val g = geometry(FormFactor.Fold, 774f)
        val two = SearchLayout.from(g, otherResults = true) as SearchLayout.TwoPane
        val one = SearchLayout.from(g, otherResults = false) as SearchLayout.Single

        assertEquals(two.columns * 2, one.columns)
        assertEquals(g.cellDp * two.columns + g.gapDp * (two.columns - 1), two.apps.widthDp, 0.001f)
    }

    /** Control: the cover has one pane either way, so nothing about it moves. */
    @Test
    fun `the cover does not care what else was found`() {
        val g = geometry(FormFactor.Fold, 396f)

        assertEquals(
            SearchLayout.from(g, otherResults = true),
            SearchLayout.from(g, otherResults = false),
        )
    }

    @Test
    fun `panes follow the configured columns`() {
        val g = geometry(FormFactor.Fold, 774f, columns = 5)
        val layout = SearchLayout.from(g, otherResults = true) as SearchLayout.TwoPane

        assertEquals(5, layout.columns)
        assertEquals(g.cellDp * 5 + g.gapDp * 4, layout.apps.widthDp, 0.001f)
    }
}
