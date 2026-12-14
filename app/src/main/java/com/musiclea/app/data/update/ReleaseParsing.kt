package com.musiclea.app.data.update

import com.musiclea.app.domain.update.AvailableUpdate
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

/** The releases page, which answers "which version is published?" with a redirect. */
internal const val GITHUB_RELEASES_LATEST_PAGE =
    "https://github.com/YourNelvi/MusicLea/releases/latest"

/** The release the API answers with, when there is news worth an API call. */
internal const val GITHUB_RELEASES_LATEST_URL =
    "https://api.github.com/repos/YourNelvi/MusicLea/releases/latest"

/** Where the user is sent when the release itself does not publish a page. */
internal const val FALLBACK_RELEASE_URL = GITHUB_RELEASES_LATEST_PAGE

/** The subset of the GitHub release payload the update check needs. */
internal data class LatestRelease(
    val versionName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkSizeBytes: Long?,
    val apkUrl: String?,
    val apkDigest: String?,
    val apkName: String?,
)

/** The numeric part of a version, which is the only part the app compares. */
internal data class Semver(val major: Int, val minor: Int, val patch: Int)

/**
 * Reads `major.minor.patch` from a tag or version name.
 *
 * A leading `v` is accepted, and a prerelease or build suffix is ignored: the app only compares
 * the numeric release line. Anything that is not a number in the first three segments is not a
 * version this app can reason about.
 */
internal fun parseSemver(value: String): Semver? {
    val cleaned = value.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
        .trim()

    if (cleaned.isEmpty()) return null

    val parts = cleaned.split('.')
    if (parts.size !in 1..3) return null

    val numbers = parts.map { part ->
        val number = part.toIntOrNull() ?: return null
        if (number < 0) return null
        number
    }

    return Semver(
        major = numbers.getOrElse(0) { 0 },
        minor = numbers.getOrElse(1) { 0 },
        patch = numbers.getOrElse(2) { 0 },
    )
}

/** True only when [latest] is a strictly newer numeric version than [current]. */
internal fun isNewerVersion(latest: String, current: String): Boolean {
    val latestVersion = parseSemver(latest) ?: return false
    val currentVersion = parseSemver(current) ?: return false

    return when {
        latestVersion.major != currentVersion.major ->
            latestVersion.major > currentVersion.major

        latestVersion.minor != currentVersion.minor ->
            latestVersion.minor > currentVersion.minor

        else ->
            latestVersion.patch > currentVersion.patch
    }
}

/**
 * Reads the version out of the redirect the releases page answers with.
 *
 * `https://github.com/owner/repo/releases/latest` answers with a 302 to
 * `.../releases/tag/v1.2.0`, so the published version is in the last path segment. An empty answer
 * means there is nothing published to point at.
 */
internal fun versionFromReleaseRedirect(location: String?): String {
    val target = location?.substringAfterLast("/releases/tag/", "")?.trim().orEmpty()
    if (target.isEmpty()) return ""
    return target.removePrefix("v").removePrefix("V").trim()
}

/**
 * Turns the release body into text the notice can show.
 *
 * GitHub writes changelogs in markdown; a dialog is not a markdown renderer. Heading markers and
 * code fences would be read as noise, so they are removed.
 */
internal fun cleanReleaseNotes(body: String): String {
    val cleaned = body
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .lineSequence()
        .joinToString("\n") { line ->
            line
                .replace(Regex("^\\s{0,3}#{1,6}\\s*"), "")
                .replace(Regex("\\*\\*(.+?)\\*\\*")) { it.groupValues[1] }
                .replace(Regex("__(.+?)__")) { it.groupValues[1] }
                .replace("`", "")
        }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    return cleaned.ifBlank { "No release notes." }
}

/** Decimal megabytes, matching how APK sizes are usually quoted. */
internal fun formatApkSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    if (bytes <= 0L) return ""

    val formatter = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    return "${formatter.format(bytes / 1_000_000.0)} MB"
}

/**
 * Whether the notice is still worth showing for the release that was found.
 *
 * The automatic check runs on every launch, so a user who dismissed the notice with "Later" would
 * be greeted by the same dialog every time they open the app. The dismissal is remembered for
 * that version only: a newer release is news again, and a manual check always shows it, because
 * that is the user asking for it.
 */
internal fun shouldShowUpdate(
    releaseVersion: String,
    currentVersion: String,
    dismissedVersion: String?,
    manual: Boolean,
): Boolean {
    if (!isNewerVersion(releaseVersion, currentVersion)) return false
    if (manual) return true
    return dismissedVersion != releaseVersion
}

/**
 * Parses the subset of `GET /releases/latest` this app needs.
 *
 * The APK data is taken from the first Android package asset. A release with no APK is still
 * valid: its page can be opened, it just has nothing to download.
 *
 * The digest is normalized here, so the rest of the app only ever sees a plain hex hash or
 * nothing at all. A digest in another format is dropped instead of being passed along to a
 * comparison that could never succeed.
 *
 * The parser runs against the platform's JSON reader, so it is exercised by the instrumented test
 * rather than by a JVM test: on the JVM the Android JSON classes are stubs that answer nothing.
 */
internal fun parseLatestRelease(json: String): LatestRelease? {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return null

    val tagName = (root.opt("tag_name") as? String)?.trim().orEmpty()
    val versionName = tagName.removePrefix("v").removePrefix("V").trim()
    if (versionName.isEmpty()) return null

    val releaseUrl = (root.opt("html_url") as? String)?.trim()
        ?.takeUnless { it.isEmpty() }
        ?: FALLBACK_RELEASE_URL

    val apkAsset = root.optJSONArray("assets")?.let(::selectApkAsset)
    val apkSizeBytes = apkAsset?.optLong("size", 0L)?.takeIf { it > 0L }

    return LatestRelease(
        versionName = versionName,
        releaseNotes = cleanReleaseNotes((root.opt("body") as? String).orEmpty()),
        releaseUrl = releaseUrl,
        apkSizeBytes = apkSizeBytes,
        apkUrl = apkAsset?.optString("browser_download_url")?.trim()
            ?.takeIf { it.isNotEmpty() },
        apkDigest = apkAsset?.optString("digest")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::parseSha256Digest),
        apkName = apkAsset?.optString("name")?.trim()?.takeIf { it.isNotEmpty() },
    )
}

/** Turns the parsed release into what the rest of the app works with. */
internal fun LatestRelease.toAvailableUpdate(): AvailableUpdate = AvailableUpdate(
    versionName = versionName,
    releaseNotes = releaseNotes,
    releaseUrl = releaseUrl,
    apkSizeBytes = apkSizeBytes,
    apkUrl = apkUrl,
    apkDigest = apkDigest,
    apkName = apkName,
)

/** The first asset that is an Android package, either by its type or by its name. */
private fun selectApkAsset(assets: JSONArray): JSONObject? {
    for (index in 0 until assets.length()) {
        val asset = assets.optJSONObject(index) ?: continue
        val contentType = asset.optString("content_type")
        val name = asset.optString("name")

        if (contentType == "application/vnd.android.package-archive" ||
            name.endsWith(".apk", ignoreCase = true)
        ) {
            return asset
        }
    }
    return null
}
