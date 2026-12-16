package com.musiclea.app.ui.home

/**
 * The first http or https link inside text shared from another app.
 *
 * Other apps share more than the link: a title, a sentence, a couple of hashtags. The link is the
 * first token that starts with http:// or https://; trailing punctuation that belongs to the
 * sentence is not part of it. Text without such a link answers null, so a share that only holds
 * words never fills the field with something the engine cannot read, and other schemes such as
 * file: or javascript: are never picked up.
 */
internal fun extractSharedLink(text: String?): String? {
    val raw = text?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val match = SHARED_URL.find(raw)?.value ?: return null
    val link = match.trimEnd { it in TRAILING_PUNCTUATION }
    return link.takeIf { it.substringAfter("://", missingDelimiterValue = "").isNotBlank() }
}

private val SHARED_URL = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

/** Punctuation a sentence puts right after a link. */
private const val TRAILING_PUNCTUATION = ".,;:!?)]}'\"»”’"
