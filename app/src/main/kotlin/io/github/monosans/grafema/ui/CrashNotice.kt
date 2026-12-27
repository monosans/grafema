package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Crashes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks once after a crash whether to write to the developer. The user sends the letter. */
@Composable
fun CrashNotice(crashes: Crashes, modifier: Modifier = Modifier) {
    var crash by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(crashes) { crash = withContext(Dispatchers.IO) { crashes.read() } }
    // Outlives the notice, which is gone before the answer is written down.
    val scope = rememberCoroutineScope()
    val report = crash ?: return
    val context = LocalContext.current
    val settle = {
        crash = null
        scope.launch(Dispatchers.IO) { crashes.settle() }
        Unit
    }
    Surface(
        modifier.fillMaxWidth(),
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp)) {
            Text(
                stringResource(R.string.crash_notice),
                style = MaterialTheme.typography.bodyMedium
            )
            Row(Modifier.align(Alignment.End)) {
                TextButton(settle) { Text(stringResource(R.string.crash_ignore)) }
                TextButton({
                    context.writeEmail(EMAIL, report)
                    settle()
                }) { Text(stringResource(R.string.write_email)) }
            }
        }
    }
}
