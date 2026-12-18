package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadErrorCode

/**
 * Reads what the engine said and names what it means.
 *
 * yt-dlp reports a failure as a line of English that changes with every source, so the app
 * cannot read it directly. The classifier turns the line into one of the codes the rest of the
 * app understands, and the code carries the sentence the user reads.
 *
 * A failure that says a session is needed is the only one that changes with what the user
 * configured: with an imported jar in place the session is the thing that is wrong, without one
 * the session is the thing that is missing.
 */
internal fun classifyEngineFailure(text: String, sessionConfigured: Boolean): DownloadErrorCode {
    val reason = text.lowercase()
    return when {
        reason.contains("sign in") -> sessionProblem(sessionConfigured)
        reason.contains("login required") ->
            if (sessionConfigured) DownloadErrorCode.AUTH_EXPIRED else DownloadErrorCode.LOGIN_REQUIRED
        reason.contains("please log in") || reason.contains("log in to") ->
            if (sessionConfigured) DownloadErrorCode.AUTH_EXPIRED else DownloadErrorCode.LOGIN_REQUIRED
        reason.contains("empty media response") ||
            reason.contains("checkpoint_required") ||
            reason.contains("challenge_required") ||
            reason.contains("not logged in") -> sessionProblem(sessionConfigured)
        reason.contains("requires authentication") -> sessionProblem(sessionConfigured)
        reason.contains("--cookies") -> sessionProblem(sessionConfigured)
        reason.contains("http error 401") || reason.contains("unauthorized") -> DownloadErrorCode.AUTH_INVALID
        reason.contains("http error 403") || reason.contains("forbidden") -> sessionProblem(sessionConfigured)
        reason.contains("confirm your age") || reason.contains("age-restricted") ->
            sessionProblem(sessionConfigured)
        reason.contains("requested format") && reason.contains("not available") ->
            DownloadErrorCode.FORMAT_UNAVAILABLE
        reason.contains("this video is private") || reason.contains("private video") ->
            DownloadErrorCode.PRIVATE_OR_UNAVAILABLE
        reason.contains("members-only") || reason.contains("members only") ->
            DownloadErrorCode.PRIVATE_OR_UNAVAILABLE
        reason.contains("video unavailable") || reason.contains("video has been removed") ->
            DownloadErrorCode.PRIVATE_OR_UNAVAILABLE
        reason.contains("isn't available") || reason.contains("is not available") ->
            DownloadErrorCode.PRIVATE_OR_UNAVAILABLE
        reason.contains("unsupported url") -> DownloadErrorCode.UNSUPPORTED_SITE
        reason.contains("invalid url") -> DownloadErrorCode.INVALID_URL
        reason.contains("no space left") -> DownloadErrorCode.INSUFFICIENT_SPACE
        reason.contains("permission denied") -> DownloadErrorCode.STORAGE_PERMISSION
        reason.contains("http error 429") || reason.contains("too many requests") ->
            DownloadErrorCode.NETWORK_ERROR
        reason.contains("timed out") || reason.contains("connection refused") ||
            reason.contains("network is unreachable") || reason.contains("getaddrinfo failed") ||
            reason.contains("temporary failure in name resolution") ||
            reason.contains("unable to download webpage") -> DownloadErrorCode.NETWORK_ERROR
        reason.contains("ffmpeg") -> DownloadErrorCode.FFMPEG_FAILED
        else -> DownloadErrorCode.EXTRACTION_FAILED
    }
}

/**
 * A failure the user's own session answers.
 *
 * With a jar already imported the session is the thing that is wrong, so the app says the
 * session may have expired; without one, the session is the thing that is missing.
 */
private fun sessionProblem(sessionConfigured: Boolean): DownloadErrorCode =
    if (sessionConfigured) DownloadErrorCode.AUTH_EXPIRED else DownloadErrorCode.AUTH_REQUIRED

/**
 * Turns an engine failure into the failure the app shows.
 *
 * The user reads the code's sentence. The engine's own line stays in [DownloadEngineException.detail]
 * for a technical reading, and the original error stays as the cause, so nothing is lost and
 * nothing private is put in front of the user.
 */
internal fun engineFailure(error: Throwable, sessionConfigured: Boolean): DownloadEngineException {
    val code = classifyEngineFailure(error.message.orEmpty(), sessionConfigured)
    return DownloadEngineException(
        message = code.message,
        cause = error,
        code = code,
        detail = describe(error),
    )
}
