package io.github.monosans.grafema.data

import android.content.res.Configuration

/** Whether there is as much space as on a tablet, however it is held. An open foldable counts. */
val Configuration.isTablet: Boolean get() = smallestScreenWidthDp >= TABLET_WIDTH_DP

/** What there is to choose from for a grid. Names get too short in narrower columns. */
fun columnsOn(isTablet: Boolean): IntRange = if (isTablet) 4..9 else 3..6

const val TABLET_WIDTH_DP = 600
