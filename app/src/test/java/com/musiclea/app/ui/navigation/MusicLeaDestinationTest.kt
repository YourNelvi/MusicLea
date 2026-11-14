package com.musiclea.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicLeaDestinationTest {

    @Test
    fun `exposes the four tabs in bar order`() {
        val routes = MusicLeaDestination.entries.map { it.route }

        assertEquals(listOf("home", "library", "downloads", "settings"), routes)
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
}
