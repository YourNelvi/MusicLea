package com.musiclea.app.data.update

import com.musiclea.app.domain.update.UpdateCheckInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The update check's decisions, pinned.
 *
 * The network calls themselves need a device and a published release; everything that decides
 * whether a release is newer, whether a check is due and whether the notice is worth showing is
 * pure and lives below.
 */
class UpdateCheckerTest {

    @Test
    fun `a version is read from a tag, a name or a plain number`() {
        assertEquals(Semver(1, 2, 3), parseSemver("1.2.3"))
        assertEquals(Semver(1, 2, 0), parseSemver("1.2"))
        assertEquals(Semver(1, 0, 0), parseSemver("1"))
        assertEquals(Semver(1, 2, 3), parseSemver("v1.2.3"))
        assertEquals(Semver(1, 2, 3), parseSemver("V1.2.3"))
        assertEquals(Semver(1, 2, 3), parseSemver(" 1.2.3 "))
    }

    @Test
    fun `a prerelease keeps its identifiers and the build suffix is ignored`() {
        assertEquals(Semver(1, 2, 3, listOf("beta", "1")), parseSemver("1.2.3-beta.1"))
        assertEquals(Semver(1, 2, 3), parseSemver("1.2.3+build7"))
    }

    @Test
    fun `something that is not a version is not read as one`() {
        assertNull(parseSemver(""))
        assertNull(parseSemver("   "))
        assertNull(parseSemver("latest"))
        assertNull(parseSemver("1.2.3.4"))
        assertNull(parseSemver("1.x.3"))
    }

    @Test
    fun `only a strictly newer version counts as newer`() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("1.1.0", "1.0.9"))
        assertTrue(isNewerVersion("2.0.0", "1.9.9"))

        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("0.9.9", "1.0.0"))
        assertFalse("ten is below nine", isNewerVersion("1.9.0", "1.10.0"))
    }

    @Test
    fun `a version the app cannot read is never newer`() {
        assertFalse(isNewerVersion("latest", "1.0.0"))
        assertFalse(isNewerVersion("1.0.0", "unknown"))
    }

    @Test
    fun `the published version is read out of the redirect`() {
        assertEquals(
            "1.2.0",
            versionFromReleaseRedirect("/YourNelvi/MusicLea/releases/tag/v1.2.0"),
        )
        assertEquals("1.2.0", versionFromReleaseRedirect("/x/y/releases/tag/1.2.0"))
        assertEquals("", versionFromReleaseRedirect(null))
        assertEquals("", versionFromReleaseRedirect("/YourNelvi/MusicLea/releases/latest"))
    }

    @Test
    fun `the release notes lose their markdown`() {
        val notes = cleanReleaseNotes(
            """
            ## What changed

            - **Calculator**: adds something.
            - `fixes` a detail.
            """.trimIndent(),
        )

        assertFalse(notes.contains("#"))
        assertFalse(notes.contains("**"))
        assertFalse(notes.contains("`"))
        assertTrue(notes.contains("What changed"))
        assertTrue(notes.contains("Calculator"))
    }

    @Test
    fun `a release without notes says so`() {
        assertEquals("Sin notas de la versión.", cleanReleaseNotes("   "))
    }

    @Test
    fun `the apk size is quoted in megabytes`() {
        // The device locale decides the decimal mark, so the number is checked in a known one.
        assertEquals("48.7 MB", formatApkSize(48_669_750L, Locale.US))
        assertEquals("", formatApkSize(0L))
        assertEquals("", formatApkSize(-1L))
    }

    @Test
    fun `a launch check waits for the chosen interval`() {
        val day = UpdateCheckInterval.DAILY.intervalMs!!

        assertTrue(
            "the first launch always checks",
            shouldCheckForUpdate(true, 0L, 1_000L, force = false, interval = UpdateCheckInterval.DAILY),
        )
        assertFalse(
            "a check that just happened is not due yet",
            shouldCheckForUpdate(true, 1_000L, 1_000L + day - 1, force = false, UpdateCheckInterval.DAILY),
        )
        assertTrue(
            "the interval elapsed",
            shouldCheckForUpdate(true, 1_000L, 1_000L + day, force = false, UpdateCheckInterval.DAILY),
        )
    }

    @Test
    fun `a manual check always runs and a manual interval never does`() {
        assertTrue(
            shouldCheckForUpdate(true, 1_000L, 1_000L, force = true, interval = UpdateCheckInterval.MANUAL),
        )
        assertFalse(
            shouldCheckForUpdate(true, 0L, 1_000L, force = false, interval = UpdateCheckInterval.MANUAL),
        )
    }

    @Test
    fun `a clock that moved backwards lets the check run again`() {
        assertTrue(
            shouldCheckForUpdate(true, 10_000L, 5_000L, force = false, interval = UpdateCheckInterval.DAILY),
        )
    }

    @Test
    fun `a disabled update check never reaches the network`() {
        assertFalse(
            "the launch check does not run",
            shouldCheckForUpdate(false, 0L, 1_000L, force = false, interval = UpdateCheckInterval.DAILY),
        )
        assertFalse(
            "not even a manual check gets through",
            shouldCheckForUpdate(false, 0L, 1_000L, force = true, interval = UpdateCheckInterval.MANUAL),
        )
    }

    @Test
    fun `the stored interval is read back, and an unknown one falls back`() {
        assertEquals(UpdateCheckInterval.DAILY, UpdateCheckInterval.fromStorage("daily"))
        assertEquals(UpdateCheckInterval.WEEKLY, UpdateCheckInterval.fromStorage("weekly"))
        assertEquals(UpdateCheckInterval.MANUAL, UpdateCheckInterval.fromStorage("manual"))
        assertEquals(UpdateCheckInterval.DAILY, UpdateCheckInterval.fromStorage(null))
        assertEquals(UpdateCheckInterval.DAILY, UpdateCheckInterval.fromStorage("hourly"))
    }

    @Test
    fun `the intervals are the windows they promise`() {
        assertEquals(24L * 60L * 60L * 1000L, UpdateCheckInterval.DAILY.intervalMs)
        assertEquals(7L * 24L * 60L * 60L * 1000L, UpdateCheckInterval.WEEKLY.intervalMs)
        assertNull(UpdateCheckInterval.MANUAL.intervalMs)
    }

    @Test
    fun `a release the user sent away is not offered again on its own`() {
        assertFalse(
            shouldShowUpdate("1.1.0", "1.0.0", dismissedVersion = "1.1.0", manual = false),
        )
        assertTrue(
            "a manual check is the user asking for it",
            shouldShowUpdate("1.1.0", "1.0.0", dismissedVersion = "1.1.0", manual = true),
        )
        assertTrue(
            "a newer release is news again",
            shouldShowUpdate("1.2.0", "1.0.0", dismissedVersion = "1.1.0", manual = false),
        )
        assertFalse(
            "nothing newer than the installed build is never shown",
            shouldShowUpdate("1.0.0", "1.0.0", dismissedVersion = null, manual = true),
        )
    }
}
