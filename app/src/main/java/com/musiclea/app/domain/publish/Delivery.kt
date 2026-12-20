package com.musiclea.app.domain.publish

import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.OutputType

/**
 * The name and the folder a finished download gets in the shared collection.
 *
 * The publisher only writes what it is handed, so what a file is called — and where it rests —
 * can be decided and tested without a device.
 */

/** The folder every audio delivery lives under, whatever the layout adds below it. */
const val COLLECTION_ROOT = "Music/SoundReel"

/** The folder every video delivery lives under: the movies collection, never the music one. */
const val VIDEO_COLLECTION_ROOT = "Movies/SoundReel"

/**
 * The name of the published file.
 *
 * The track number is padded so a folder view sorts a playlist correctly, and a source that
 * reports no number falls back to the title alone instead of inventing one.
 *
 * A title may hold characters a file name cannot, so they are replaced instead of letting the
 * provider fail the whole insert.
 */
fun deliveryName(
    pattern: NamePattern,
    title: String,
    artist: String?,
    trackNumber: Int?,
    extension: String,
): String {
    val named = sanitize(title).ifEmpty { UNKNOWN_TITLE }
    val credited = sanitize(artist.orEmpty())
    val base = when (pattern) {
        NamePattern.TITLE_ARTIST -> if (credited.isEmpty()) named else "$named - $credited"
        NamePattern.INDEX_TITLE -> trackNumber
            ?.takeIf { it > 0 }
            ?.let { number -> "${number.toString().padStart(2, '0')} - $named" }
            ?: named
        NamePattern.TITLE -> named
    }
    val suffix = extension.takeIf { it.isNotBlank() }?.let { ".$it" } ?: ""
    return base + suffix
}

/**
 * The folder the collection should hold the file in.
 *
 * A layout only adds a level the source actually filled: an artist it never named is not a folder
 * called "Unknown", it is no folder at all. The folder always ends in a separator, which is what
 * the provider expects, and collapses to the flat one when a level is missing.
 *
 * The medium decides the collection: audio rests under the music folder and video under the
 * movies one, because the provider refuses a path that does not belong to the collection it is
 * asked to write to.
 */
fun deliveryFolder(
    layout: FolderLayout,
    artist: String?,
    album: String?,
    playlist: String?,
    outputType: OutputType = OutputType.AUDIO,
    customRoot: String? = null,
): String {
    val levels = when (layout) {
        FolderLayout.FLAT -> emptyList()
        FolderLayout.ARTIST -> listOfNotNull(pathSegment(artist))
        FolderLayout.ARTIST_ALBUM -> listOfNotNull(pathSegment(artist), pathSegment(album))
        FolderLayout.PLAYLIST -> listOfNotNull(pathSegment(playlist))
    }
    val defaultRoot = when (outputType) {
        OutputType.AUDIO -> COLLECTION_ROOT
        OutputType.VIDEO -> VIDEO_COLLECTION_ROOT
    }
    val root = customRoot
        ?.trim()
        ?.trim('/')
        ?.takeIf { it.isNotEmpty() }
        ?: defaultRoot
    return (listOf(root) + levels).joinToString("/") + "/"
}

/**
 * Extracts a MediaStore-compatible relative path (e.g. `Music/MySongs`) from a SAF tree URI,
 * or returns null if the URI does not point to primary shared storage.
 */
fun relativePathFromTreeUri(treeUri: String): String? {
    val decoded = runCatching { java.net.URLDecoder.decode(treeUri, "UTF-8") }.getOrNull() ?: return null
    val marker = "/tree/primary:"
    val index = decoded.indexOf(marker)
    if (index < 0) return null
    return decoded.substring(index + marker.length)
        .trim()
        .trim('/')
        .takeIf { it.isNotEmpty() }
}

fun isValidMediaFolder(path: String, outputType: OutputType): Boolean {
    val normalized = path.trim().trim('/')
    val top = normalized.substringBefore('/').lowercase()
    return when (outputType) {
        OutputType.AUDIO -> top == "music" || top == "download"
        OutputType.VIDEO -> top == "movies" || top == "dcim" || top == "download"
    }
}

/** Clears the characters a file name cannot hold, and the padding around them. */
private fun sanitize(value: String): String = value.replace(ILLEGAL_CHARACTERS, "_").trim()

/**
 * One folder level, or nothing when the value cannot name a folder.
 *
 * A level made only of dots or dashes is refused: the provider would either reject the path or
 * read it as a way out of the music collection.
 */
private fun pathSegment(value: String?): String? {
    val cleaned = sanitize(value.orEmpty()).trimEnd('.', ' ')
    return cleaned.takeIf { it.any(Char::isLetterOrDigit) }
}

private const val UNKNOWN_TITLE = "Unknown"
private val ILLEGAL_CHARACTERS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
