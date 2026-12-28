package io.github.monosans.grafema.ui

import io.github.monosans.grafema.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class NewsTest {
    private val releases = listOf(7, 6, 5, 4).map { Release(it, "$it", emptyList()) }

    private fun since(seen: Int?, current: Int = 6) =
        newsSince(seen, current, releases).map(Release::code)

    @Test
    fun `all versions since the last one count`() {
        assertEquals(listOf(6, 5), since(4))
        assertEquals(listOf(6), since(5))
        assertEquals(emptyList<Int>(), since(6))
        // An older version has been installed by hand.
        assertEquals(emptyList<Int>(), since(7))
    }

    @Test
    fun `a version that did not remember anything was the last one without news`() {
        assertEquals(listOf(6, 5), since(null))
    }

    @Test
    fun `the news fit the versions`() {
        val codes = RELEASES.map(Release::code)
        assertEquals(codes.distinct().sortedDescending(), codes)
        RELEASES.find { it.code == BuildConfig.VERSION_CODE }?.let {
            assertEquals(BuildConfig.VERSION_NAME, it.version)
        }
    }
}
