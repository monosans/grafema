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
        assertTrue(pull.isReady)
        state.menuOpen = true
        assertFalse(pull.isReady)
        state.menuOpen = false
        pull.drag(-100f)
        pull.release(-900f)
        assertTrue(state.listOpen)
        assertFalse(pull.isReady)
    }

    @Test
    fun `a list that is let go of returns`() {
        pull.drag(-150f)
        pull.cancel()
        assertFalse(state.isPulled)
        assertFalse(state.listOpen)
        assertEquals(0f, state.settling?.end)
    }

    private fun scroll(consumed: Float, left: Float) {
        pull.onPostScroll(Offset(0f, consumed), Offset(0f, left), UserInput)
    }

    private companion object {
        val FLING = Velocity(0f, 900f)
    }
}
