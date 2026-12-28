package io.github.monosans.grafema.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.IconChoice
import io.github.monosans.grafema.data.bitmapOf
import io.github.monosans.grafema.data.croppedTo
import io.github.monosans.grafema.data.hasOutline
import io.github.monosans.grafema.data.readPicture
import io.github.monosans.grafema.fakeApp
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK, Config.NEWEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconChoicesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val choices = listOf("chess", "Google_Maps", "my_maps", "phone").map { icon(it) }

    private fun icon(name: String) = IconChoice("pack", name)

    private fun read(file: File) =
        runBlocking { RuntimeEnvironment.getApplication().readPicture(Uri.fromFile(file)) }

    private fun imageOf(width: Int, height: Int, color: Int): File = folder.newFile().also { file ->
        val image = createBitmap(width, height).apply { eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `the icons named like the app come first`() {
        val maps = fakeApp("Maps")
        assertEquals(
            listOf("Google_Maps", "my_maps", "chess", "phone").map(::icon),
            suited(choices, App(maps, maps.label))
        )
    }

    @Test
    fun `every word has to be in the name of an icon`() {
        assertEquals(listOf(icon("Google_Maps")), found(choices, "maps goo"))
        assertEquals(listOf(icon("my_maps")), found(choices, " my_maps "))
        assertEquals(choices, found(choices, ""))
        assertEquals(emptyList<IconChoice>(), found(choices, "clock"))
    }

    @Test
    fun `a picture is kept in the size of an icon`() {
        val picture = bitmapOf(read(imageOf(1000, 500, Color.RED))!!)!!
        assertEquals(256 to 256, picture.width to picture.height)
        assertFalse(picture.hasOutline)
        val icon = picture.croppedTo(100)
        assertEquals(100 to 100, icon.width to icon.height)
        assertTrue(Color.red(icon[50, 50]) > 240)
    }

    @Test
    fun `a transparent picture has an outline of its own`() {
        val picture = bitmapOf(read(imageOf(40, 40, Color.TRANSPARENT))!!)!!
        assertEquals(40, picture.width)
        assertTrue(picture.hasOutline)
    }

    @Test
    fun `a long picture keeps its proportions`() {
        val outlined = bitmapOf(read(imageOf(2000, 200, Color.TRANSPARENT))!!)!!
        assertEquals(256 to 26, outlined.width to outlined.height)
        val filled = bitmapOf(read(imageOf(2000, 200, Color.RED))!!)!!
        assertEquals(200 to 200, filled.width to filled.height)
    }

    @Test
    fun `a huge picture in a backup is not decoded in full`() {
        val bytes = imageOf(4000, 3000, Color.RED).readBytes()
        val picture = bitmapOf(Base64.getEncoder().encodeToString(bytes))!!
        assertTrue(maxOf(picture.width, picture.height) <= 512)
    }

    @Test
    fun `another icon is another key even if the hashes are the same`() {
        val maps = fakeApp("Maps")
        val (one, other) = listOf("an", "c0").map { App(maps, maps.label, icon(it)) }
        assertEquals(one.icon.hashCode(), other.icon.hashCode())
        assertNotEquals(one.iconKey, other.iconKey)
    }

    @Test
    fun `something that is no image is no picture`() {
        assertNull(read(folder.newFile().apply { writeText("text") }))
        assertNull(read(File(folder.root, "gone")))
        assertNull(bitmapOf("not Base64!"))
        assertNull(bitmapOf("AAAA"))
    }
}
