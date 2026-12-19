package com.musiclea.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build

/**
 * Audio read permissions, which changed shape in Android 13.
 */
object MediaPermissions {

    /**
     * The permission the app must hold to read audio from MediaStore on [sdkInt].
     *
     * Android 13 replaced the broad `READ_EXTERNAL_STORAGE` with per-type permissions, so the
     * request must follow the running platform instead of being fixed at build time. The API 33
     * constant sits behind the `sdkInt` comparison, so reading it on an older platform is safe;
     * lint cannot follow the caller's argument, which is why the warning is suppressed with this
     * reason instead of changing the code.
     */
    @SuppressLint("InlinedApi")
    fun audioReadPermission(sdkInt: Int): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    /**
     * The permission the app must hold to read videos from MediaStore on [sdkInt].
     *
     * It is a permission of its own from Android 13 on, because the video collection is not the
     * music one: a user may let the app read the music and refuse the videos.
     */
    @SuppressLint("InlinedApi")
    fun videoReadPermission(sdkInt: Int): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    @SuppressLint("InlinedApi")
    fun initialRuntimePermissions(sdkInt: Int): List<String> =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
}
