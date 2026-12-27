package io.github.monosans.grafema.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.HomePlace.CENTER
import io.github.monosans.grafema.data.HomePlace.END
import io.github.monosans.grafema.data.HomePlace.START
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.Widget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    private val widgets = Preferences(widgets = listOf(Widget(1, 120)))
    private val left = setOf(RailSide.START)

    private fun phone(preferences: Preferences) =
        homeLayout(preferences, DpSize(411.dp, 914.dp), isTablet = false)

    private fun phoneOnItsSide(preferences: Preferences) =
        homeLayout(preferences, DpSize(914.dp, 411.dp), isTablet = false)

    private fun tablet(preferences: Preferences) =
        homeLayout(preferences, DpSize(800.dp, 1280.dp), isTablet = true)

    private fun wideTablet(preferences: Preferences) =
        homeLayout(preferences, DpSize(1280.dp, 800.dp), isTablet = true)

    @Test
    fun `a tablet keeps everything away from the letters until the user moves it`() {
        assertEquals(HomeLayout(START, START, false), tablet(Preferences()))
        assertEquals(HomeLayout(END, END, false), tablet(Preferences(rails = left)))
        assertEquals(HomeLayout(START, START, false), phone(Preferences(rails = left)))
        val chosen = Preferences(rails = left, topPlace = CENTER, place = START)
        assertEquals(HomeLayout(CENTER, START, false), tablet(chosen))
    }

    @Test
    fun `widgets and apps on a wide tablet share the width unless they have the same place`() {
        assertEquals(HomeLayout(START, END, true), wideTablet(widgets))
        assertEquals(HomeLayout(END, START, true), wideTablet(widgets.copy(topPlace = END)))
        assertTrue(wideTablet(widgets.copy(topPlace = END)).appsComeFirst)
        val together = widgets.copy(topPlace = START, place = START)
        assertEquals(HomeLayout(START, START, false), wideTablet(together))
        // A clock is small enough for the apps to have the whole width.
        val clock = Preferences(topPlace = START, place = END)
        assertEquals(HomeLayout(START, END, false), wideTablet(clock))
    }

    @Test
    fun `a phone on its side has no height for one above the other`() {
        assertEquals(HomeLayout(START, START, true), phoneOnItsSide(Preferences()))
        assertEquals(HomeLayout(START, END, true), phoneOnItsSide(widgets))
        assertTrue(phoneOnItsSide(Preferences(topPlace = END)).appsComeFirst)
    }
}
