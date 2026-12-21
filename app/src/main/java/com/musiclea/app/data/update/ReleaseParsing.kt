package com.musiclea.app.data.update

import android.os.Build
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

/**
 * A version the app can reason about.
 *
 * The prerelease identifiers are kept because SemVer says they decide: `1.2.0-beta.2` is newer
 * than `1.2.0-beta.1` and older than `1.2.0`.
 */
internal data class Semver(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = emptyList(),
)

/**
 * Reads `major.minor.patch[-prerelease][+build]` from a tag or version name.
 *
 * A leading `v` is accepted. The prerelease identifiers are kept, and the build suffix is
 * ignored, as SemVer says. Anything that is not a number in the first three segments is not a
 * version this app can reason about.
 */
internal fun parseSemver(value: String): Semver? {
    val trimmed = value.trim()
        .removePrefix("v")
        .removePrefix("V")
        .trim()

    if (trimmed.isEmpty()) return null

    val withoutBuild = trimmed.substringBefore('+')
    val numeric = withoutBuild.substringBefore('-')

    val parts = numeric.split('.')
    if (parts.size !in 1..3) return null

    val numbers = parts.map { part ->
        val number = part.trim().toIntOrNull() ?: return null
        if (number < 0) return null
        number
    }

    val identifiers = if (withoutBuild.contains('-')) {
        withoutBuild.substringAfter('-').split('.').also { list ->
            if (list.any { it.isEmpty() }) return null
        }
    } else {
        emptyList()
    }

    return Semver(
        major = numbers.getOrElse(0) { 0 },
        minor = numbers.getOrElse(1) { 0 },
        patch = numbers.getOrElse(2) { 0 },
        prerelease = identifiers,
    )
}

/** True only when [latest] is strictly newer than [current] by SemVer precedence. */
internal fun isNewerVersion(latest: String, current: String): Boolean {
    val latestVersion = parseSemver(latest) ?: return false
    val currentVersion = parseSemver(current) ?: return false

    return compareVersions(latestVersion, currentVersion) > 0
}

/** Orders two versions: the numeric line first, then the prerelease identifiers. */
private fun compareVersions(left: Semver, right: Semver): Int {
    if (left.major != right.major) return left.major.compareTo(right.major)
    if (left.minor != right.minor) return left.minor.compareTo(right.minor)
    if (left.patch != right.patch) return left.patch.compareTo(right.patch)
    return comparePrerelease(left.prerelease, right.prerelease)
}

/**
 * Orders two prerelease suffixes by the SemVer rule: field by field, a numeric field below an
 * alphanumeric one, numeric fields compared as numbers, and the longer list wins when every
 * shared field is equal.
 */
private fun comparePrerelease(left: List<String>, right: List<String>): Int {
    // A release sits above the prerelease that leads to it.
    if (left.isEmpty()) return if (right.isEmpty()) 0 else 1
    if (right.isEmpty()) return -1

    for (index in 0 until minOf(left.size, right.size)) {
        val result = compareIdentifier(left[index], right[index])
        if (result != 0) return result
    }
    return left.size.compareTo(right.size)
}

/** Orders two prerelease fields: numeric below alphanumeric, numbers by value, the rest by text. */
private fun compareIdentifier(left: String, right: String): Int {
    val leftIsNumber = left.isNotEmpty() && left.all { it.isDigit() }
    val rightIsNumber = right.isNotEmpty() && right.all { it.isDigit() }

    return when {
        leftIsNumber && rightIsNumber -> left.toBigInteger().compareTo(right.toBigInteger())
        leftIsNumber -> -1
        rightIsNumber -> 1
        else -> left.compareTo(right)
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

    return cleaned.ifBlank { "Sin notas de la versión." }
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
internal fun parseLatestRelease(
    json: String,
    supportedAbis: List<String> = defaultSupportedAbis(),
): LatestRelease? {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return null

    val tagName = (root.opt("tag_name") as? String)?.trim().orEmpty()
    val versionName = tagName.removePrefix("v").removePrefix("V").trim()
    if (versionName.isEmpty()) return null

    val releaseUrl = (root.opt("html_url") as? String)?.trim()
        ?.takeUnless { it.isEmpty() }
        ?: FALLBACK_RELEASE_URL

    val apkAsset = root.optJSONArray("assets")?.let { selectApkAsset(it, supportedAbis) }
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

/** Picks the APK asset matching the device's preferred ABI, falling back to universal. */
private fun selectApkAsset(assets: JSONArray, supportedAbis: List<String>): JSONObject? {
    val apkAssets = buildList {
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val contentType = asset.optString("content_type")
            val name = asset.optString("name")
            if (contentType == "application/vnd.android.package-archive" ||
                name.endsWith(".apk", ignoreCase = true)
            ) {
                add(asset)
            }
        }
    }
    if (apkAssets.isEmpty()) return null

    val chosenIndex = selectApkIndex(
        names = apkAssets.map { it.optString("name") },
        supportedAbis = supportedAbis,
    )
    return chosenIndex?.let { apkAssets[it] } ?: apkAssets.first()
}

/**
 * Selects the best APK index for [supportedAbis]:
 * 1. Exact ABI match in device preference order (e.g. `arm64-v8a`, then `armeabi-v7a`).
 * 2. A universal APK (name contains `universal`).
 * 3. First APK that is not clearly tied to a different ABI.
 * 4. First APK as a last resort.
 */
internal fun selectApkIndex(names: List<String>, supportedAbis: List<String>): Int? {
    if (names.isEmpty()) return null

    for (abi in supportedAbis) {
        val needle = abi.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) continue
        val match = names.indexOfFirst { it.lowercase(Locale.ROOT).contains(needle) }
        if (match >= 0) return match
    }

    val universal = names.indexOfFirst { it.lowercase(Locale.ROOT).contains("universal") }
    if (universal >= 0) return universal

    val generic = names.indexOfFirst { name ->
        val lower = name.lowercase(Locale.ROOT)
        KNOWN_ABIS.none { lower.contains(it) }
    }
    if (generic >= 0) return generic

    return 0
}

private fun defaultSupportedAbis(): List<String> =
    runCatching { Build.SUPPORTED_ABIS?.toList() }.getOrNull().orEmpty()

private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
