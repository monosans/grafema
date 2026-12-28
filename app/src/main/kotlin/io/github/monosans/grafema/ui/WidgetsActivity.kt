package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.WidgetFrame
import io.github.monosans.grafema.data.WidgetSizes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The widgets of one app. */
private class WidgetGroup(val name: String, val widgets: List<AppWidgetProviderInfo>)

/** Adds a widget: which one, whether it may show its data here, and its own settings. */
class WidgetsActivity : ComponentActivity() {
    private val launcher by lazy { (application as GrafemaApplication).launcher }

    private val permission = WidgetPermission(this, { launcher.widgets }, ::configure)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permission.restore(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val catalog = launcher.catalog.collectAsStateWithLifecycle().value ?: return@setContent
            val groups by produceState<List<WidgetGroup>?>(null) {
                value =
                    withContext(Dispatchers.IO) {
                        launcher.widgets
                            .available()
                            .groupBy { it.provider.packageName to it.profile }
                            .map { (app, widgets) ->
                                WidgetGroup(nameOf(app.first, app.second), widgets)
                            }
                            .let { catalog.index.sort(it, WidgetGroup::name) }
                    }
            }
            GrafemaTheme(catalog.preferences) {
                WidgetsScreen(groups.orEmpty(), onAdd = ::add, onBack = ::finish)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        permission.save(outState)
    }

    private fun add(info: AppWidgetProviderInfo) {
        // A second tap may come while the screen closes.
        if (!isFinishing) permission.ask(info)
    }

    private fun configure() {
        val info = launcher.widgets.infoOf(permission.id) ?: return permission.cancel()
        if (info.configure == null || info.canSkipConfiguration) return finishAdding()
        tryOpen { launcher.widgets.configure(this, permission.id, CONFIGURE) }
    }

    // Only the widget host can start the settings of a widget, and it takes a request code.
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != CONFIGURE) return
        if (resultCode == RESULT_OK) finishAdding() else permission.cancel()
    }

    private fun finishAdding() {
        launcher.addWidget(permission.release(), intent.getBooleanExtra(IS_ASIDE, false))
        finish()
    }

    private fun nameOf(packageName: String, profile: UserHandle): String = try {
        launcherApps
            .getApplicationInfo(packageName, 0, profile)
            .loadLabel(packageManager)
            .toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    companion object {
        private const val CONFIGURE = 1
        private const val IS_ASIDE = "aside"

        /** @param isAside Whether the widget is for the page beside the home screen. */
        fun intent(context: Context, isAside: Boolean): Intent =
            Intent(context, WidgetsActivity::class.java).putExtra(IS_ASIDE, isAside)

        /** Whether that can wait until the user asks for it in the menu of the widget. */
        private val AppWidgetProviderInfo.canSkipConfiguration: Boolean
            get() =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    isReconfigurable &&
                    widgetFeatures and
                    AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
    }
}

@Composable
private fun WidgetsScreen(
    groups: List<WidgetGroup>,
    onAdd: (AppWidgetProviderInfo) -> Unit,
    onBack: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyPage(stringResource(R.string.add_widget), onBack) {
        for (group in groups) {
            val first = group.widgets.first()
            val key = first.run { "${provider.packageName}#$profile" }
            val isOpen = key == open
            val rows = if (isOpen) group.widgets.size + 1 else 1
            item(key) {
                SegmentedListItem(
                    onClick = { open = if (isOpen) null else key },
                    shapes = ListItemDefaults.segmentedShapes(0, rows),
                    leadingContent = { WidgetIcon(first) },
                    trailingContent = { Text("${group.widgets.size}") },
                    colors = itemColors()
                ) { Text(group.name) }
            }
            if (isOpen) {
                items(group.widgets, { "$key/${it.provider.className}" }) { info ->
                    SegmentedListItem(
                        onClick = { onAdd(info) },
                        shapes =
                            ListItemDefaults
                                .segmentedShapes(group.widgets.indexOf(info) + 1, rows),
                        colors = itemColors()
                    ) { WidgetPreview(info) }
                }
            }
        }
    }
}

@Composable
fun WidgetPreview(info: AppWidgetProviderInfo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        val sizes = remember(info) { WidgetSizes.of(info, context) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Text(
                info.loadLabel(context.packageManager),
                Modifier.weight(1f).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                cellsText(sizes.columns.initial, sizes.rows.initial),
                Modifier.alignByBaseline(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) {
            LayoutPreview(info, sizes)
        } else {
            val image by produceState<ImageBitmap?>(null, info) {
                value = withContext(Dispatchers.IO) { context.previewOf(info) }
            }
            image?.let { Image(it, null, Modifier.heightIn(max = PREVIEW_HEIGHT)) }
        }
    }
}

/** The widget itself with made-up data, as wide and as high as on the home screen or smaller. */
@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun LayoutPreview(info: AppWidgetProviderInfo, sizes: WidgetSizes) {
    val height = WidgetSizes.heightOf(sizes.rows.initial).dp
    val share = sizes.columns.initial / WidgetSizes.COLUMNS.toFloat()
    val pixels = with(LocalDensity.current) { height.roundToPx() }
    AndroidView(
        factory = { context ->
            val view = object : AppWidgetHostView(context) {
                // A touch chooses the widget instead of using it.
                override fun dispatchTouchEvent(event: android.view.MotionEvent) = false
            }.apply {
                val preview = info.clone().apply { initialLayout = previewLayout }
                setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, preview)
                updateAppWidget(null)
            }
            WidgetFrame(context).apply {
                least = pixels
                addView(view)
            }
        },
        modifier = Modifier.fillMaxWidth(share).height(minOf(height, PREVIEW_HEIGHT))
    )
}

@Composable
private fun WidgetIcon(info: AppWidgetProviderInfo) {
    val context = LocalContext.current
    val density = LocalResources.current.displayMetrics.densityDpi
    val icon by produceState<ImageBitmap?>(null, info) {
        value =
            withContext(Dispatchers.IO) {
                info.loadIcon(context, density)?.run {
                    toBitmap(WIDGET_ICON_PIXELS, WIDGET_ICON_PIXELS).asImageBitmap()
                }
            }
    }
    Column(Modifier.padding(vertical = 4.dp).size(40.dp)) {
        icon?.let { Image(it, null, Modifier.size(40.dp)) }
    }
}

private fun Context.previewOf(info: AppWidgetProviderInfo): ImageBitmap? {
    val density = resources.displayMetrics.densityDpi
    val preview = info.loadPreviewImage(this, density) ?: info.loadIcon(this, density)
    // A plain color, for one, has no size of its own.
    return preview
        ?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
        ?.toBitmap()
        ?.asImageBitmap()
}

private val PREVIEW_HEIGHT = 160.dp
private const val WIDGET_ICON_PIXELS = 192
