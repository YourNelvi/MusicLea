package com.musiclea.app.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPermissionsTest {

    @Test
    fun `requests the media audio permission from android 13`() {
        assertEquals("android.permission.READ_MEDIA_AUDIO", MediaPermissions.audioReadPermission(33))
        assertEquals("android.permission.READ_MEDIA_AUDIO", MediaPermissions.audioReadPermission(36))
    }

    @Test
    fun `requests external storage before android 13`() {
        assertEquals(
            "android.permission.READ_EXTERNAL_STORAGE",
            MediaPermissions.audioReadPermission(31),
        )
        assertEquals(
            "android.permission.READ_EXTERNAL_STORAGE",
            MediaPermissions.audioReadPermission(32),
        )
    }

    @Test
    fun `requests the media video permission from android 13`() {
        assertEquals("android.permission.READ_MEDIA_VIDEO", MediaPermissions.videoReadPermission(33))
        assertEquals("android.permission.READ_MEDIA_VIDEO", MediaPermissions.videoReadPermission(36))
    }

    @Test
    fun `requests external storage for video before android 13`() {
        assertEquals(
            "android.permission.READ_EXTERNAL_STORAGE",
            MediaPermissions.videoReadPermission(31),
        )
        assertEquals(
            "android.permission.READ_EXTERNAL_STORAGE",
            MediaPermissions.videoReadPermission(32),
        )
    }
}
