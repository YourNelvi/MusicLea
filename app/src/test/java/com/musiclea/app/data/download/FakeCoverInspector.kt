package com.musiclea.app.data.download

import com.musiclea.app.domain.media.CoverInspector
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/** A cover check that answers from a flag instead of opening the file. */
class FakeCoverInspector(var hasCover: Boolean = true) : CoverInspector {

    /** Every file it was asked about, so a test can prove the check ran. */
    val inspected = mutableListOf<File>()

    /**
     * When set, the check waits for it.
     *
     * The check opens the produced file, which takes time; a test that holds it can look at the
     * row while the app is still working on that file.
     */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun hasEmbeddedCover(file: File): Boolean {
        inspected += file
        gate?.await()
        return hasCover
    }
}
