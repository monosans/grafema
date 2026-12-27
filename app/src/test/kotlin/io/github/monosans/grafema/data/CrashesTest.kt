package io.github.monosans.grafema.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager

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
    fun `a freeze is news even if an old crash has come back`() {
        val error = IllegalStateException("broken")
        crash(error)
        crashes.settle()
        crash(error)
        freeze(System.currentTimeMillis() + 60_000)
        assertEquals("\"main\" prio=5 tid=1 Runnable", crashes.read())
    }

    @Test
    fun `a freeze from before the last answer is no news`() {
        freeze(System.currentTimeMillis() - 60_000)
        assertEquals("\"main\" prio=5 tid=1 Runnable", crashes.read())
        crashes.settle()
        assertNull(crashes.read())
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

    @Test
    fun `an answer about a freeze doesn't bring an old crash back`() {
        val error = IllegalStateException("broken")
        crash(error)
        crashes.settle()
        freeze(System.currentTimeMillis() + 60_000)
        crashes.settle()
        crash(error)
        assertTrue("IllegalStateException" !in crashes.read().orEmpty())
    }

    private fun freeze(time: Long) {
        val manager =
            RuntimeEnvironment.getApplication().getSystemService(ActivityManager::class.java)
        shadowOf(manager).addApplicationExitInfo(
            ShadowActivityManager.ApplicationExitInfoBuilder
                .newBuilder()
                .setReason(ApplicationExitInfo.REASON_ANR)
                .setTimestamp(time)
                .setTraceInputStream("\"main\" prio=5 tid=1 Runnable\n".byteInputStream())
                .build()
        )
    }

    private fun crash(error: Throwable, passedOn: MutableList<Throwable> = mutableListOf()) {
        Thread.setDefaultUncaughtExceptionHandler { _, passed -> passedOn += passed }
        crashes.watch()
        Thread
            .getDefaultUncaughtExceptionHandler()!!
            .uncaughtException(Thread.currentThread(), error)
    }
}
