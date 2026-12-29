package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.R

/**
 * The sections of the settings, few enough to see all at once.
 *
 * @param news What has come with an update, if this is the first time here since.
 */
@Composable
fun SettingsScreen(
    news: List<Release>,
    onNewsClose: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val home = rememberHomeRole()
    val hasGestures = areGesturesOn()
    val version =
        remember(context) {
            if (context.isLikelyOutdated) R.string.version_old else R.string.version
        }
    val sections =
        listOfNotNull(
            Section(
                R.drawable.ic_home,
                stringResource(R.string.home_screen),
                stringResource(R.string.tip_empty_text)
            ) { onOpen(SettingsPage.HOME) },
            Section(
                R.drawable.ic_list,
                stringResource(R.string.app_list),
                stringResource(R.string.app_list_summary)
            ) { onOpen(SettingsPage.LIST) },
            Section(
                R.drawable.ic_letters,
                stringResource(R.string.letters),
                stringResource(R.string.letters_summary)
            ) { onOpen(SettingsPage.LETTERS) },
            Section(
                R.drawable.ic_look,
                stringResource(R.string.look),
                stringResource(R.string.look_summary)
            ) { onOpen(SettingsPage.LOOK) },
            Section(
                R.drawable.ic_icons,
                stringResource(R.string.icons),
                stringResource(R.string.icons_page_summary)
            ) { onOpen(SettingsPage.ICONS) },
            Section(R.drawable.ic_language, stringResource(R.string.app_language)) {
                context.openLanguages()
            }.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU },
            Section(
                R.drawable.ic_save,
                stringResource(R.string.backup),
                stringResource(R.string.backup_summary)
            ) { onOpen(SettingsPage.BACKUP) },
            Section(
                R.drawable.ic_info,
                stringResource(R.string.about),
                stringResource(version, BuildConfig.VERSION_NAME)
            ) { onOpen(SettingsPage.ABOUT) }
        )
    Page(stringResource(R.string.settings), onBack, modifier) {
        AnimatedVisibility(news.isNotEmpty()) {
            // On its way out it still shows what was in it.
            val shown = remember { news }
            NewsCard(shown, onNewsClose, Modifier.padding(bottom = 16.dp))
        }
        Offers(home, hasGestures) { onOpen(SettingsPage.GESTURES) }
        sections.forEachIndexed { index, section ->
            LinkRow(
                title = section.title,
                summary = section.summary,
                shapes = ListItemDefaults.segmentedShapes(index, sections.size),
                icon = { Icon(painterResource(section.icon), contentDescription = null) },
                onClick = section.open
            )
        }
        if (hasGestures) {
            LinkRow(
                title = stringResource(R.string.gestures_service),
                summary = stringResource(R.string.gestures_summary),
                modifier = Modifier.padding(top = 16.dp),
                onClick = { onOpen(SettingsPage.GESTURES) }
            )
        }
        if (home.isHeld && delaysHome && !hasButtons()) {
            LinkRow(
                title = stringResource(R.string.late_home),
                summary = stringResource(R.string.late_home_text),
                modifier = Modifier.padding(top = 16.dp),
                onClick = context::openNavigationSettings
            )
        }
        if (home.isHeld) {
            LinkRow(
                title = stringResource(R.string.change_home),
                summary = stringResource(R.string.change_home_summary),
                modifier = Modifier.padding(top = 16.dp),
                onClick = { context.tryStart(Intent(Settings.ACTION_HOME_SETTINGS)) }
            )
        }
    }
}

private class Section(
    @param:DrawableRes val icon: Int,
    val title: String,
    val summary: String? = null,
    val open: () -> Unit
)

private fun Context.openLanguages() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val uri = Uri.fromParts("package", packageName, null)
    tryStart(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, uri))
}

/** Offers to become the home screen until it is one, and gestures until they are on. */
@Composable
private fun ColumnScope.Offers(home: HomeRole, hasGestures: Boolean, onOpenGestures: () -> Unit) {
    if (!home.isHeld) {
        SegmentedListItem(
            onClick = home::request,
            shapes = ListItemDefaults.segmentedShapes(0, 1),
            modifier = Modifier.padding(bottom = 16.dp),
            supportingContent = { Text(stringResource(R.string.set_as_default_summary)) },
            colors =
                MaterialTheme.colorScheme.run {
                    ListItemDefaults.segmentedColors(
                        containerColor = primaryContainer,
                        contentColor = onPrimaryContainer,
                        supportingContentColor = onPrimaryContainer
                    )
                }
        ) { Text(stringResource(R.string.set_as_default)) }
    }
    if (losesGestures && !hasGestures) {
        LinkRow(
            title = stringResource(R.string.gestures_help),
            summary = stringResource(R.string.gestures_warning),
            modifier = Modifier.padding(bottom = 16.dp),
            onClick = onOpenGestures
        )
    }
}
