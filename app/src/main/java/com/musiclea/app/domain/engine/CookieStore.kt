package com.musiclea.app.domain.engine

import java.io.File

/**
 * The cookies the user supplies so the engine can read pages that ask for a session.
 *
 * A source answers an anonymous request with an age check or a bot check. A cookie jar exported
 * from a browser turns that request into one the source already trusts, so the same link that
 * failed now downloads.
 *
 * Every service owns its own jar. The jar is a credential: it is kept in the app's private
 * storage, it is never bundled with the app, and only the engine on this device reads it.
 */
interface CookieStore {

    /**
     * The file the engine has to read for [id], or null when that service has no usable jar.
     *
     * A service without a jar never falls back to another service's cookies: the request stays
     * anonymous instead.
     */
    fun file(id: CookieStoreId): File?

    /** How many cookies the stored file for [id] holds, zero when there are none. */
    fun count(id: CookieStoreId): Int

    /** What the store currently holds for [id], including whether the jar parses. */
    fun status(id: CookieStoreId): CookieStoreStatus

    /** Replaces whatever [id] holds with [text], telling what happened to it. */
    fun import(id: CookieStoreId, text: String?): CookieImport

    /** Forgets the stored cookies of [id] only. Returns whether no jar remains. */
    fun clear(id: CookieStoreId): Boolean
}

/** What an import attempt did with the text it was given. */
sealed interface CookieImport {

    /** The jar was stored and holds [count] cookies the engine can read. */
    data class Imported(val count: Int) : CookieImport

    /**
     * The text is not a Netscape cookie jar.
     *
     * It is rejected here, and not at download time, because the engine fails every download
     * with an error the user cannot connect to the file they picked.
     */
    data object NotNetscape : CookieImport

    /** Nothing was handed over: the file was empty or could not be read. */
    data object Empty : CookieImport

    /** The app could not write the file. */
    data class Failed(val reason: String) : CookieImport
}
