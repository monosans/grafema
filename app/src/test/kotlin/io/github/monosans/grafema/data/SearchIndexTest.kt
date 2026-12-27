package io.github.monosans.grafema.data

import io.github.monosans.grafema.fakeApp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchIndexTest {
    private val camera = fakeApp("Камера")
    private val apps =
        listOf(App(camera, "Камера"), App(fakeApp("Lucky App"), "Удача")) +
            listOf("АЗС Рядом", "Луковый рыцарь", "Macamera").map { App(fakeApp(it), it) }
    private val index = SearchIndex(apps, mapOf(camera.iconKey to setOf("Camera")))

    private fun search(query: String) = index.search(query).map(App::name)

    @Test
    fun `any name of an app finds it`() {
        assertEquals(listOf("Удача"), search("удач"))
        assertEquals(listOf("Удача"), search("lucky"))
        assertEquals(listOf("Камера", "Macamera"), search("CAMERA"))
        assertEquals(listOf("Луковый рыцарь"), search("lukov"))
    }

    @Test
    fun `starts of names and words come first`() {
        assertEquals(listOf("АЗС Рядом", "Луковый рыцарь"), search("р").take(2))
        assertEquals(emptyList<String>(), search(" "))
        assertEquals(emptyList<String>(), search("xyz"))
    }
}
