package com.musiclea.app.platform

import android.Manifest
import android.os.Build

/**
 * Audio read permissions, which changed shape in Android 13.
 */
object MediaPermissions {

    /**
     * The permission the app must hold to read audio from MediaStore on [sdkInt].
     *
     * Android 13 replaced the broad `READ_EXTERNAL_STORAGE` with per-type permissions, so the
     * request must follow the running platform instead of being fixed at build time.
     */
    fun audioReadPermission(sdkInt: Int): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
}
