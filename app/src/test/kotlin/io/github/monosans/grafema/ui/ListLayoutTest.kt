package io.github.monosans.grafema.ui

import io.github.monosans.grafema.data.ListLayoutChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListLayoutTest {
    private val rows = listOf(1, 3, 40, 2, 1, 1)

    /** A screen 2000 pixels high with a bar of 100 below, and letters 60 apart from 700 on. */
    private val layout =
        ListLayout(
            rows = rows.map { Rows(it, 100f) },
            gap = 20f,
            height = 2000f,
            top = 100f,
            bottom = 1900f,
            letterAt = { 700f + 60f * it }
        )

    private fun rowsOf(vararg counts: Int) = counts.map { Rows(it, 100f) }

    /** Where the first row of a section is on the screen while the list stands at that section. */
    private fun topOf(section: Int): Float {
        val offset = rows.take(section).sumOf { it * 100 + 20 } + 20
        return layout.paddingTop + offset - layout.scrollOf(section)
    }

    @Test
    fun `the middle of a section is level with its letter`() {
        assertEquals(700f, topOf(0) + 50, 0.1f)
        assertEquals(760f, topOf(1) + 150, 0.1f)
        assertEquals(880f, topOf(3) + 100, 0.1f)
        assertEquals(1000f, topOf(5) + 50, 0.1f)
    }

    @Test
    fun `a section that is too long starts level with the rail`() {
        assertEquals(100f, topOf(2), 0.1f)
    }

    @Test
    fun `sections near the edges stay on the screen whole`() {
        val edges = ListLayout(rowsOf(4, 1, 4), 20f, 2000f, 100f, 1900f) { 150f + 850 * it }
        assertEquals(100f, edges.paddingTop + 20 - edges.scrollOf(0), 0.1f)
        assertEquals(1500f, edges.paddingTop + 420 + 120 + 20 - edges.scrollOf(2), 0.1f)
    }

    @Test
    fun `the list ends where its last section stands at its letter`() {
        val content = rows.sumOf { it * 100 + 20 }
        val end = layout.paddingTop + content + layout.paddingBottom - 2000
        assertEquals(end, layout.scrollOf(rows.lastIndex), 0.1f)
        assertEquals(0f, layout.scrollOf(0), 0.1f)
    }

    @Test
    fun `a last section higher than the screen ends above the navigation bar`() {
        val tall = ListLayout(rowsOf(1, 40), 20f, 2000f, 100f, 1900f) { 700f + 60f * it }
        assertEquals(100f, tall.paddingBottom, 0.1f)
    }

    @Test
    fun `every section is the current one at its letter`() {
        val scrolls = rows.indices.map(layout::scrollOf)
        assertEquals(scrolls.sorted(), scrolls)
        assertEquals(rows.indices.toList(), scrolls.map(layout::sectionAt))
        // The long one stays current until its last rows are in sight.
        assertEquals(2, layout.sectionAt(layout.scrollOf(2) + 2200))
    }

    @Test
    fun `the position goes evenly from one section to the next`() {
        for (section in rows.indices) {
            assertEquals(section.toFloat(), layout.positionAt(layout.scrollOf(section)), 0.001f)
        }
        val halfway = (layout.scrollOf(3) + layout.scrollOf(4)) / 2
        assertEquals(3.5f, layout.positionAt(halfway), 0.001f)
        assertEquals(0f, layout.positionAt(layout.scrollOf(0) - 50), 0f)
        assertEquals(5f, layout.positionAt(layout.scrollOf(5) + 50), 0f)
    }

    @Test
    fun `the first row in sight tells how far the list is scrolled`() {
        assertEquals(0f, layout.scrollAt(0, 0), 0.1f)
        assertEquals(120f, layout.scrollAt(1, 0), 0.1f)
        // The second row of the second section: the gap above the section is behind it.
        assertEquals(245f, layout.scrollAt(2, 5), 0.1f)
        assertTrue(layout.scrollAt(layout.firstRowOf(3), 0) > layout.scrollAt(43, 0))
    }

    @Test
    fun `rows of a grid are higher than those of a list`() {
        val sections = listOf(Rows(1, 100f), Rows(3, 150f), Rows(2, 100f))
        val mixed = ListLayout(sections, 20f, 2000f, 100f, 1900f) { 700f + 60f * it }
        val top = mixed.paddingTop + 120 + 20 - mixed.scrollOf(1)
        assertEquals(760f, top + 225, 0.1f)
        assertEquals(120f + 20 + 300 + 5, mixed.scrollAt(3, 5), 0.1f)
        assertEquals(120f + 470, mixed.scrollAt(4, 0), 0.1f)
    }

    @Test
    fun `only a letter that doesn't fit becomes a grid, as wide as reach asks for`() {
        val phone = ListRoom(columns = 1, rows = 9, gridColumns = 3..4, gridRows = 7)
        val expected = mapOf(1 to null, 9 to null, 10 to 3, 21 to 3, 22 to 4, 28 to 4, 60 to 4)
        assertEquals(expected, expected.mapValues { phone.gridColumnsFor(it.key) })
        // With very large text two names side by side are still easier than a long way to scroll.
        assertEquals(2, phone.copy(gridColumns = 2..2).gridColumnsFor(20))
        assertEquals(null, phone.copy(gridColumns = 1..1).gridColumnsFor(20))
        // A phone on its side has two columns of apps anyway.
        val onSide = ListRoom(columns = 2, rows = 5, gridColumns = 5..8, gridRows = 3)
        assertEquals(null, onSide.gridColumnsFor(10))
        assertEquals(5, onSide.gridColumnsFor(13))
    }

    @Test
    fun `three apps stand side by side even on a narrow phone with letters on both sides`() {
        fun columnsOn(width: Int, sides: Int) = letterColumns((width - 48 * sides - 60) / 72f)

        assertEquals(3..3, columnsOn(width = 360, sides = 1))
        assertEquals(3..3, columnsOn(width = 360, sides = 2))
        assertEquals(3..3, columnsOn(width = 375, sides = 2))
        assertEquals(3..4, columnsOn(width = 412, sides = 1))
        assertEquals(6..8, columnsOn(width = 800, sides = 2))
        // Large text leaves less.
        assertEquals(2..2, letterColumns(2.4f))
        assertEquals(1..1, letterColumns(0.7f))
    }

    @Test
    fun `the user can have a grid or a list under every letter`() {
        val grid = ListRoom(1, rows = 9, 3..4, gridRows = 7, ListLayoutChoice.GRID)
        assertEquals(listOf(3, 3), listOf(1, 10).map { grid.gridColumnsFor(it, most = 21) })
        assertEquals(listOf(4, 4), listOf(1, 22).map { grid.gridColumnsFor(it, most = 22) })
        assertEquals(null, grid.copy(gridColumns = 1..1).gridColumnsFor(20))
        assertEquals(null, grid.copy(layout = ListLayoutChoice.LIST).gridColumnsFor(60))
    }
}
