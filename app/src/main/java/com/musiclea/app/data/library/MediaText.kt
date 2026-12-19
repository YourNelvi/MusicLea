package com.musiclea.app.data.library

internal const val UNKNOWN_TITLE = "Título desconocido"
internal const val UNKNOWN_ARTIST = "Artista desconocido"
private const val UNKNOWN_MARKER = "<unknown>"

/**
 * MediaStore reports absent text as null, as a blank string, or as the literal `<unknown>`.
 * None of those are worth showing, so they collapse to null here.
 */
internal fun String?.cleanedMediaText(): String? =
    this?.trim()?.takeUnless { it.isEmpty() || it == UNKNOWN_MARKER }
