package io.github.monosans.grafema.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Library
import io.github.monosans.grafema.data.libraries

@Composable
fun AboutScreen(
    onNews: () -> Unit,
    onIntroduction: () -> Unit,
    onLicenses: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val links =
        listOf<Pair<Int, () -> Unit>>(
            R.string.introduction to onIntroduction,
            R.string.feedback to { context.openPage(FEEDBACK) },
            R.string.write_email to { context.writeEmail(EMAIL) },
            R.string.source_code to { context.openPage(SOURCE_CODE) },
            R.string.privacy_policy to { context.openPage(PRIVACY_POLICY) },
            R.string.licenses to onLicenses
        )
    val installed =
        remember(context) {
            val format = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
            DateUtils.formatDateTime(context, context.installedAt, format)
        }
    Page(stringResource(R.string.about), onBack, modifier) {
        LinkRow(
            title = stringResource(R.string.check_updates),
            summary = stringResource(R.string.installed, installed),
            shapes = ListItemDefaults.segmentedShapes(0, 2),
            onClick = context::openUpdates
        )
        LinkRow(
            title = stringResource(R.string.whats_new),
            modifier = Modifier.padding(bottom = 16.dp),
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            onClick = onNews
        )
        links.forEachIndexed { index, (title, open) ->
            LinkRow(
                title = stringResource(title),
                shapes = ListItemDefaults.segmentedShapes(index, links.size),
                onClick = open
            )
        }
        Note(stringResource(R.string.version, BuildConfig.VERSION_NAME))
    }
}

/** The libraries in the APK, as the build recorded them, each group with its license. */
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val notes =
        remember(resources) {
            resources.assets.libraries().groupBy(Library::license).flatMap { (license, libraries) ->
                val text = resources.openRawResource(license).bufferedReader().use { it.readText() }
                listOf(libraries.joinToString("\n"), text)
            }
        }
    Page(stringResource(R.string.licenses), onBack, modifier) {
        notes.forEach { Note(it) }
    }
}

private const val FEEDBACK = "$SOURCE_CODE/issues/new/choose"
const val EMAIL = "hsyqixco@protonmail.com"
private const val PRIVACY_POLICY = "$SOURCE_CODE/blob/main/PRIVACY.md"
