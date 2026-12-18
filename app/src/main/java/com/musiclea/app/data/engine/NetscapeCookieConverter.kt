package com.musiclea.app.data.engine

/**
 * Converts raw `Cookie` header strings (as returned by Android's `CookieManager.getCookie`)
 * into a Netscape HTTP Cookie File (`cookies.txt`) that `yt-dlp` and [FileCookieStore] accept.
 */
object NetscapeCookieConverter {

    private const val HEADER = "# Netscape HTTP Cookie File"
    private const val ONE_YEAR_SECONDS = 365L * 24L * 60L * 60L

    /**
     * Parses one or more `Cookie` header strings into `(name, value)` pairs.
     * Later headers override earlier ones with the same cookie name.
     */
    fun parseCookieHeaders(headers: Iterable<String?>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (header in headers) {
            if (header.isNullOrBlank()) continue
            for (part in header.split(';')) {
                val trimmed = part.trim()
                val eqIndex = trimmed.indexOf('=')
                if (eqIndex <= 0) continue
                val name = trimmed.substring(0, eqIndex).trim()
                val value = trimmed.substring(eqIndex + 1).trim()
                if (name.isEmpty() || containsControlChars(name) || containsControlChars(value)) {
                    continue
                }
                result[name] = value
            }
        }
        return result
    }

    /**
     * Returns true when every name in [requiredNames] is present with a non-blank value.
     */
    fun hasRequiredCookies(headers: Iterable<String?>, requiredNames: Set<String>): Boolean {
        if (requiredNames.isEmpty()) return false
        val parsed = parseCookieHeaders(headers)
        return requiredNames.all { required -> !parsed[required].isNullOrBlank() }
    }

    /**
     * Formats [headers] for [domain] as a Netscape cookie jar, or returns null if no valid
     * cookies were found.
     */
    fun toNetscapeJar(
        domain: String,
        headers: Iterable<String?>,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
    ): String? {
        val normalizedDomain = domain.trim()
        if (normalizedDomain.isEmpty()) return null
        val cookies = parseCookieHeaders(headers)
        if (cookies.isEmpty()) return null

        val includeSubdomains = if (normalizedDomain.startsWith(".")) "TRUE" else "FALSE"
        val expiry = (nowEpochSeconds + ONE_YEAR_SECONDS).toString()

        return buildString {
            append(HEADER)
            append('\n')
            for ((name, value) in cookies) {
                append(normalizedDomain)
                append('\t')
                append(includeSubdomains)
                append('\t')
                append('/')
                append('\t')
                append("TRUE")
                append('\t')
                append(expiry)
                append('\t')
                append(name)
                append('\t')
                append(value)
                append('\n')
            }
        }
    }

    private fun containsControlChars(value: String): Boolean =
        value.any { it == '\t' || it == '\r' || it == '\n' }
}
