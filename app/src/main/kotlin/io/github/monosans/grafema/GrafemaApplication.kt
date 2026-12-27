package io.github.monosans.grafema

import android.app.Application
import android.content.res.Configuration
import io.github.monosans.grafema.data.Crashes
import io.github.monosans.grafema.data.Launcher

class GrafemaApplication : Application() {
    val launcher by lazy { Launcher(this) }

    override fun onCreate() {
        super.onCreate()
        Crashes(this).watch()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        launcher.onConfigurationChanged()
    }
}
