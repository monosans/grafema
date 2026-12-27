package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Widget
import kotlin.math.roundToInt

/** The menu of the widget the finger holds. */
@Composable
fun WidgetMenu(catalog: Catalog, launcher: Launcher, state: HomeState, finger: Finger) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val widgets = catalog.preferences.widgets
    val open = widgets.find { it.id == state.menuWidget }
    FingerMenu(
        item = open?.takeUnless { state.isResizing },
        keyOf = Widget::id,
        titleOf = { launcher.widgets.infoOf(it.id)?.loadLabel(context.packageManager).orEmpty() },
        finger = finger,
        onDismiss = state::closeWidgetMenu
    ) { widget ->
        val info = remember(widget.id) { launcher.widgets.infoOf(widget.id) }
        FingerMenuItem(stringResource(R.string.remove_from_home)) {
            launcher.removeWidget(widget)
            state.closeWidgetMenu()
        }
        if (heightsOf(widget, launcher, state) != null) {
            FingerMenuItem(stringResource(R.string.height)) { state.isResizing = true }
        }
        val position = widgets.indexOf(widget)
        for (step in listOf(-1, 1)) {
            val other = widgets.getOrNull(position + step) ?: continue
            FingerMenuItem(stringResource(directionOf(position, step, state.widgetPages))) {
                launcher.swapWidgets(widget, other)
                state.closeWidgetMenu()
                state.movedWidget = widget.id
            }
        }
        if (info?.isReconfigurable == true && activity != null) {
            FingerMenuItem(stringResource(R.string.configure)) {
                context.tryOpen { launcher.widgets.configure(activity, widget.id, 0) }
                state.closeWidgetMenu()
            }
        }
    }
    if (open != null && state.isResizing) HeightSheet(open, launcher, state)
}

/** What the height of the [widget] can be, or null if there is nothing to choose from. */
@Composable
private fun heightsOf(widget: Widget, launcher: Launcher, state: HomeState): IntRange? {
    val range = remember(widget.id) { launcher.widgets.heightsOf(widget.id) }?.range ?: return null
    // Whatever is above that would change nothing.
    val most = minOf(range.last, state.widgetRoom.value.toInt())
    return (range.first..most).takeIf { most > range.first }
}

/** At the bottom, since the widget has to stay in sight while it grows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeightSheet(widget: Widget, launcher: Launcher, state: HomeState) {
    val range = heightsOf(widget, launcher, state) ?: return
    // The status bar stays over the wallpaper.
    val darkIcons = rememberWallpaperContentColor() == Color.Black
    ModalBottomSheet(
        state::closeWidgetMenu,
        scrimColor = Color.Transparent,
        properties =
            ModalBottomSheetProperties(
                isAppearanceLightStatusBars = darkIcons,
                isAppearanceLightNavigationBars =
                    MaterialTheme.colorScheme.surface.luminance() > 0.5f
            )
    ) {
        Height(
            height = state.widgetHeight ?: widget.height,
            range = range,
            onChange = { state.widgetHeight = it },
            onChoose = { state.widgetHeight?.let { launcher.resizeWidget(widget, it) } }
        )
    }
}

/** Where the widget at [position] goes a [step] on: the next one may be on a page to the side. */
@Composable
@StringRes
private fun directionOf(position: Int, step: Int, pages: List<List<Int>>): Int {
    val isAside = pages.none { position in it && position + step in it }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return when {
        !isAside -> if (step < 0) R.string.move_up else R.string.move_down
        step < 0 == isLtr -> R.string.move_left
        else -> R.string.move_right
    }
}

@Composable
private fun ColumnScope.Height(
    height: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    onChoose: () -> Unit
) {
    val slider =
        remember(range) {
            SliderState(
                height.coerceIn(range).toFloat(),
                trackRange = range.first.toFloat()..range.last.toFloat()
            )
        }
    val title = stringResource(R.string.height)
    Text(
        title,
        Modifier.padding(horizontal = SIDE_PADDING),
        style = MaterialTheme.typography.titleLarge
    )
    Slider(
        state = slider,
        onValueChange = {
            slider.value = it
            onChange(it.roundToInt())
        },
        modifier =
            Modifier
                // At its ends it is close to the edges, where a finger would go back.
                .systemGestureExclusion()
                .padding(SIDE_PADDING, 8.dp, SIDE_PADDING, 16.dp)
                .semantics { contentDescription = title },
        onValueChangeFinished = onChoose
    )
}

private val AppWidgetProviderInfo.isReconfigurable: Boolean
    get() =
        configure != null &&
            widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
