package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.CookieStoreStatus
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

    /** The service the last import was aimed at. */
    var lastImportId: CookieStoreId? = null

    var clearCount = 0

    /** The services cleared so far, in call order. */
    val clearedIds = mutableListOf<CookieStoreId>()

    /** Files the engine would read for a service, when a test needs one. */
    val files = mutableMapOf<CookieStoreId, File>()

    private val stored = mutableMapOf<CookieStoreId, Int>()

    override fun file(id: CookieStoreId): File? = files[id]

    override fun count(id: CookieStoreId): Int = stored[id] ?: 0

    override fun status(id: CookieStoreId): CookieStoreStatus =
        CookieStoreStatus(
            storeId = id,
            exists = count(id) > 0,
            importedAtEpochMillis = null,
            byteCount = 0L,
            formatValid = count(id) > 0,
        )

    override fun import(id: CookieStoreId, text: String?): CookieImport {
        importCount++
        lastImportId = id
        val result = importResult ?: CookieImport.Empty
        if (result is CookieImport.Imported) stored[id] = result.count
        return result
    }

    override fun clear(id: CookieStoreId): Boolean {
        clearCount++
        clearedIds += id
        stored[id] = 0
        return true
    }
}
