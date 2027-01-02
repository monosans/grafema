package io.github.monosans.grafema.ui

import androidx.annotation.StringRes
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.THEMED_ICONS
import io.github.monosans.grafema.data.hasThemedIcons

/** The icon packs in use, without those that have been removed from the phone. */
fun sourcesOf(catalog: Catalog): List<String> = catalog.preferences.iconSources.filter { source ->
    (source == THEMED_ICONS && hasThemedIcons) ||
        catalog.iconPacks.any { it.packageName == source }
}

/**
 * One list: the packs in use from the first to the last, the apps' own icons for whatever is left,
 * and then the other packs. A tap takes a pack from there to the ones in use.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun IconPacks(catalog: Catalog, launcher: Launcher, modifier: Modifier = Modifier) {
    val names =
        buildMap {
            if (hasThemedIcons) put(THEMED_ICONS, stringResource(R.string.icons_themed))
            for (pack in catalog.iconPacks) put(pack.packageName, pack.label)
        }
    val used = sourcesOf(catalog)
    val others = names.keys.filter { it !in used }
    // The rest have icons of their own, unless the pack of such an icon is gone.
    val apps =
        catalog.apps
            .filter { app -> app.icon.let { it == null || (it.pack != null && it.pack !in names) } }
            .mapNotNull { it.installed as? InstalledApp }
    val covered by
        produceState(
            emptyMap<String, Set<String>>(),
            catalog.iconPacks,
            apps.map(InstalledApp::iconKey)
        ) {
            for (pack in names.keys) value += pack to catalog.icons.coveredBy(pack, apps)
        }

    /** The apps that none of the [packs] has an icon for, or null until they are counted. */
    fun lacking(packs: List<String>): Set<String>? =
        packs.fold(apps.mapTo(mutableSetOf(), InstalledApp::key) as Set<String>) { left, pack ->
            left - (covered[pack] ?: return null)
        }

    fun addedBy(pack: String, before: List<String>): Int? =
        lacking(before)?.let { left -> covered[pack]?.count(left::contains) }

    var moved by remember { mutableStateOf<String?>(null) }
    val count = used.size + 1
    LookaheadScope {
        Column(modifier, Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            val more = if (others.isEmpty()) emptyList() else listOf(MORE) + others
            val order = if (used.isEmpty()) emptyList() else listOf(ORDER)
            for (row in used + OWN + order + more) {
                key(row) {
                    // A row that turns into one of the other kind glides there as well.
                    Box(
                        Modifier
                            // It passes in front of the others.
                            .zIndex(if (row == moved) 1f else 0f)
                            .animateBounds(this@LookaheadScope)
                    ) {
                        when (row) {
                            OWN ->
                                PlainRow(
                                    name = stringResource(R.string.icons_own),
                                    position = used.size,
                                    count = count,
                                    summary = countText(R.string.icons_used, lacking(used)?.size)
                                )

                            ORDER -> Note(stringResource(R.string.icons_order))

                            MORE -> Header(stringResource(R.string.icons_add))

                            in used -> {
                                val position = used.indexOf(row)
                                val apps = addedBy(row, used.take(position))
                                EditRow(
                                    name = names.getValue(row),
                                    position = position,
                                    count = count,
                                    onMove = {
                                        moved = row
                                        launcher.swapIconSources(row, used[position + it])
                                    },
                                    onRemove = {
                                        moved = row
                                        launcher.setIconSource(row, false)
                                    },
                                    summary = countText(R.string.icons_used, apps)
                                )
                            }

                            else -> {
                                val position = others.indexOf(row)
                                LinkRow(
                                    title = names.getValue(row),
                                    onClick = {
                                        moved = row
                                        launcher.setIconSource(row, true)
                                    },
                                    summary = countText(R.string.icons_added, addedBy(row, used)),
                                    shapes =
                                        ListItemDefaults.segmentedShapes(position, others.size),
                                    icon = { Icon(painterResource(R.drawable.ic_add), null) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** An empty line until it is counted, or the rows would jump. */
@Composable
@ReadOnlyComposable
private fun countText(@StringRes text: Int, count: Int?): String =
    count?.let { stringResource(text, it) }.orEmpty()

/** Rows that are no packs. No package has such a name. */
private const val OWN = "own"
private const val ORDER = "order"
private const val MORE = "more"
