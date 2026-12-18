package com.musiclea.app.ui.home

/**
 * The first http or https link inside text shared from another app.
 *
 * Other apps share more than the link: a title, a sentence, HTML markup, or a couple of hashtags.
 * The link is the first token that starts with http:// or https://; trailing punctuation that
 * belongs to the sentence is not part of it. Text without such a link answers null, so a share
 * that only holds words never fills the field with something the engine cannot read, and other
 * schemes such as file: or javascript: are never picked up.
 */
internal fun extractSharedLink(text: CharSequence?): String? {
    val raw = text?.toString()?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val match = SHARED_URL.find(raw)?.value ?: return null
    val link = match.trimEnd { it in TRAILING_PUNCTUATION }
    return link.takeIf { it.substringAfter("://", missingDelimiterValue = "").isNotBlank() }
}

/**
 * Returns the first http or https link found across all text fields a sharing app may populate
 * (plain text, HTML text, subject, clip data, or data URI).
 */
internal fun extractSharedLinkFromCandidates(candidates: Iterable<CharSequence?>): String? =
    candidates.firstNotNullOfOrNull(::extractSharedLink)

/**
 * Whether an incoming share MIME type carries text that may contain a link.
 *
 * Social apps commonly send `text/plain`, `text/plain; charset=utf-8`, or `text/html`.
 */
internal fun isTextShareMimeType(mimeType: String?): Boolean {
    val normalized = mimeType?.trim()?.lowercase() ?: return true
    return normalized.startsWith("text/")
}

private val SHARED_URL = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

/** Punctuation a sentence puts right after a link. */
private const val TRAILING_PUNCTUATION = ".,;:!?)]}'\"»”’"
