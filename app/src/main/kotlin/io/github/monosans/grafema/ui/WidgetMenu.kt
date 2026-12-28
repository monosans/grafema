package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher

/** The menu of the widget the finger holds. */
@Composable
fun WidgetMenu(catalog: Catalog, launcher: Launcher, state: HomeState, finger: Finger) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val open = catalog.preferences.widgets.find { it.id == state.menuWidget }
    // It may go away along with its app.
    LaunchedEffect(open == null) { if (open == null) state.closeWidgetMenu() }
    FingerMenu(
        item = open?.takeIf { state.widgetMode == WidgetMode.MENU },
        keyOf = { it.id },
        titleOf = {
            launcher.widgets
                .infoOf(it.id)
                ?.loadLabel(context.packageManager)
                .orEmpty()
        },
        subtitleOf = { launcher.widgets.appBesidesNameOf(it.id) },
        finger = finger,
        onDismiss = state::closeWidgetMenu
    ) { widget ->
        val info = remember(widget.id) { launcher.widgets.infoOf(widget.id) }
        val isAside = widget.isAside
        val remove = if (isAside) R.string.remove else R.string.remove_from_home
        FingerMenuItem(remove, R.drawable.ic_close) {
            launcher.removeWidget(widget)
            state.closeWidgetMenu()
        }
        // The menu stays as it is while it goes away.
        val canMove =
            remember(widget.id) { stepsOf(widget, catalog.preferences, state).isNotEmpty() }
        if (canMove) {
            FingerMenuItem(R.string.move, R.drawable.ic_move) { state.widgetMode = WidgetMode.MOVE }
        }
        if (remember(widget.id) { launcher.widgets.sizesOf(widget.id) }?.isFixed == false) {
            FingerMenuItem(R.string.widget_size, R.drawable.ic_resize) {
                state.widgetMode = WidgetMode.RESIZE
            }
        }
        FingerMenuItem(
            if (isAside) R.string.to_home else R.string.to_widget_page,
            if (isAside) R.drawable.ic_home else R.drawable.ic_widgets
        ) {
            launcher.setAside(widget, !isAside)
            state.closeWidgetMenu()
            state.movedWidget = widget.id
        }
        if (info?.isReconfigurable == true && activity != null) {
            FingerMenuItem(R.string.configure, R.drawable.ic_settings) {
                context.tryOpen { launcher.widgets.configure(activity, widget.id, 0) }
                state.closeWidgetMenu()
            }
        }
    }
}

val AppWidgetProviderInfo.isReconfigurable: Boolean
    get() =
        configure != null &&
            widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
