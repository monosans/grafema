package io.github.monosans.grafema.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import io.github.monosans.grafema.BuildConfig
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Keeps what stopped Grafema last time until the user sends it or refuses to. */
class Crashes(private val context: Context) {
    private val last by lazy { File(context.noBackupFilesDir, "crash.txt") }

    /** The last one the user refused to send. Its age tells which freezes are news. */
    private val settled by lazy { File(context.noBackupFilesDir, "crash-settled.txt") }

    /** Writes a crash down before the system ends the app. */
    fun watch() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                last.writeText("${BuildConfig.VERSION_NAME}\n${error.stackTraceToString()}")
            } catch (_: IOException) {
                // The system still has to know.
            } finally {
                system?.uncaughtException(thread, error)
            }
        }
    }

    /** What to send, or null if there is nothing new. Reads files. */
    fun read(): String? = try {
        val crash = last.takeIf(File::exists)?.readText()
        val isNews = crash != null && !(settled.exists() && crash == settled.readText())
        (if (isNews) crash else readFreeze())?.let(::shorten)
    } catch (_: IOException) {
        null
    }

    /** The same crash is no reason to ask again. */
    fun settle() {
        try {
            if (last.exists()) {
                last.copyTo(settled, overwrite = true)
                last.delete()
            } else if (!settled.createNewFile()) {
                settled.setLastModified(System.currentTimeMillis())
            }
        } catch (_: IOException) {
            // Then it asks once more.
        }
    }

    /** Android ends an app that doesn't react and keeps what its threads were doing. */
    private fun readFreeze(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val since =
            maxOf(settled.lastModified(), System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1))
        return context
            .getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 0)
            .find { it.reason == ApplicationExitInfo.REASON_ANR && it.timestamp > since }
            ?.traceInputStream
            ?.bufferedReader()
            ?.useLines(::mainThreadOf)
    }

    companion object {
        private const val LONGEST = 16_000

        /** The part about the thread that didn't react. */
        fun mainThreadOf(trace: Sequence<String>): String? = trace
            .dropWhile { !it.startsWith("\"main\"") }
            .takeWhile(String::isNotBlank)
            .joinToString("\n")
            .ifEmpty { null }

        /** A letter has its limits, and both the beginning and the first cause at the end matter. */
        fun shorten(text: String): String = if (text.length <= LONGEST) {
            text
        } else {
            "${text.take(LONGEST / 2)}\n[…]\n${text.takeLast(LONGEST / 2)}"
        }
    }
}
