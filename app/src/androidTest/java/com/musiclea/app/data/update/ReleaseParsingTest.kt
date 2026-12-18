package com.musiclea.app.data.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pins how a published release is read.
 *
 * The parser runs against the platform's JSON reader, and on the JVM that reader is a stub that
 * answers nothing, so this test lives on the device: it runs against the same implementation the
 * app uses.
 */
@RunWith(AndroidJUnit4::class)
class ReleaseParsingTest {

    @Test
    fun `a release with an apk is read`() {
        val release = parseLatestRelease(RELEASE_WITH_APK)

        assertEquals("1.2.0", release?.versionName)
        assertEquals("https://github.com/YourNelvi/MusicLea/releases/tag/v1.2.0", release?.releaseUrl)
        assertEquals(40_000_000L, release?.apkSizeBytes)
        assertEquals(
            "https://github.com/YourNelvi/MusicLea/releases/download/v1.2.0/MusicLea-1.2.0.apk",
            release?.apkUrl,
        )
        assertEquals("MusicLea-1.2.0.apk", release?.apkName)
        assertEquals(
            "the digest is normalized to its hex payload",
            "b".repeat(64),
            release?.apkDigest,
        )
        assertTrue(release?.releaseNotes?.contains("What changed") == true)
    }

    @Test
    fun `a release without an apk is still a release`() {
        val release = parseLatestRelease(RELEASE_WITHOUT_APK)

        assertEquals("1.2.0", release?.versionName)
        assertNull(release?.apkUrl)
        assertNull(release?.apkDigest)
        assertNull(release?.apkSizeBytes)
    }

    @Test
    fun `a digest in another format is dropped instead of passed along`() {
        val release = parseLatestRelease(RELEASE_WITH_OTHER_DIGEST)

        assertEquals("1.2.0", release?.versionName)
        assertTrue("the apk is still there", !release?.apkUrl.isNullOrBlank())
        assertNull("but it cannot be verified", release?.apkDigest)
    }

    @Test
    fun `something that is not a release is not read as one`() {
        assertNull(parseLatestRelease(""))
        assertNull(parseLatestRelease("not json"))
        assertNull(parseLatestRelease("{}"))
        assertNull(parseLatestRelease("""{"tag_name":""}"""))
    }

    private companion object {
        val RELEASE_WITH_APK = """
        {
          "tag_name": "v1.2.0",
          "html_url": "https://github.com/YourNelvi/MusicLea/releases/tag/v1.2.0",
          "body": "## What changed\n\n- A fix.",
          "assets": [
            {
              "name": "MusicLea-1.2.0.apk",
              "content_type": "application/vnd.android.package-archive",
              "size": 40000000,
              "browser_download_url": "https://github.com/YourNelvi/MusicLea/releases/download/v1.2.0/MusicLea-1.2.0.apk",
              "digest": "sha256:${"b".repeat(64)}"
            }
          ]
        }
        """

        val RELEASE_WITHOUT_APK = """
        {
          "tag_name": "1.2.0",
          "html_url": "https://github.com/YourNelvi/MusicLea/releases/tag/v1.2.0",
          "body": "## What changed",
          "assets": []
        }
        """

        val RELEASE_WITH_OTHER_DIGEST = """
        {
          "tag_name": "1.2.0",
          "html_url": "https://github.com/YourNelvi/MusicLea/releases/tag/v1.2.0",
          "body": "## What changed",
          "assets": [
            {
              "name": "MusicLea-1.2.0.apk",
              "content_type": "application/vnd.android.package-archive",
              "size": 40000000,
              "browser_download_url": "https://github.com/YourNelvi/MusicLea/releases/download/v1.2.0/MusicLea-1.2.0.apk",
              "digest": "md5:${"b".repeat(32)}"
            }
          ]
        }
        """
    }
}
