package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.EngineAuthOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

/**
 * The engine may only ever read a cookie file.
 *
 * The rules the specification sets for OAuth are only real if the shape of the request keeps
 * them true: an OAuth token has no place to travel, because the options the engine receives
 * carry a file and nothing else.
 */
class EngineAuthOptionsTest {

    @Test
    fun `the session options carry a cookie file and nothing else`() {
        val fields = EngineAuthOptions::class.java.declaredFields
            .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }
            .map { it.name }
            .sorted()

        assertEquals(listOf("cookieFile"), fields)
    }

    @Test
    fun `the session reaches the engine as a cookie file`() {
        val jar = jarFile("musiclea-engine-auth.txt")

        val arguments = resolveArguments(EngineAuthOptions(jar))

        assertEquals("--cookies" to jar.absolutePath, arguments.first { it.first == "--cookies" })
    }

    @Test
    fun `no argument carries a token or a credential`() {
        val jar = jarFile("musiclea-engine-auth-token.txt")

        val arguments = resolveArguments(EngineAuthOptions(jar)) +
            downloadArguments(
                audioPlan(DownloadOptions()),
                DownloadOptions(),
                createTempDirectory(),
                EngineAuthOptions(jar),
            )

        val forbidden = listOf(
            "--add-header",
            "--username",
            "--password",
            "--netrc",
            "--netrc-location",
            "--oauth",
            "--token",
            "--bearer",
        )
        assertFalse(arguments.any { it.first in forbidden })
        assertFalse(
            arguments.any { (_, value) ->
                value?.contains("Bearer", ignoreCase = true) == true ||
                    value?.contains("Authorization", ignoreCase = true) == true
            },
        )
    }

    @Test
    fun `a request without a session stays anonymous`() {
        val auth = EngineAuthOptions(null)

        assertNull(auth.cookieFile)
        assertFalse(auth.hasSession)
        assertFalse(resolveArguments(auth).any { it.first == "--cookies" })
    }

    private fun jarFile(name: String): File =
        File(System.getProperty("java.io.tmpdir"), name)

    private fun createTempDirectory(): File =
        File(System.getProperty("java.io.tmpdir"), "musiclea-engine-auth-${System.nanoTime()}")
            .apply { mkdirs() }
}
