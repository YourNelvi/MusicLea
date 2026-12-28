package com.musiclea.app.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class ResultTallyTest {

    @Test
    fun `single completed reports song detail`() {
        val tally = ResultTally().withCompleted("ALUMBRE · OPUS 142 kbps")
        assertEquals("Descarga completada", tally.headline())
        assertEquals("ALUMBRE · OPUS 142 kbps", tally.detail())
    }

    @Test
    fun `single failed reports failure detail`() {
        val tally = ResultTally().withFailed("Song — Sin conexión")
        assertEquals("Error en la descarga", tally.headline())
        assertEquals("Song — Sin conexión", tally.detail())
    }

    @Test
    fun `multiple completed shows count summary`() {
        val tally = ResultTally()
            .withCompleted("A")
            .withCompleted("B")
            .withCompleted("C")
        assertEquals("3 descargas completadas", tally.headline())
        assertEquals("3 completadas", tally.detail())
    }

    @Test
    fun `mixed batch shows both counts`() {
        val tally = ResultTally()
            .withCompleted("A")
            .withCompleted("B")
            .withFailed("C — Error")
        assertEquals("Descargas terminadas", tally.headline())
        assertEquals("2 completadas · 1 con error", tally.detail())
    }
}
