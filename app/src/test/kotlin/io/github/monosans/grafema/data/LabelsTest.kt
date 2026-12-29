package io.github.monosans.grafema.data

import io.github.monosans.grafema.fakeApp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LabelsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val maps = fakeApp("Maps")
    private val notes = fakeApp("Notes")

    private fun labels() = Labels(context).load()

    private fun save(vararg apps: InstalledApp) = Labels(context).run {
        load()
        save(apps.toList())
    }

    @Test
    fun `the names last until the next start`() {
        assertEquals(emptyMap<String, String>(), labels())
        save(maps, notes)
        assertEquals("Maps", labels()[Labels.placeOf(maps.info)])
        save(notes)
        assertEquals(mapOf(Labels.placeOf(notes.info) to "Notes"), labels())
    }

    @Test
    fun `an update of the app reads its name again`() {
        save(maps)
        maps.info.applicationInfo.sourceDir += "-2"
        assertEquals(null, labels()[Labels.placeOf(maps.info)])
    }

    @Test
    fun `another language reads all names again`() {
        save(maps)
        RuntimeEnvironment.setQualifiers("ru")
        assertEquals(emptyMap<String, String>(), labels())
    }

    @Test
    fun `names from the time of a change of the language are not kept`() {
        val labels = Labels(context)
        labels.load()
        RuntimeEnvironment.setQualifiers("ru")
        labels.save(listOf(maps))
        RuntimeEnvironment.setQualifiers("en-rUS")
        assertEquals(emptyMap<String, String>(), labels())
    }

    @Test
    fun `a stand-in for a name is not kept`() {
        val info = maps.info
        save(InstalledApp(maps.key, info.componentName.packageName, info, isOnly = true))
        assertEquals(emptyMap<String, String>(), labels())
    }

    @Test
    fun `a broken file does no harm`() {
        save(maps)
        File(context.cacheDir, "labels.json").writeText("{\"origin\":")
        assertEquals(emptyMap<String, String>(), labels())
    }

    @Test
    fun `a failed write is tried again`() {
        val file = File(context.cacheDir, "labels.json")
        val labels = Labels(context)
        file.mkdir()
        labels.load()
        labels.save(listOf(maps))
        assertEquals(emptyMap<String, String>(), labels.load())
        file.delete()
        labels.save(listOf(maps))
        assertEquals("Maps", labels()[Labels.placeOf(maps.info)])
    }
}
