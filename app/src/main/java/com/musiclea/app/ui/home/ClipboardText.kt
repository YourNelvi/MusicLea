package com.musiclea.app.ui.home

import android.content.ClipboardManager
import android.content.Context

/**
 * The link the user copied, if there is one.
 *
 * Android only hands the clipboard to the app in the foreground, which is exactly when the PASTE
 * button can be pressed, so reading it needs no permission and no prompt. The text is trimmed
 * because copied links routinely carry a trailing space or newline that would break the request.
 */
internal fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0)
        .coerceToText(context)
        ?.toString()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}
