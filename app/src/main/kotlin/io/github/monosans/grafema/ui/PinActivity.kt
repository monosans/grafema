package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.pm.LauncherApps.PinItemRequest
import android.os.Bundle
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.PinnedShortcut
import io.github.monosans.grafema.data.Placement

/** Asks where to put what another app wants on the home screen: a web page, a chat, a widget. */
class PinActivity : ComponentActivity() {
    private val launcher by lazy { (application as GrafemaApplication).launcher }
    private val permission = WidgetPermission(this, { launcher.widgets }, ::acceptWidget)
    private var request: PinItemRequest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permission.restore(savedInstanceState)
        val content =
            try {
                request = launcherApps.getPinItemRequest(intent)?.takeIf(PinItemRequest::isValid)
                request?.let(::contentFor)
            } catch (_: RuntimeException) {
                // Any app can send a request, and it doesn't have to be a real one.
                null
            }
        if (content == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            val catalog = launcher.catalog.collectAsStateWithLifecycle().value ?: return@setContent
            GrafemaTheme(catalog.preferences) { PinSheet(::finish) { content(catalog) } }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        permission.save(outState)
    }

    private fun contentFor(request: PinItemRequest): (@Composable ColumnScope.(Catalog) -> Unit)? {
        request.shortcutInfo?.let { info ->
            val serial =
                getSystemService(UserManager::class.java).getSerialNumberForUser(info.userHandle)
            val shortcut = PinnedShortcut(info, serial)

            fun accept(placement: Placement) {
                if (request.isValid && request.accept()) {
                    launcher.setPlacement(shortcut.key, placement)
                }
                launcher.onShortcutsChanged()
                finish()
            }
            return { ShortcutContent(shortcut, it, ::accept) }
        }
        val info = request.getAppWidgetProviderInfo(this) ?: return null
        return { WidgetContent(info) { if (request.isValid) permission.ask(info) } }
    }

    private fun acceptWidget() {
        val extra = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, permission.id) }
        if (request?.run { isValid && accept(extra) } == true) {
            launcher.addWidget(permission.release())
        } else {
            permission.cancel()
        }
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    ModalBottomSheet(onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                .verticalScroll(scroll)
                .padding(SIDE_PADDING, 0.dp, SIDE_PADDING, 24.dp),
            Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
private fun ColumnScope.ShortcutContent(
    shortcut: PinnedShortcut,
    catalog: Catalog,
    onAccept: (Placement) -> Unit
) {
    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(App(shortcut, shortcut.label), catalog.icons)
        Spacer(Modifier.width(16.dp))
        Text(shortcut.label, style = MaterialTheme.typography.titleLarge)
    }
    Button({ onAccept(Placement.BOTH) }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.add_to_both))
    }
    OutlinedButton({ onAccept(Placement.HOME) }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.add_only_to_home))
    }
    OutlinedButton({ onAccept(Placement.LIST) }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.add_to_list))
    }
}

@Composable
private fun WidgetContent(info: AppWidgetProviderInfo, onAccept: () -> Unit) {
    WidgetPreview(info, Modifier.padding(bottom = 16.dp))
    Button(onAccept, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_to_home)) }
}
