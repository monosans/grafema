package io.github.monosans.grafema.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Launcher
import kotlinx.coroutines.launch

/** Saves the settings to a file and loads them back. */
@Composable
fun BackupSettings(launcher: Launcher, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var opened by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun report(done: Boolean, success: Int, failure: Int) =
        Toast.makeText(context, if (done) success else failure, Toast.LENGTH_LONG).show()
    val saver =
        rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
            if (uri != null) {
                scope.launch {
                    report(launcher.export(uri), R.string.export_done, R.string.export_failed)
                }
            }
        }
    val opener =
        rememberLauncherForActivityResult(OpenDocument()) { uri -> opened = uri }
    Page(stringResource(R.string.backup), onBack, modifier) {
        LinkRow(
            title = stringResource(R.string.export_settings),
            shapes = ListItemDefaults.segmentedShapes(0, 2),
            onClick = { context.tryOpen { saver.launch(BACKUP_NAME) } }
        )
        LinkRow(
            title = stringResource(R.string.import_settings),
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            // Not every file manager knows that a .json file is JSON.
            onClick = { context.tryOpen { opener.launch(arrayOf("*/*")) } }
        )
        Note(stringResource(R.string.backup_widgets))
    }
    opened?.let { uri ->
        AlertDialog(
            onDismissRequest = { opened = null },
            confirmButton = {
                TextButton({
                    opened = null
                    scope.launch {
                        report(launcher.import(uri), R.string.import_done, R.string.import_failed)
                    }
                }) { Text(stringResource(R.string.import_confirm)) }
            },
            dismissButton = {
                TextButton({ opened = null }) { Text(stringResource(R.string.cancel)) }
            },
            title = { Text(stringResource(R.string.import_settings)) },
            text = { Text(stringResource(R.string.import_warning)) }
        )
    }
}

private const val BACKUP_NAME = "grafema.json"
