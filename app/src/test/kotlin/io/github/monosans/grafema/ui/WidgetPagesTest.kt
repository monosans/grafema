package io.github.monosans.grafema.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.CellRange
import io.github.monosans.grafema.data.HomePlace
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

    @Test
    fun `up and down lead to the widget right above or below`() {
        val places = listOf(listOf(listOf(0, 1), listOf(2), listOf(3, 4)))
        assertEquals(
            mapOf(WidgetMove.DOWN to 2, WidgetMove.BACK to 0),
            movesOf(1, places, hasPages = true)
        )
        assertEquals(
            mapOf(WidgetMove.UP to 0, WidgetMove.DOWN to 3),
            movesOf(2, places, hasPages = true)
        )
        assertEquals(
            mapOf(WidgetMove.UP to 2, WidgetMove.FORTH to 4),
            movesOf(3, places, hasPages = true)
        )
    }

    @Test
    fun `only widgets in sight are to the side, others are on another page`() {
        val places = listOf(listOf(listOf(0), listOf(1)), listOf(listOf(2)), listOf(listOf(3)))
        assertEquals(
            mapOf(WidgetMove.DOWN to 1, WidgetMove.NEXT_PAGE to 2),
            movesOf(0, places, hasPages = true)
        )
        assertEquals(
            mapOf(WidgetMove.PREVIOUS_PAGE to 1, WidgetMove.NEXT_PAGE to 3),
            movesOf(2, places, hasPages = true)
        )
        assertEquals(
            mapOf(WidgetMove.DOWN to 1, WidgetMove.FORTH to 2),
            movesOf(0, places, hasPages = false)
        )
        assertEquals(emptyMap<WidgetMove, Int>(), movesOf(4, places, hasPages = true))
    }

    @Test
    fun `widgets stand where their row does`() {
        val boxes = listOf(DpSize(100.dp, 50.dp), DpSize(100.dp, 70.dp), DpSize(200.dp, 60.dp))
        val columns = listOf(listOf(listOf(0, 1), listOf(2)))
        fun spots(place: HomePlace) = spotsOf(columns, boxes, width = 424.dp) { place }
        assertEquals(
            mapOf(
                0 to DpOffset(16.dp, 0.dp),
                1 to DpOffset(116.dp, 0.dp),
                2 to DpOffset(16.dp, 70.dp)
            ),
            spots(HomePlace.START)
        )
        assertEquals(DpOffset(116.dp, 70.dp), spots(HomePlace.CENTER)[2])
        assertEquals(DpOffset(216.dp, 70.dp), spots(HomePlace.END)[2])
        assertEquals(
            DpOffset(440.dp, 0.dp),
            spotsOf(listOf(listOf(listOf(0)), listOf(listOf(1))), boxes, 424.dp) {
                HomePlace.START
            }[1]
        )
    }
}
