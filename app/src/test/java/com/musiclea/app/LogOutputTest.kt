package com.musiclea.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The app never writes to Logcat, so a cookie or a token has nowhere to leak.
 *
 * Section 15 asks for the credentials, the cookies and the tokens to stay out of Logcat, of the
 * crash reports and of the analytics. The app ships no analytics and no crash reporting, and this
 * test keeps it that way for the log: the day somebody prints a request or a failure with
 * `Log.d`, this test says so, because the request is exactly where the jar's path and the
 * source's answer live.
 */
class LogOutputTest {

    @Test
    fun `the app writes nothing to Logcat`() {
        val sources = mainSources()
        assertTrue("the app has no Kotlin sources to check", sources.isNotEmpty())

        val offenders = sources.filter { source -> logsToLogcat(source.readText()) }

        assertEquals(
            "these files write to Logcat: ${offenders.joinToString { it.path }}",
            emptyList<String>(),
            offenders.map { it.path },
        )
    }

    /** Whether the text reaches the system log. */
    private fun logsToLogcat(text: String): Boolean =
        text.contains("import android.util.Log") ||
            Regex("""\bLog\.(d|i|e|w|v|wtf|println)\s*\(""").containsMatchIn(text)

    /**
     * The Kotlin sources of the app's main source set.
     *
     * The test runs from the module directory, and the sources are looked up from there upwards,
     * so the test does not care where the build was started from.
     */
    private fun mainSources(): List<File> {
        val start = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val root = generateSequence(start) { it.parentFile }
            .map { File(it, "src/main/java") }
            .firstOrNull { it.isDirectory }
            ?: return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
    }
}
