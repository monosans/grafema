package io.github.monosans.grafema.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK, Config.NEWEST_SDK])
class UpdatesTest {
    private val application = RuntimeEnvironment.getApplication()
    private val packageManager = shadowOf(application.packageManager)

    @Before
    fun installStores() {
        shadowOf(application).checkActivities(true)
        accept("market", "com.example.store")
        accept("https", "com.example.browser")
    }

    @Test
    fun `an app from a store is updated there`() {
        assertEquals("market://details?id=${application.packageName}", pageFor("com.example.store"))
        assertEquals(
            "https://www.rustore.ru/catalog/app/${application.packageName}",
            pageFor("ru.vk.store")
        )
    }

    @Test
    fun `an app from a file is updated from the releases`() {
        val releases = "https://github.com/monosans/grafema/releases/latest"
        assertEquals(releases, pageFor(null))
        assertEquals(releases, pageFor("com.example.files"))
    }

    private fun pageFor(installer: String?): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.setInstallSourceInfo(application.packageName, installer, installer)
        } else {
            application.packageManager.setInstallerPackageName(application.packageName, installer)
        }
        Robolectric.buildActivity(Activity::class.java).get().openUpdates()
        return shadowOf(application).nextStartedActivity.dataString
    }

    private fun accept(scheme: String, packageName: String) {
        val component = ComponentName(packageName, "$packageName.Main")
        packageManager.addOrUpdateActivity(
            ActivityInfo().apply {
                this.packageName = packageName
                name = component.className
            }
        )
        packageManager.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme(scheme)
            }
        )
    }
}
