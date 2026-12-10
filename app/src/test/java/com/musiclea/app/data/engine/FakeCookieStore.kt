package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import java.io.File

/**
 * A cookie store that answers from memory, so the settings screen can be driven without a device.
 *
 * A rejected import keeps the jar that was already there, exactly like the real store, because
 * that is the part the screen relies on to show a count that does not lie.
 */
class FakeCookieStore : CookieStore {

    /** What the next import answers with; `Empty` when nothing was decided. */
    var importResult: CookieImport? = null

    var importCount = 0

    var clearCount = 0

    private var stored = 0

    override fun file(): File? = null

    override fun count(): Int = stored

    override fun import(text: String?): CookieImport {
        importCount++
        val result = importResult ?: CookieImport.Empty
        if (result is CookieImport.Imported) stored = result.count
        return result
    }

    override fun clear() {
        clearCount++
        stored = 0
    }
}
