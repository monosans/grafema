package io.github.monosans.grafema.data

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.DeadObjectException
import android.os.TransactionTooLargeException
import kotlinx.serialization.Serializable

/**
 * @property id The number the system knows the widget by.
 * @property height In dp, that of whole rows.
 * @property columns How many of the four it takes. Next to a narrow one there is space for others.
 * @property place Where it stands if it has such a row for itself, or null for where the clock does.
 * @property isAside Whether it is on the page beside the home screen.
 */
@Serializable
data class Widget(
    val id: Int,
    val height: Int,
    val columns: Int = WidgetSizes.COLUMNS,
    val place: Place? = null,
    val isAside: Boolean = false
) {
    val rows: Int get() = WidgetSizes.rowsFor(height.toFloat())
}

/** @param ids The new numbers by the old ones. Others may be taken by now. */
fun List<Widget>.renumbered(ids: Map<Int, Int>): List<Widget> = mapNotNull { widget ->
    ids[widget.id]?.let { widget.copy(id = it) } ?: widget.takeIf { it.id !in ids.values }
}

/** The widgets on the home screen. The system keeps them, the preferences keep their order. */
class Widgets(private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val host: AppWidgetHost = Host(context)

    /** Null if the app of the widget is gone or the widget comes from another device. */
    fun infoOf(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** What the app of the widget is called. */
    fun appOf(info: AppWidgetProviderInfo): String {
        val packageName = info.provider.packageName
        return try {
            context
                .getSystemService(LauncherApps::class.java)
                .getApplicationInfo(packageName, 0, info.profile)
                .loadLabel(context.packageManager)
                .toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    /** Null if the widget is called the same or its app is gone. */
    fun appBesidesNameOf(id: Int): String? = infoOf(id)?.let { info ->
        appOf(info).takeUnless { it.equals(info.loadLabel(context.packageManager), true) }
    }

    /** Null if there is nothing to show. */
    fun createView(context: Context, id: Int): WidgetView? = infoOf(id)?.let { info ->
        receive { host.createView(context, id, info) as WidgetView }
    }

    /** How many home screens show them. For a moment one can replace another. */
    private var listeners = 0

    /** Starts to show the news of the widgets, those since the last time included. */
    fun startListening() {
        listeners++
        receive(host::startListening)
    }

    fun stopListening() {
        if (--listeners == 0) host.stopListening()
    }

    /** The pictures of a widget may be too large to receive at once. It shows the next ones then. */
    private fun <T> receive(call: () -> T): T? = try {
        call()
    } catch (e: RuntimeException) {
        if (e.cause !is TransactionTooLargeException && e.cause !is DeadObjectException) throw e
        null
    }

    /** The widgets that can be added, those of the work profile included. */
    fun available(): List<AppWidgetProviderInfo> = context
        .getSystemService(LauncherApps::class.java)
        .openProfiles
        .flatMap(manager::getInstalledProvidersForProfile)
        .filter {
            it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
        }

    /** The system goes on updating the widgets nobody shows until they are deleted. */
    fun deleteAllBut(widgets: List<Widget>) {
        for (id in host.appWidgetIds.toSet() - widgets.map(Widget::id).toSet()) {
            host.deleteAppWidgetId(id)
        }
    }

    /** Opens the settings of a widget. [activity] gets the result under this [request]. */
    fun configure(activity: Activity, id: Int, request: Int) {
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, request, startOptions())
    }

    /** Android 14 and later open nothing without them. */
    private fun startOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
            } else {
                @Suppress("DEPRECATION")
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
        return ActivityOptions
            .makeBasic()
            .setPendingIntentBackgroundActivityStartMode(mode)
            .toBundle()
    }

    /** Null as with [infoOf]. */
    fun sizesOf(id: Int): WidgetSizes? = infoOf(id)?.let { WidgetSizes.of(it, context) }

    private class Host(context: Context) : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(
            context: Context,
            appWidgetId: Int,
            appWidget: AppWidgetProviderInfo?
        ): AppWidgetHostView = WidgetView(context)
    }

    companion object {
        const val HOST_ID = 1
    }
}
