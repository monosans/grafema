package io.github.monosans.grafema.data

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.monosans.grafema.GrafemaApplication
import kotlinx.coroutines.runBlocking

/** Android calls it once it has brought the widgets back on a new phone, along with the settings. */
class WidgetsRestored : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppWidgetManager.ACTION_APPWIDGET_HOST_RESTORED) return
        if (intent.getIntExtra(AppWidgetManager.EXTRA_HOST_ID, 0) != Widgets.HOST_ID) return
        val old = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS) ?: return
        val new = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: return
        val launcher = (context.applicationContext as GrafemaApplication).launcher
        // A short write. The home screen must not show before it is done.
        runBlocking { launcher.renumberWidgets(old.zip(new).toMap()) }
    }
}
