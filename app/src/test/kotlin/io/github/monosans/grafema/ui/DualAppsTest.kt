package io.github.monosans.grafema.ui

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import io.github.monosans.grafema.launcherActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK, Config.NEWEST_SDK])
class DualAppsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val own = Process.myUserHandle()
    private val copies = UserHandle.getUserHandleForUid(COPIES_USER * UIDS_PER_USER)
    private val work = UserHandle.getUserHandleForUid(WORK_USER * UIDS_PER_USER)

    @Before
    fun addProfiles() {
        ShadowBuild.setManufacturer("Xiaomi")
        val users = shadowOf(context.getSystemService(UserManager::class.java))
        users.addProfile(own.hashCode(), COPIES_USER, "XSpace", 0)
        users.addProfile(own.hashCode(), WORK_USER, "Work", 0)
    }

    @Test
    fun `each copy opens as the chosen one`() {
        copy("Shop")
        for (user in listOf(own, copies)) {
            val info = launcherActivity("Shop", user)
            assertTrue(context.openCopy(info))
            val intent = shadowOf(context).nextStartedActivity
            assertEquals(Intent.ACTION_MAIN, intent.action)
            assertEquals(info.componentName, intent.component)
            assertTrue(intent.getBooleanExtra("android.intent.extra.xspace_userid_selected", false))
            assertEquals(
                user.hashCode(),
                intent.getIntExtra("android.intent.extra.xspace_cached_uid", -1)
            )
        }
    }

    @Test
    fun `an app without a copy opens as usual`() {
        assertFalse(context.openCopy(launcherActivity("Shop", own)))
    }

    @Test
    fun `an app in a work profile opens as usual`() {
        copy("Shop")
        assertFalse(context.openCopy(launcherActivity("Shop", work)))
    }

    @Test
    fun `other phones open their copies as usual`() {
        ShadowBuild.setManufacturer("Google")
        copy("Shop")
        assertFalse(context.openCopy(launcherActivity("Shop", copies)))
    }

    private fun copy(label: String) {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val app = launcherActivity(label, copies).componentName.packageName
        shadowOf(launcherApps).addEnabledPackage(copies, app)
    }

    private companion object {
        const val COPIES_USER = 999
        const val WORK_USER = 10
        const val UIDS_PER_USER = 100_000
    }
}
