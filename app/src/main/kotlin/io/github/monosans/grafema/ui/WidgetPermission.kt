package io.github.monosans.grafema.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import io.github.monosans.grafema.data.Widgets

/**
 * Gets a number for a new widget and the user's permission for it to show its data here.
 *
 * Has to be made along with its [activity], which takes care of saving [id].
 *
 * @param onAllowed Called when the widget with this [id] can be shown.
 */
class WidgetPermission(
    activity: ComponentActivity,
    private val widgets: () -> Widgets,
    private val onAllowed: () -> Unit
) {
    /** The widget on its way to the home screen. */
    var id = AppWidgetManager.INVALID_APPWIDGET_ID
        private set
    private val question =
        activity.registerForActivityResult(StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) onAllowed() else cancel()
        }

    fun ask(info: AppWidgetProviderInfo) {
        cancel()
        id = widgets().host.allocateAppWidgetId()
        if (widgets().manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            onAllowed()
        } else {
            question.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            )
        }
    }

    /** Hands over the widget, so that nothing here can delete it any more. */
    fun release(): Int = id.also { id = AppWidgetManager.INVALID_APPWIDGET_ID }

    fun cancel() {
        val unused = release()
        if (unused != AppWidgetManager.INVALID_APPWIDGET_ID) {
            widgets().host.deleteAppWidgetId(unused)
        }
    }

    fun save(state: Bundle) = state.putInt(KEY, id)

    fun restore(state: Bundle?) {
        if (state != null) id = state.getInt(KEY, id)
    }

    private companion object {
        const val KEY = "widget"
    }
}
