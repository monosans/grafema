package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Widget
import kotlin.math.roundToInt

/** The menu of the widget the finger holds. */
@Composable
fun WidgetMenu(catalog: Catalog, launcher: Launcher, state: HomeState, finger: Finger) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val open = catalog.preferences.widgets.find { it.id == state.menuWidget }
    FingerMenu(
        item = open?.takeUnless { state.isResizing },
        keyOf = Widget::id,
        titleOf = { launcher.widgets.infoOf(it.id)?.loadLabel(context.packageManager).orEmpty() },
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
        if (remember(widget.id) { launcher.widgets.sizesOf(widget.id) }?.isFixed == false) {
            FingerMenuItem(R.string.size_and_position, R.drawable.ic_resize) {
                state.isResizing = true
            }
        }
        val (neighbors, places) = placesOf(widget, catalog, state)
        val position = neighbors.indexOf(widget)
        val isLow = catalog.preferences.widgetsLow
        for (step in listOf(-1, 1)) {
            val other = neighbors.getOrNull(position + step)
            if (other == null) {
                // From the clock to the apps and back they all go together.
                if (!isAside && isLow == step < 0 && state.hasSpareHeight) {
                    MoveItem(if (isLow) R.string.move_up else R.string.move_down) {
                        launcher.setWidgetsLow(!isLow)
                        state.closeWidgetMenu()
                    }
                }
                continue
            }
            MoveItem(directionOf(position, step, places)) {
                launcher.swapWidgets(widget, other)
                state.closeWidgetMenu()
                state.movedWidget = widget.id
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

@Composable
private fun MoveItem(@StringRes direction: Int, onClick: () -> Unit) {
    val turn =
        when (direction) {
            R.string.move_left -> -90f
            R.string.move_right -> 90f
            R.string.move_down -> 180f
            else -> 0f
        }
    FingerMenuItem(
        text = stringResource(direction),
        icon = { Icon(painterResource(R.drawable.ic_up), null, Modifier.rotate(turn)) },
        onClick = onClick
    )
}

/** The widgets around [widget], itself included, and how they stand. */
fun placesOf(widget: Widget, catalog: Catalog, state: HomeState): Pair<List<Widget>, WidgetPlaces> =
    if (widget.isAside) {
        catalog.preferences.asideWidgets to state.asideWidgets.places
    } else {
        catalog.preferences.homeWidgets to state.homeWidgets.places
    }

/** Where the widget at [position] goes a [step] on: the next one may stand to the side. */
@Composable
@StringRes
private fun directionOf(position: Int, step: Int, places: WidgetPlaces): Int {
    val both = listOf(position, position + step)
    val isAside =
        places.none { it.flatten().containsAll(both) } ||
            places.flatten().any { it.containsAll(both) }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return when {
        !isAside -> if (step < 0) R.string.move_up else R.string.move_down
        step < 0 == isLtr -> R.string.move_left
        else -> R.string.move_right
    }
}

private val AppWidgetProviderInfo.isReconfigurable: Boolean
    get() =
        configure != null &&
            widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
