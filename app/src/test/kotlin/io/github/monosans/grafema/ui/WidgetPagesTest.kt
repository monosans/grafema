package io.github.monosans.grafema.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.CellRange
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetSizes
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPagesTest {
    private val heights = listOf(100.dp, 200.dp, 60.dp, 80.dp)

    @Test
    fun `widgets stand one below the other as long as there is room`() {
        assertEquals(
            WidgetStack(listOf(listOf(0, 1, 2, 3)), 440.dp),
            stackOf(heights, room = 440.dp, most = 500.dp)
        )
    }

    @Test
    fun `small widgets share a page as high as the highest widget`() {
        assertEquals(
            WidgetStack(listOf(listOf(0), listOf(1), listOf(2, 3)), 200.dp),
            stackOf(heights, room = 439.dp, most = 500.dp)
        )
    }

    @Test
    fun `a widget shrinks rather than scroll`() {
        assertEquals(
            WidgetStack(listOf(listOf(0), listOf(1), listOf(2, 3)), 150.dp),
            stackOf(heights, room = 0.dp, most = 150.dp)
        )
        assertEquals(
            WidgetStack(listOf(listOf(0)), 90.dp),
            stackOf(heights.take(1), room = 0.dp, most = 90.dp)
        )
    }

    @Test
    fun `widgets that follow each other share a row as long as they fit`() {
        val any = CellRange(1, 1..4)

        fun rowsOf(vararg columns: Int) = rowsOf(
            columns.mapIndexed { index, count -> Widget(index, 102, count) },
            columns.map { WidgetSizes(any, any) }
        )
        assertEquals(listOf(listOf(0, 1), listOf(2)), rowsOf(2, 2, 2))
        assertEquals(listOf(listOf(0), listOf(1), listOf(2, 3)), rowsOf(2, 4, 3, 1))
        assertEquals(listOf(listOf(0, 1, 2, 3)), rowsOf(1, 1, 1, 1))
    }

    @Test
    fun `a widget takes no more columns than it can`() {
        val narrow = WidgetSizes(CellRange(2, 2..2), CellRange(1, 1..1))
        val widgets = listOf(Widget(1, 102), Widget(2, 102))
        assertEquals(listOf(listOf(0, 1)), rowsOf(widgets, listOf(narrow, narrow)))
    }

    @Test
    fun `a wide screen has two columns, about as high as each other`() {
        assertEquals(listOf(listOf(0, 1, 2, 3)), columnsOf(heights, isWide = false))
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), columnsOf(heights, isWide = true))
        assertEquals(listOf(listOf(0)), columnsOf(heights.take(1), isWide = true))
    }

    private fun spans(vararg spans: Pair<Int, Int>) = spans.map { (start, end) -> start.dp..end.dp }

    @Test
    fun `up and down lead to the widget right above or below`() {
        val places = listOf(listOf(listOf(0, 1), listOf(2), listOf(3, 4)))
        val spans = spans(0 to 2, 2 to 4, 0 to 4, 0 to 2, 2 to 4)
        val moves = { index: Int -> movesOf(index, places, spans, pagesFor = null) }
        assertEquals(mapOf(WidgetMove.DOWN to 2, WidgetMove.BACK to 0), moves(1))
        assertEquals(mapOf(WidgetMove.UP to 0, WidgetMove.DOWN to 3), moves(2))
        assertEquals(mapOf(WidgetMove.UP to 2, WidgetMove.FORTH to 4), moves(3))

        val uneven = listOf(listOf(listOf(0, 1, 2), listOf(3, 4)))
        val widths = spans(0 to 1, 1 to 2, 2 to 4, 0 to 2, 2 to 4)
        assertEquals(3, movesOf(1, uneven, widths, pagesFor = null)[WidgetMove.DOWN])
        assertEquals(4, movesOf(2, uneven, widths, pagesFor = null)[WidgetMove.DOWN])
        assertEquals(2, movesOf(4, uneven, widths, pagesFor = null)[WidgetMove.UP])
    }

    @Test
    fun `only widgets in sight are to the side, others are on another page`() {
        val places = listOf(listOf(listOf(0), listOf(1)), listOf(listOf(2)), listOf(listOf(3)))
        val spans = List(4) { 0.dp..4.dp }
        val moves = { index: Int -> movesOf(index, places, spans) { places } }
        assertEquals(mapOf(WidgetMove.DOWN to 1, WidgetMove.NEXT_PAGE to 2), moves(0))
        assertEquals(mapOf(WidgetMove.PREVIOUS_PAGE to 1, WidgetMove.NEXT_PAGE to 3), moves(2))
        assertEquals(emptyMap<WidgetMove, Int>(), moves(4))
        assertEquals(
            mapOf(WidgetMove.DOWN to 1, WidgetMove.FORTH to 2),
            movesOf(0, places, spans, pagesFor = null)
        )
    }

    @Test
    fun `a row that isn't full goes from one place to the next`() {
        val starts = mapOf(Place.START to 16.dp, Place.CENTER to 60.dp, Place.END to 104.dp)
        assertEquals(mapOf(WidgetMove.FORTH to Place.CENTER), placesBeside(16.dp, starts))
        assertEquals(
            mapOf(WidgetMove.BACK to Place.START, WidgetMove.FORTH to Place.END),
            placesBeside(60.dp, starts)
        )
        assertEquals(mapOf(WidgetMove.BACK to Place.CENTER), placesBeside(104.dp, starts))

        val full = Place.entries.associateWith { 16.dp + 0.01.dp * it.ordinal }
        assertEquals(emptyMap<WidgetMove, Place>(), placesBeside(16.dp, full))
    }

    @Test
    fun `a widget really gets to the other page`() {
        val sizes = WidgetSizes(CellRange(1, 1..4), CellRange(1, 1..4))
        val shown = listOf(Widget(1, 102, 4), Widget(2, 102, 1), Widget(3, 220, 1))
        val pagesFor = { order: List<Int> ->
            pagesOf(order.map(shown::get), order.map { sizes }, room = 300.dp, most = 276.dp).pages
        }
        val places = pagesFor(listOf(0, 1, 2))
        assertEquals(listOf(listOf(listOf(0)), listOf(listOf(1, 2))), places)
        // With the next one it would stay on the same page, where both fit.
        assertEquals(
            listOf(listOf(listOf(0), listOf(1)), listOf(listOf(2))),
            pagesFor(listOf(1, 0, 2))
        )
        assertEquals(
            mapOf(WidgetMove.NEXT_PAGE to 2),
            movesOf(0, places, spans(0 to 4, 0 to 1, 1 to 2), pagesFor)
        )
    }

    @Test
    fun `widgets stand where their row does`() {
        val boxes = listOf(DpSize(100.dp, 50.dp), DpSize(100.dp, 70.dp), DpSize(200.dp, 60.dp))
        val columns = listOf(listOf(listOf(0, 1), listOf(2)))
        fun spots(place: Place) = spotsOf(columns, boxes, width = 424.dp) { place }
        assertEquals(
            mapOf(
                0 to DpOffset(16.dp, 0.dp),
                1 to DpOffset(116.dp, 0.dp),
                2 to DpOffset(16.dp, 70.dp)
            ),
            spots(Place.START)
        )
        assertEquals(DpOffset(116.dp, 70.dp), spots(Place.CENTER)[2])
        assertEquals(DpOffset(216.dp, 70.dp), spots(Place.END)[2])
        assertEquals(
            DpOffset(440.dp, 0.dp),
            spotsOf(listOf(listOf(listOf(0)), listOf(listOf(1))), boxes, 424.dp) {
                Place.START
            }[1]
        )
    }
}
