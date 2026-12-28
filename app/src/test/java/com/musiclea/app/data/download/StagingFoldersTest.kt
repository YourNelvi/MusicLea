package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.OutputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StagingFoldersTest {

    @Test
    fun `stagingKey is stable for same link and medium and differs by medium`() {
        val audio1 = stagingKey("https://music.youtube.com/watch?v=abc", OutputType.AUDIO)
        val audio2 = stagingKey("  https://music.youtube.com/watch?v=abc  ", OutputType.AUDIO)
        val video = stagingKey("https://music.youtube.com/watch?v=abc", OutputType.VIDEO)

        assertEquals(audio1, audio2)
        assertNotEquals(audio1, video)
        assertEquals(16, audio1.length)
    }

    @Test
    fun `isResumableFragment identifies partial and format fragments only`() {
        assertTrue(isResumableFragment("abc.opus.part"))
        assertTrue(isResumableFragment("abc.mp4.part-Frag12"))
        assertTrue(isResumableFragment("abc.ytdl"))
        assertTrue(isResumableFragment("abc.f251.webm"))
        assertFalse(isResumableFragment("abc.f251.temp.webm"))
        assertFalse(isResumableFragment("abc.opus"))
        assertFalse(isResumableFragment("abc.jpg"))
    }

    @Test
    fun `prepareStaging keeps partial files and deletes stale outputs`() {
        val dir = createTempDir(prefix = "staging-test")
        try {
            val part = File(dir, "song.opus.part").apply { writeText("partial") }
            val ytdl = File(dir, "song.opus.ytdl").apply { writeText("meta") }
            val stale = File(dir, "song.opus").apply { writeText("old") }
            val cover = File(dir, "song.jpg").apply { writeText("img") }

            prepareStaging(dir)

            assertTrue(part.exists())
            assertTrue(ytdl.exists())
            assertFalse(stale.exists())
            assertFalse(cover.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `isAbandonedStaging protects fresh folders and folders with completed files`() {
        val dir = createTempDir(prefix = "abandoned-test")
        try {
            val now = 10_000_000_000L
            val part = File(dir, "song.opus.part").apply { writeText("partial") }
            part.setLastModified(now - STAGING_MAX_AGE_MS - 1_000L)
            assertTrue(isAbandonedStaging(dir, now))

            part.setLastModified(now - 60_000L)
            assertFalse(isAbandonedStaging(dir, now))

            part.setLastModified(now - STAGING_MAX_AGE_MS - 1_000L)
            File(dir, "song.opus").apply {
                writeText("done")
                setLastModified(now - STAGING_MAX_AGE_MS - 1_000L)
            }
            assertFalse(isAbandonedStaging(dir, now))
        } finally {
            dir.deleteRecursively()
        }
    }
}
