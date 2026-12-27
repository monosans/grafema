package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NumberFieldTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private var value by mutableIntStateOf(70)
    private val chosen = mutableListOf<Int>()

    private val field get() = compose.onNodeWithContentDescription("Height")

    private fun show() {
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent {
                NumberField("Height", value, range = 40..100, unit = "%", onChoose = {
                    value = it
                    chosen += it
                })
            }
        }
    }

    @Test
    fun `a number in the range counts as it is typed`() {
        show()
        field.performClick()
        field.performTextReplacement("85")
        compose.runOnIdle { assertEquals(85, value) }
    }

    @Test
    fun `a touch alone chooses nothing`() {
        show()
        field.performClick()
        compose.runOnIdle { assertEquals(emptyList<Int>(), chosen) }
    }

    @Test
    fun `any other goes as far as it can in the end`() {
        show()
        field.performClick()
        field.performTextReplacement("5")
        compose.runOnIdle { assertEquals(70, value) }
        field.performImeAction()
        compose.runOnIdle { assertEquals(40, value) }
        field.assertTextEquals("40%")
    }

    @Test
    fun `only digits can be typed`() {
        show()
        field.performClick()
        field.performTextInput("-")
        compose.runOnIdle { assertEquals(70, value) }
        field.performImeAction()
        field.assertTextEquals("70%")
    }
}
