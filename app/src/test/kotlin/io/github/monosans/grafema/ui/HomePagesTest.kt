package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeWithVelocity
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomePagesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val pages = HomePages().apply { hasAside = true }

    private fun show() {
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent {
                HomePager(
                    pages = pages,
                    enabled = pages.areTwo,
                    home = { Box(Modifier.fillMaxSize()) { BasicText("Home") } },
                    aside = { Box(Modifier.fillMaxSize()) { BasicText("Widgets") } },
                    modifier = Modifier.testTag("pages")
                )
            }
        }
    }

    private fun assertShows(shown: String, hidden: String) {
        compose.onNodeWithText(shown).assertIsDisplayed()
        compose.onNodeWithText(hidden).assertIsNotDisplayed()
    }

    @Test
    fun `a swipe either way leads to the widgets and one more back`() {
        show()
        val screen = compose.onNodeWithTag("pages")
        assertShows("Home", "Widgets")
        repeat(2) {
            screen.performTouchInput { swipeLeft() }
            assertShows("Widgets", "Home")
            screen.performTouchInput { swipeLeft() }
            assertShows("Home", "Widgets")
        }
        screen.performTouchInput { swipeRight() }
        assertShows("Widgets", "Home")
        screen.performTouchInput { swipeRight() }
        assertShows("Home", "Widgets")
    }

    @Test
    fun `a short and slow swipe leaves the page where it was`() {
        show()
        compose.onNodeWithTag("pages").performTouchInput {
            swipeWithVelocity(center, center.copy(x = width * 0.8f), 0f, 1000)
        }
        assertShows("Home", "Widgets")
    }

    @Test
    fun `a jump puts an end to a turn of the page`() {
        show()
        assertShows("Home", "Widgets")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("pages").performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(50)
        assertTrue(pages.scroll.isScrollInProgress)
        compose.runOnUiThread { pages.jumpTo(0) }
        compose.mainClock.autoAdvance = true
        assertShows("Home", "Widgets")
    }

    @Test
    fun `a turn to the page in sight shows no other`() {
        pages.hasAside = false
        // Anything that moves would need the clock of a screen.
        runBlocking { pages.turnTo(0) }
        assertFalse(pages.areTwo)
    }

    @Test
    fun `the page of widgets is there as long as the user looks at it`() {
        assertTrue(pages.areTwo)
        pages.jumpTo(1)
        pages.hasAside = false
        assertTrue(pages.areTwo)
        pages.jumpTo(0)
        assertFalse(pages.areTwo)
    }

    @Test
    fun `the way is never longer than one page`() {
        assertEquals(0f, pages.distanceOf(0))
        assertEquals(-1f, pages.distanceOf(1))
        pages.jumpTo(5)
        assertEquals(0f, pages.distanceOf(1))
        assertEquals(-1f, pages.distanceOf(0))
    }
}
