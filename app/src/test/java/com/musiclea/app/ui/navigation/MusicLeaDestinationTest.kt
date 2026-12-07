package com.musiclea.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLeaDestinationTest {

    @Test
    fun `exposes the three tabs in dock order`() {
        val routes = MusicLeaDestination.entries.map { it.route }

        assertEquals(listOf("home", "downloads", "library"), routes)
    }

    @Test
    fun `starts on home`() {
        assertEquals(MusicLeaDestination.Home, MusicLeaDestination.entries.first())
    }

    @Test
    fun `routes are unique`() {
        val routes = MusicLeaDestination.entries.map { it.route }

        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `settings is reached without a tab`() {
        assertTrue(MusicLeaDestination.entries.none { it.route == SETTINGS_ROUTE })
    }
}
