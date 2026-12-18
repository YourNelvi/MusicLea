package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.CookieStoreStatus
import com.musiclea.app.domain.engine.DownloadErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateTest {

    @Test
    fun `a service without a jar has no session`() {
        val state = sessionStateFor(store(exists = false, formatValid = null))

        assertEquals(AuthMethod.NONE, state.method)
        assertEquals(AuthStatus.NOT_CONFIGURED, state.status)
    }

    @Test
    fun `an imported jar is a connected cookie session`() {
        val state = sessionStateFor(store(exists = true, formatValid = true))

        assertEquals(AuthMethod.COOKIES, state.method)
        assertEquals(AuthStatus.CONNECTED, state.status)
    }

    @Test
    fun `a jar that cannot be read is an invalid session and not a missing one`() {
        val state = sessionStateFor(store(exists = true, formatValid = false))

        assertEquals(AuthMethod.COOKIES, state.method)
        assertEquals(AuthStatus.INVALID, state.status)
    }

    @Test
    fun `no service offers an official OAuth flow yet`() {
        assertTrue(OAuthProviders.enabled.isEmpty())
    }

    @Test
    fun `every service says why OAuth is not offered`() {
        CookieStoreId.values().forEach { storeId ->
            val support = OAuthProviders.supportFor(storeId)

            assertFalse(support.supported)
            assertEquals(storeId, support.storeId)
            assertTrue(support.reason.isNotBlank())
        }
    }

    @Test
    fun `a failure that asks for a session says the content needs one`() {
        assertEquals(
            AuthRequirement.AUTHENTICATION_REQUIRED,
            authRequirementFor(DownloadErrorCode.AUTH_REQUIRED),
        )
        assertEquals(
            AuthRequirement.AUTHENTICATION_REQUIRED,
            authRequirementFor(DownloadErrorCode.LOGIN_REQUIRED),
        )
        assertEquals(
            AuthRequirement.AUTHENTICATION_REQUIRED,
            authRequirementFor(DownloadErrorCode.AUTH_EXPIRED),
        )
        assertEquals(
            AuthRequirement.AUTHENTICATION_REQUIRED,
            authRequirementFor(DownloadErrorCode.AUTH_CANCELED),
        )
    }

    @Test
    fun `a private content may open with a session but is not closed to everyone`() {
        assertEquals(
            AuthRequirement.AUTHENTICATION_OPTIONAL,
            authRequirementFor(DownloadErrorCode.PRIVATE_OR_UNAVAILABLE),
        )
    }

    @Test
    fun `a service with no method at all says so`() {
        assertEquals(
            AuthRequirement.AUTHENTICATION_UNSUPPORTED,
            authRequirementFor(DownloadErrorCode.AUTH_NOT_SUPPORTED),
        )
    }

    @Test
    fun `a failure that is not about the session leaves the content public`() {
        assertEquals(
            AuthRequirement.PUBLIC_ACCESS,
            authRequirementFor(DownloadErrorCode.EXTRACTION_FAILED),
        )
        assertEquals(
            AuthRequirement.PUBLIC_ACCESS,
            authRequirementFor(DownloadErrorCode.NETWORK_ERROR),
        )
        assertEquals(
            AuthRequirement.PUBLIC_ACCESS,
            authRequirementFor(DownloadErrorCode.UNSUPPORTED_SITE),
        )
    }

    @Test
    fun `a jar that holds no cookie is not a usable session`() {
        val status = CookieStoreStatus(
            storeId = CookieStoreId.YOUTUBE,
            exists = true,
            importedAtEpochMillis = 1L,
            byteCount = 32L,
            formatValid = true,
            cookieCount = 0,
        )

        val state = sessionStateFor(status)

        assertEquals(AuthStatus.INVALID, state.status)
    }

    @Test
    fun `a failure that says the session expired says so`() {
        assertEquals(
            AuthStatus.EXPIRED,
            sessionStatusFromFailure(DownloadErrorCode.AUTH_EXPIRED.message),
        )
        assertEquals(
            AuthStatus.INVALID,
            sessionStatusFromFailure(DownloadErrorCode.AUTH_INVALID.message),
        )
    }

    @Test
    fun `a failure that is not about the session says nothing`() {
        assertNull(sessionStatusFromFailure(DownloadErrorCode.NETWORK_ERROR.message))
        assertNull(sessionStatusFromFailure(DownloadErrorCode.AUTH_REQUIRED.message))
        assertNull(sessionStatusFromFailure(null))
    }

    private fun store(exists: Boolean, formatValid: Boolean?): CookieStoreStatus =
        CookieStoreStatus(
            storeId = CookieStoreId.YOUTUBE,
            exists = exists,
            importedAtEpochMillis = if (exists) 1L else null,
            byteCount = if (exists) 32L else 0L,
            formatValid = formatValid,
            cookieCount = if (exists) 2 else 0,
        )
}
