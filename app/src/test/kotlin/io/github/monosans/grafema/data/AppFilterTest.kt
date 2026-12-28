package io.github.monosans.grafema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

@RunWith(RobolectricTestRunner::class)
class AppFilterTest {
    private fun filterOf(vararg items: Pair<String, String>) = AppFilter().also { filter ->
        val tags = items.joinToString("") { (component, drawable) ->
            """<item component="ComponentInfo{$component}" drawable="$drawable"/>"""
        }
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput("<resources>$tags</resources>".reader())
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) filter.add(parser)
        }
    }

    @Test
    fun `an app goes by its package as long as it has a single icon`() {
        val filter =
            filterOf("bank/.Old" to "bank", "bank/bank.New" to "bank", "map/.Main" to "map")
        assertEquals("bank", filter.drawables["bank/bank.Old"])
        assertEquals("bank", filter.names["bank"])
        assertEquals("map", filter.names["map"])
        assertNull(filter.names["mail"])
    }

    @Test
    fun `a package with several icons has none of its own`() {
        val filter =
            filterOf("a/.Calls" to "phone", "a/.Contacts" to "people", "a/.Dial" to "phone")
        assertNull(filter.names["a"])
        assertEquals("people", filter.drawables["a/a.Contacts"])
    }

    @Test
    fun `the first icon for an app counts`() {
        val filter = filterOf("a/.Main" to "new", "a/.Main" to "old")
        assertEquals("new", filter.drawables["a/a.Main"])
        assertEquals("new", filter.names["a"])
    }
}
