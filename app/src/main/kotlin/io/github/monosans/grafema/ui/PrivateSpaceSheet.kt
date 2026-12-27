package io.github.monosans.grafema.ui

import android.content.Context
import android.os.UserManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.PrivateSpace
import io.github.monosans.grafema.data.appsIn

/** The private space if the user wants it here. */
val Catalog.shownPrivateSpace: PrivateSpace? get() = privateSpace.takeIf {
    preferences.privateSpace
}

/** The apps of the private space. It asks to unlock them right away, that's what it is opened for. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateSpaceSheet(
    space: PrivateSpace,
    catalog: Catalog,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { if (space.isLocked) context.setLocked(space, false) }
    val apps by produceState(emptyList<App>(), space, catalog.index) {
        value = catalog.index.sort(context.appsIn(space), App::name)
    }
    val sheet =
        rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismiss, modifier, sheet) {
        Text(
            stringResource(R.string.private_space),
            Modifier.padding(SIDE_PADDING, 0.dp, SIDE_PADDING, 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge
        )
        val list = rememberLazyListState()
        LazyColumn(
            Modifier
                .weight(1f, fill = false)
                .showsMore(list, MaterialTheme.colorScheme.onSurfaceVariant),
            list
        ) {
            items(apps, App::key) { app ->
                AppRow(
                    app = app,
                    icons = catalog.icons,
                    color = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        context.open(app)
                        onDismiss()
                    },
                    onLongClick = {
                        context.openInfo(app.installed as InstalledApp)
                        onDismiss()
                    }
                )
            }
        }
        // Next to the thumb, however many apps there are.
        Button(
            onClick = {
                context.setLocked(space, !space.isLocked)
                if (!space.isLocked) onDismiss()
            },
            modifier = Modifier.fillMaxWidth().padding(SIDE_PADDING, 8.dp, SIDE_PADDING, 16.dp)
        ) { Text(stringResource(if (space.isLocked) R.string.unlock else R.string.lock)) }
    }
}

/** The system asks for the PIN or the fingerprint before it unlocks anything. */
private fun Context.setLocked(space: PrivateSpace, locked: Boolean) = tryOpen {
    getSystemService(UserManager::class.java).requestQuietModeEnabled(locked, space.user)
}
