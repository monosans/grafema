package io.github.monosans.grafema.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.LAST_WITHOUT_NEWS

/**
 * What is worth telling about a version in a few short lines. The changelog has the rest.
 *
 * @property code Its version code.
 */
class Release(val code: Int, val version: String, @param:StringRes val changes: List<Int>)

/** The latest first. */
val RELEASES =
    listOf(
        Release(
            10,
            "0.8.0",
            listOf(
                R.string.news_uninstall,
                R.string.news_icon_order,
                R.string.news_widget_arrows
            )
        ),
        Release(9, "0.7.0", listOf(R.string.news_own_icons, R.string.news_icon_packs)),
        Release(
            8,
            "0.6.0",
            listOf(
                R.string.news_moving,
                R.string.news_preview_size,
                R.string.news_sideways_letters
            )
        ),
        Release(
            7,
            "0.5.0",
            listOf(R.string.news_previews, R.string.news_sideways, R.string.news_mixed)
        ),
        Release(6, "0.4.1", listOf(R.string.news_list_side)),
        Release(5, "0.4.0", listOf(R.string.news_list_rows, R.string.news_whats_new)),
        Release(4, "0.3.1", listOf(R.string.news_widget_moves, R.string.news_widget_pages)),
        Release(
            3,
            "0.3.0",
            listOf(R.string.news_only_widgets, R.string.news_icons, R.string.news_limits)
        )
    )

/**
 * The [releases] up to the [current] one that came after the one the user has [seen]. Null stands
 * for a version that didn't remember that yet.
 */
fun newsSince(
    seen: Int?,
    current: Int = BuildConfig.VERSION_CODE,
    releases: List<Release> = RELEASES
): List<Release> = releases.filter { it.code in (seen ?: LAST_WITHOUT_NEWS) + 1..current }

/** Shows once after an update what the [news] are, without being in the way. */
@Composable
fun NewsCard(news: List<Release>, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth(),
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceBright
    ) {
        Column(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.whats_new),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClose) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
                }
            }
            Column(Modifier.padding(end = 12.dp), Arrangement.spacedBy(12.dp)) {
                for (release in news.take(MOST)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.version, release.version),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Changes(release)
                    }
                }
            }
        }
    }
}

/** What the last versions have brought. */
@Composable
fun NewsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Page(stringResource(R.string.whats_new), onBack, modifier) {
        for (release in newsSince(seen = 0)) {
            Header(stringResource(R.string.version, release.version))
            Surface(
                Modifier.fillMaxWidth(),
                MaterialTheme.shapes.large,
                MaterialTheme.colorScheme.surfaceBright
            ) { Changes(release, Modifier.padding(16.dp)) }
        }
        LinkRow(
            title = stringResource(R.string.all_changes),
            modifier = Modifier.padding(top = 16.dp),
            onClick = { context.openPage(CHANGELOG) }
        )
    }
}

@Composable
private fun Changes(release: Release, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        for (change in release.changes) {
            Text(stringResource(change), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** More versions at once would take the whole screen. */
private const val MOST = 3

private const val CHANGELOG = "$SOURCE_CODE/blob/main/CHANGELOG.md"
