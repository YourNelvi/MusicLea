package com.musiclea.app.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The version comparison the update check runs on, pinned by SemVer's own precedence.
 *
 * A published release that only differs from the installed one in its prerelease identifiers is
 * still a different version: `1.2.0-beta.2` is newer than `1.2.0-beta.1`, and a finished release
 * is newer than every prerelease that leads to it.
 */
class SemverPrereleaseTest {

    @Test
    fun `prerelease identifiers follow semver precedence`() {
        assertTrue(isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(isNewerVersion("1.2", "1.1.9"))
        assertTrue(isNewerVersion("1.2.0-beta.2", "1.2.0-beta.1"))
        assertFalse(isNewerVersion("1.2.0-beta.1", "1.2.0"))
        assertTrue(isNewerVersion("1.2.0-beta.1", "1.1.9"))
    }

    @Test
    fun `a release sits above the prerelease that leads to it`() {
        assertTrue(isNewerVersion("1.2.0", "1.2.0-beta.1"))
        assertFalse(isNewerVersion("1.2.0-beta.1", "1.2.0"))
        assertFalse(isNewerVersion("1.2.0", "1.2.0"))
    }

    @Test
    fun `a numeric prerelease field is compared as a number and below a word`() {
        assertTrue(isNewerVersion("1.2.0-rc.10", "1.2.0-rc.9"))
        assertFalse(isNewerVersion("1.2.0-rc.9", "1.2.0-rc.10"))
        assertTrue(isNewerVersion("1.2.0-beta", "1.2.0-1"))
    }
}
