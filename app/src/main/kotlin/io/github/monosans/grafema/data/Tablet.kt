package io.github.monosans.grafema.data

import android.content.res.Configuration

/** Whether there is as much space as on a tablet, however it is held. An open foldable counts. */
val Configuration.isTablet: Boolean get() = smallestScreenWidthDp >= TABLET_WIDTH_DP

/** How many dp an icon of this size takes in a list. A tablet is looked at from further away. */
fun IconSize.dpOn(isTablet: Boolean): Int = if (isTablet) dp * 5 / 4 else dp

/** The same for a grid, where Android has 56 on phones and 60 on tablets. */
fun IconSize.gridDpOn(isTablet: Boolean): Int = if (isTablet) gridDp + 4 else gridDp

/** What there is to choose from for a grid. Names get too short in narrower columns. */
fun columnsOn(isTablet: Boolean): IntRange = if (isTablet) 4..9 else 3..6

const val TABLET_WIDTH_DP = 600
