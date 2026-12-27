package io.github.monosans.grafema.gestures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentAppsTest {
    private var now = 0L
    private val recent = RecentApps { now }

    @Test
    fun `it goes through the apps and back in the order they had`() {
        listOf("a", "b", "c").forEach(recent::onFront)
        for ((app, back) in listOf("b" to false, "a" to false, "b" to true, "c" to true)) {
            assertEquals(app, recent.switch(back))
            recent.onFront(app)
        }
        assertNull(recent.switch(back = true))
    }

    @Test
    fun `an app that stays in front becomes the latest`() {
        listOf("a", "b", "c").forEach(recent::onFront)
        assertEquals("b", recent.switch(back = false))
        recent.onFront("b")
        now += RecentApps.SETTLED
        assertEquals("c", recent.switch(back = false))
        recent.onFront("c")
        now += RecentApps.SETTLED
        assertEquals("b", recent.switch(back = false))
    }

    @Test
    fun `from the home screen it goes to the latest app`() {
        listOf("a", "b").forEach(recent::onFront)
        recent.onHome()
        assertNull(recent.switch(back = true))
        assertEquals("b", recent.switch(back = false))
    }

    @Test
    fun `there is nothing beyond the oldest app`() {
        assertNull(recent.switch(back = false))
        recent.onFront("a")
        assertNull(recent.switch(back = false))
    }

    @Test
    fun `an app that is gone is passed over`() {
        listOf("a", "b", "c").forEach(recent::onFront)
        assertEquals("b", recent.switch(back = false))
        recent.forget("b")
        assertEquals("a", recent.switch(back = false))
    }
}
