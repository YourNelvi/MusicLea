package com.musiclea.app.data.local

import com.musiclea.app.domain.model.DownloadState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The stored name of a state has to stay readable across versions.
 *
 * A row written by an older build says `RUNNING`, a name this version no longer uses: it still
 * has to mean that the file was coming down, so the user sees what happened to the attempt
 * instead of an attempt that looks like it never started.
 */
class DownloadStateConverterTest {

    private val converter = DownloadStateConverter()

    @Test
    fun `the name of a state is what is stored`() {
        DownloadState.entries.forEach { state ->
            assertEquals(state.name, converter.fromState(state))
            assertEquals(state, converter.toState(state.name))
        }
    }

    @Test
    fun `the old running state is read as downloading`() {
        assertEquals(DownloadState.DOWNLOADING, converter.toState("RUNNING"))
    }

    @Test
    fun `an unknown name is read as queued`() {
        assertEquals(DownloadState.QUEUED, converter.toState("SOMETHING_NEW"))
        assertEquals(DownloadState.QUEUED, converter.toState(""))
    }
}
