package io.github.monosans.grafema.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource.Companion.UserInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import io.github.monosans.grafema.data.RailSide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListPullTest {
    private val state = HomeState()
    private val layout = ListLayout(listOf(Rows(1, 64f)), 16f, 640f, 64f, 600f, letterAt = { 100f })
    private var calls = 0
    private val pull =
        ListPull(state, Density(1f), onPullDown = { calls++ }) {
            state.startPull(layout, RailSide.END)
            true
        }
    private val edge = pull.fromEdge

    @Test
    fun `a swipe down on the home screen calls the notifications once`() {
        pull.drag(10f)
        assertEquals(0, calls)
        repeat(5) { pull.drag(10f) }
        // The finger comes back up, but the notifications are open by now.
        assertTrue(pull.drag(-60f))
        assertFalse(state.isPulled)
        pull.release(0f)
        assertEquals(1, calls)
        repeat(3) { pull.drag(10f) }
        assertEquals(2, calls)
    }

    @Test
    fun `a finger that turns back in time opens the list instead`() {
        pull.drag(10f)
        pull.drag(-10f)
        assertTrue(state.isPulled)
        repeat(5) { pull.drag(-10f) }
        pull.drag(100f)
        assertEquals(0f, state.openness)
        assertEquals(0, calls)
    }

    @Test
    fun `a swipe that has scrolled the apps calls nothing`() {
        scroll(consumed = 20f, left = 0f)
        scroll(consumed = 0f, left = 40f)
        assertEquals(0, calls)
        runBlocking { pull.onPreFling(Velocity.Zero) }
        scroll(consumed = 0f, left = 40f)
        assertEquals(1, calls)
        // The apps stay where they are while the notifications are open.
        assertEquals(Offset(0f, -5f), pull.onPreScroll(Offset(0f, -5f), UserInput))
        runBlocking { assertEquals(FLING, pull.onPreFling(FLING)) }
        assertEquals(Offset.Zero, pull.onPreScroll(Offset(0f, -5f), UserInput))
    }

    @Test
    fun `apps that are being moved call nothing`() {
        state.moving = "app"
        assertFalse(pull.drag(100f))
        assertEquals(0, calls)
    }

    @Test
    fun `the bottom edge opens the list only from the start of the home screen`() {
        assertTrue(edge.isReady)
        state.menuOpen = true
        assertFalse(edge.isReady)
        state.menuOpen = false
        edge.follow(20f)
        edge.release(-900f)
        assertTrue(state.listOpen)
        assertFalse(edge.isReady)
    }

    @Test
    fun `the list stays out of sight until a finger from the bottom edge lets go`() {
        for (distance in 0..600 step 20) {
            assertTrue(edge.follow(distance.toFloat()))
            assertTrue(state.openness < 0.2f)
        }
        // It has paused for the recent apps.
        edge.cancel()
        assertFalse(state.isPulled)
        assertFalse(state.listOpen)
        assertEquals(0f, state.settling?.end)
    }

    @Test
    fun `a slow finger from the bottom edge has to go far enough`() {
        edge.follow(30f)
        edge.release(0f)
        assertFalse(state.listOpen)
        edge.follow(100f)
        edge.release(0f)
        assertTrue(state.listOpen)
    }

    @Test
    fun `a finger that turns back to the bottom edge opens nothing`() {
        edge.follow(100f)
        edge.follow(10f)
        edge.release(300f)
        assertFalse(state.listOpen)
    }

    private fun scroll(consumed: Float, left: Float) {
        pull.onPostScroll(Offset(0f, consumed), Offset(0f, left), UserInput)
    }

    private companion object {
        val FLING = Velocity(0f, 900f)
    }
}
