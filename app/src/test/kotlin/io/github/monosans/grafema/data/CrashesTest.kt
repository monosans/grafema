package io.github.monosans.grafema.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CrashesTest {
    private val handler = Thread.getDefaultUncaughtExceptionHandler()
    private val crashes = Crashes(RuntimeEnvironment.getApplication())

    @After
    fun restore() = Thread.setDefaultUncaughtExceptionHandler(handler)

    @Test
    fun `a crash waits for the answer of the user`() {
        assertNull(crashes.read())
        val passedOn = mutableListOf<Throwable>()
        val error = IllegalStateException("broken")
        crash(error, passedOn)
        assertEquals(listOf<Throwable>(error), passedOn)
        assertTrue("IllegalStateException: broken" in crashes.read().orEmpty())
        crashes.settle()
        assertNull(crashes.read())
    }

    @Test
    fun `the same crash doesn't ask twice but another one does`() {
        val error = IllegalStateException("broken")
        crash(error)
        crashes.settle()
        crash(error)
        assertNull(crashes.read())
        crash(IllegalStateException("broken in another way"))
        assertTrue("another way" in crashes.read().orEmpty())
    }

    @Test
    fun `only the main thread of a frozen app is of interest`() {
        val trace =
            """
            Subject: Input dispatching timed out

            "Signal Catcher" daemon prio=10 tid=5 Runnable
              at a.b(SourceFile:1)

            "main" prio=5 tid=1 Runnable
              at c.d(SourceFile:2)
              at e.f(SourceFile:3)

            "Other" prio=5 tid=9 Waiting
            """.trimIndent()
        assertEquals(
            "\"main\" prio=5 tid=1 Runnable\n  at c.d(SourceFile:2)\n  at e.f(SourceFile:3)",
            Crashes.mainThreadOf(trace.lineSequence())
        )
        assertNull(Crashes.mainThreadOf(sequenceOf("no threads")))
    }

    @Test
    fun `a long report keeps its beginning and its end`() {
        val short = Crashes.shorten("start" + "x".repeat(50_000) + "end")
        assertTrue(short.length < 17_000)
        assertTrue(short.startsWith("start") && short.endsWith("end"))
        assertEquals("all", Crashes.shorten("all"))
    }

    private fun crash(error: Throwable, passedOn: MutableList<Throwable> = mutableListOf()) {
        Thread.setDefaultUncaughtExceptionHandler { _, passed -> passedOn += passed }
        crashes.watch()
        Thread
            .getDefaultUncaughtExceptionHandler()!!
            .uncaughtException(Thread.currentThread(), error)
    }
}
