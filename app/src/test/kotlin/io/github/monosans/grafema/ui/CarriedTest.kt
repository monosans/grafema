package io.github.monosans.grafema.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Widget
import org.junit.Assert.assertEquals
import org.junit.Test

class CarriedTest {
    private val order = WidgetOrder(List(3) { Widget(it, 102, columns = 2) }, isLow = false)

    /** One below the other, 100 dp high each, in a row that is 200 dp wider than they are. */
    private fun middleOf(order: WidgetOrder, id: Int): DpOffset {
        val index = order.widgets.indexOfFirst { it.id == id }
        val x =
            when (order.widgets[index].place) {
                Place.CENTER -> 100.dp
                Place.END -> 200.dp
                else -> 0.dp
            }
        return DpOffset(x, 100.dp * index + if (order.isLow) 150.dp else 0.dp)
    }

    private fun nearest(id: Int, x: Int, y: Int, order: WidgetOrder = this.order) =
        nearestOrder(order, id, DpOffset(x.dp, y.dp)) { middleOf(it, id) }

    @Test
    fun `a widget goes where it is carried`() {
        fun orderAt(y: Int) = nearest(0, 0, y).run { widgets.map(Widget::id) to isLow }
        assertEquals(listOf(0, 1, 2) to false, orderAt(-50))
        assertEquals(listOf(1, 0, 2) to false, orderAt(100))
        assertEquals(listOf(1, 2, 0) to false, orderAt(200))
        // There is no other way to get that far down.
        assertEquals(listOf(1, 2, 0) to true, orderAt(400))
    }

    @Test
    fun `a widget in a wide row stands where it is let go`() {
        assertEquals(Place.END, nearest(1, 190, 100).widgets[1].place)
        assertEquals(Place.CENTER, nearest(1, 110, 100).widgets[1].place)
        // It keeps following the clock as long as nobody moves it sideways.
        assertEquals(order, nearest(1, 20, 100))
    }

    @Test
    fun `a finger between two places changes nothing`() {
        val moved = nearest(0, 0, 55)
        assertEquals(listOf(1, 0, 2), moved.widgets.map(Widget::id))
        assertEquals(moved, nearest(0, 0, 47, moved))
        assertEquals(order, nearest(0, 0, 53))
    }

    @Test
    fun `a widget that is gone changes nothing`() {
        assertEquals(order, nearest(7, 0, 100))
    }
}
