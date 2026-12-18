package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineFailureClassifierTest {

    @Test
    fun `a bot check asks for a session`() {
        val code = classifyEngineFailure(
            "ERROR: Sign in to confirm you're not a bot. Use --cookies-from-browser or --cookies for authentication.",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.AUTH_REQUIRED, code)
    }

    @Test
    fun `a bot check with a session already imported says the session may be expired`() {
        val code = classifyEngineFailure(
            "ERROR: Sign in to confirm you're not a bot",
            sessionConfigured = true,
        )

        assertEquals(DownloadErrorCode.AUTH_EXPIRED, code)
    }

    @Test
    fun `a login request is named as one`() {
        val code = classifyEngineFailure(
            "ERROR: This video is available to this channel's members. Login required.",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.LOGIN_REQUIRED, code)
    }

    @Test
    fun `a blocked or rejected session asking to log in again is marked expired`() {
        assertEquals(
            DownloadErrorCode.AUTH_EXPIRED,
            classifyEngineFailure(
                "ERROR: [Instagram] Requested content is not available, rate-limit reached or login required.",
                sessionConfigured = true,
            ),
        )
        assertEquals(
            DownloadErrorCode.AUTH_EXPIRED,
            classifyEngineFailure(
                "ERROR: [Instagram] Instagram sent an empty media response. Check if this post is accessible in your browser without being logged in.",
                sessionConfigured = true,
            ),
        )
        assertEquals(
            DownloadErrorCode.AUTH_EXPIRED,
            classifyEngineFailure(
                "ERROR: [Instagram] checkpoint_required",
                sessionConfigured = true,
            ),
        )
    }

    @Test
    fun `an unauthorized answer means the session is not valid`() {
        val code = classifyEngineFailure(
            "ERROR: Unable to download webpage: https://example.com (caused by HTTP Error 401: Unauthorized)",
            sessionConfigured = true,
        )

        assertEquals(DownloadErrorCode.AUTH_INVALID, code)
    }

    @Test
    fun `a forbidden answer asks for a session`() {
        val code = classifyEngineFailure(
            "ERROR: Unable to download webpage: https://example.com (caused by HTTP Error 403: Forbidden)",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.AUTH_REQUIRED, code)
    }

    @Test
    fun `a private video is private and not a broken link`() {
        val code = classifyEngineFailure(
            "ERROR: Video unavailable. This video is private",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.PRIVATE_OR_UNAVAILABLE, code)
    }

    @Test
    fun `an unsupported page is not supported`() {
        val code = classifyEngineFailure("ERROR: Unsupported URL: https://example.com/page", sessionConfigured = false)

        assertEquals(DownloadErrorCode.UNSUPPORTED_SITE, code)
    }

    @Test
    fun `a broken connection is a network problem`() {
        val code = classifyEngineFailure(
            "ERROR: Unable to download webpage: https://example.com (caused by <urlopen error [Errno 11001] getaddrinfo failed>)",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.NETWORK_ERROR, code)
    }

    @Test
    fun `too many requests is a network problem`() {
        val code = classifyEngineFailure(
            "ERROR: Unable to download webpage: https://example.com (caused by HTTP Error 429: Too Many Requests)",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.NETWORK_ERROR, code)
    }

    @Test
    fun `a format the source dropped is a format problem`() {
        val code = classifyEngineFailure(
            "ERROR: Requested format is not available",
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.FORMAT_UNAVAILABLE, code)
    }

    @Test
    fun `an unknown failure keeps the extraction code`() {
        val code = classifyEngineFailure("ERROR: something nobody has seen before", sessionConfigured = false)

        assertEquals(DownloadErrorCode.EXTRACTION_FAILED, code)
    }

    @Test
    fun `the failure shows the friendly sentence and keeps the engine text apart`() {
        val failure = engineFailure(
            RuntimeException("ERROR: Sign in to confirm you're not a bot"),
            sessionConfigured = false,
        )

        assertEquals(DownloadErrorCode.AUTH_REQUIRED, failure.code)
        assertEquals(DownloadErrorCode.AUTH_REQUIRED.message, failure.message)
        assertEquals("Sign in to confirm you're not a bot", failure.detail)
    }

    @Test
    fun `the friendly sentence never carries the engine text`() {
        val failure = engineFailure(
            RuntimeException("ERROR: Sign in to confirm you're not a bot"),
            sessionConfigured = false,
        )

        assertTrue(failure.message?.contains("bot") == false)
    }
}
