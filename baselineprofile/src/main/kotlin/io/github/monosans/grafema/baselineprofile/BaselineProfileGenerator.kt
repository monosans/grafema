package io.github.monosans.grafema.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import org.junit.Rule
import org.junit.Test

class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(PACKAGE, includeInStartupProfile = true) { openHome() }

    @Test
    fun list() = rule.collect(PACKAGE) {
        openHome()
        val height = device.displayHeight
        val letters = device.displayWidth - 40
        device.swipe(letters, height * 2 / 5, letters, height * 3 / 5, 60)
        device.waitForIdle()
        val middle = device.displayWidth / 2
        device.swipe(middle, height * 3 / 5, middle, height / 5, 10)
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
        // From the home screen the same swipe opens the list.
        device.swipe(middle, height * 3 / 5, middle, height / 5, 10)
        device.waitForIdle()
    }

    /** The launcher icon leads to the settings, so the home screen has to be asked for. */
    private fun MacrobenchmarkScope.openHome() {
        pressHome()
        startActivityAndWait(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setClassName(PACKAGE, "$PACKAGE.ui.HomeActivity")
        )
        passIntroduction()
    }

    /** Only the introduction has buttons with text. The last one always leads on. */
    private fun MacrobenchmarkScope.passIntroduction() {
        val button =
            By
                .clickable(true)
                .hasChild(By.clazz("android.widget.Button"))
                .hasChild(By.clazz("android.widget.TextView"))
        while (true) {
            val next = device.findObjects(button).lastOrNull() ?: return
            try {
                next.click()
            } catch (_: StaleObjectException) {
                // The page was still changing. The button is looked for again.
            }
            device.waitForIdle()
        }
    }

    private companion object {
        const val PACKAGE = "io.github.monosans.grafema"
    }
}
