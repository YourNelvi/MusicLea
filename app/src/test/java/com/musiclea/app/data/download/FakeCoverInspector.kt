package com.musiclea.app.data.download

import com.musiclea.app.domain.media.CoverInspector
import java.io.File

/** A cover check that answers from a flag instead of opening the file. */
class FakeCoverInspector(var hasCover: Boolean = true) : CoverInspector {

    /** Every file it was asked about, so a test can prove the check ran. */
    val inspected = mutableListOf<File>()

    override suspend fun hasEmbeddedCover(file: File): Boolean {
        inspected += file
        return hasCover
    }
}
