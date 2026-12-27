package io.github.monosans.grafema.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderCardTest {
    private val room = IntRect(left = 10, top = 300, right = 410, bottom = 900)

    @Test
    fun `a folder has its middle under the finger`() {
        assertEquals(IntOffset(100, 500), place(finger = Offset(200f, 600f)))
    }

    @Test
    fun `a folder goes no further than a thumb`() {
        assertEquals(IntOffset(10, 300), place(finger = Offset(20f, 100f)))
        assertEquals(IntOffset(210, 700), place(finger = Offset(400f, 890f)))
    }

    @Test
    fun `a folder too large for its place begins at the top of it`() {
        assertEquals(
            IntOffset(10, 300),
            placeUnder(Offset(200f, 600f), IntSize(500, 700), room)
        )
    }

    @Test
    fun `a folder is about as wide as it is high`() {
        val columns =
            listOf(1, 2, 4, 5, 9, 10, 17, 40).associateWith {
                folderColumns(it, max = 5, rows = 6)
            }
        assertEquals(
            mapOf(1 to 2, 2 to 2, 4 to 2, 5 to 3, 9 to 3, 10 to 4, 17 to 5, 40 to 5),
            columns
        )
        assertEquals(3, folderColumns(40, max = 3, rows = 6))
    }

    @Test
    fun `a folder on a low screen gets wider before it has to scroll`() {
        assertEquals(6, folderColumns(12, max = 8, rows = 2))
        assertEquals(8, folderColumns(20, max = 8, rows = 2))
    }

    @Test
    fun `a menu goes where there is more space and leaves the finger's place in sight`() {
        val size = IntSize(200, 200)
        assertEquals(IntOffset(100, 450), placeBeside(Offset(200f, 400f), size, room, gap = 50))
        assertEquals(IntOffset(100, 550), placeBeside(Offset(200f, 800f), size, room, gap = 50))
        // A widget at the top is out of a thumb's reach, but the finger is there already.
        assertEquals(IntOffset(100, 150), placeBeside(Offset(200f, 100f), size, room, gap = 50))
    }

    @Test
    fun `a menu too high for either side is under the finger`() {
        val size = IntSize(200, 400)
        assertEquals(IntOffset(100, 400), placeBeside(Offset(200f, 600f), size, room, gap = 50))
    }

    private fun place(finger: Offset) = placeUnder(finger, IntSize(200, 200), room)
}
