package com.musiclea.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadStateTest {

    @Test
    fun `the states that are still in flight are the four an attempt goes through`() {
        assertEquals(
            listOf(
                DownloadState.QUEUED,
                DownloadState.INSPECTING,
                DownloadState.DOWNLOADING,
                DownloadState.POST_PROCESSING,
            ),
            IN_FLIGHT_STATES,
        )
    }

    @Test
    fun `an attempt that ended is not in flight anymore`() {
        assertEquals(
            emptyList<DownloadState>(),
            IN_FLIGHT_STATES.filter {
                it == DownloadState.COMPLETED ||
                    it == DownloadState.FAILED ||
                    it == DownloadState.CANCELED
            },
        )
    }
}
