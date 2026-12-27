package io.github.monosans.grafema.gestures

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.pm.PackageManager
import android.provider.Settings
import io.github.monosans.grafema.GrafemaApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SystemSettingsTest {
    private val app = RuntimeEnvironment.getApplication() as GrafemaApplication

    private fun buttons() = Settings.Global.getString(app.contentResolver, "force_fsg_nav_bar") to
        Settings.Secure.getString(app.contentResolver, "navigation_mode")

    @Test
    fun `only the build for GitHub declares what RuStore rejects`() {
        val info = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS
        )
        assertEquals(CAN_OWN_SETTINGS, WRITE_SECURE_SETTINGS in info.requestedPermissions.orEmpty())
    }

    @Test
    fun `with the right of its own Grafema needs no Shizuku`() {
        shadowOf(app).grantPermissions(WRITE_SECURE_SETTINGS)
        assertTrue(app.canWriteSettings)
        assertNull(app.switchButtons(hidden = true))
        assertEquals("1" to "2", buttons())
        assertNull(app.switchButtons(hidden = false))
        assertEquals("0" to "0", buttons())
    }

    @Test
    fun `the gestures come back next to the services of other apps`() {
        shadowOf(app).grantPermissions(WRITE_SECURE_SETTINGS)
        val setting = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val other = "com.example/com.example.Reader"
        Settings.Secure.putString(app.contentResolver, setting, other)
        assertFalse(app.areGesturesOn)
        assertTrue(runBlocking { app.resumeGestures() })
        assertTrue(app.areGesturesOn)
        assertTrue(Settings.Secure.getString(app.contentResolver, setting).startsWith("$other:"))
    }

    @Test
    fun `without any right nothing changes`() {
        assertFalse(app.canWriteSettings)
        assertNotNull(app.switchButtons(hidden = true))
        assertEquals(null to null, buttons())
    }
}
