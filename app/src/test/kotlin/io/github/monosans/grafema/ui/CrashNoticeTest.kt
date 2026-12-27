package io.github.monosans.grafema.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.test.core.app.ActivityScenario
import io.github.monosans.grafema.data.Crashes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class CrashNoticeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application = RuntimeEnvironment.getApplication()
    private val crash = File(application.noBackupFilesDir, "crash.txt")

    private fun show() {
        crash.writeText("IllegalStateException: broken")
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent { CrashNotice(Crashes(application)) }
        }
        compose.waitUntilAtLeastOneExists(hasText("Write an email"), TIMEOUT)
        shadowOf(application).clearNextStartedActivities()
        shadowOf(application).checkActivities(true)
    }

    private fun installMail() {
        val mail = ComponentName("com.example.mail", "com.example.mail.Main")
        val packages = shadowOf(application.packageManager)
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = mail.packageName
                name = mail.className
            }
        )
        packages.addIntentFilterForActivity(
            mail,
            IntentFilter(Intent.ACTION_SENDTO).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("mailto")
            }
        )
    }

    @Test
    fun `the report waits until there is an app for mail`() {
        show()
        compose.onNodeWithText("Write an email").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Write an email").assertExists()
        assertTrue(crash.exists())

        installMail()
        compose.onNodeWithText("Write an email").performClick()
        compose.waitUntilDoesNotExist(hasText("Write an email"), TIMEOUT)
        val letter = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, letter.action)
        assertTrue("IllegalStateException%3A%20broken" in letter.dataString.orEmpty())
        compose.waitUntil(TIMEOUT) { !crash.exists() }
    }

    @Test
    fun `no is an answer too`() {
        show()
        compose.onNodeWithText("No").performClick()
        compose.waitUntilDoesNotExist(hasText("Write an email"), TIMEOUT)
        compose.waitUntil(TIMEOUT) { !crash.exists() }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
