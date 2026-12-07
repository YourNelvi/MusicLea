package com.musiclea.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Dark Studio Glass identity.
 *
 * A wrong hex is invisible to every behavioural test, so the spec values are pinned here instead of
 * trusted to review. The dark palette is normative; the light palette is a derived variant that
 * keeps the same accent family on light surfaces.
 */
class PaletteTest {

    @Test
    fun `dark base and text follow the spec`() {
        assertEquals(Color(0xFF07080B), BackgroundDark)
        assertEquals(Color(0xFF07080B), SurfaceDark)
        assertEquals(Color(0xFFF8FAFC), OnSurfaceDark)
        assertEquals(Color(0xFF94A3B8), OnSurfaceVariantDark)
        assertEquals(Color(0xFF475569), OutlineDark)
    }

    @Test
    fun `dark accents stay electric with dark text on the primary`() {
        assertEquals(Color(0xFFB8FF3B), PrimaryDark)
        assertEquals(Color(0xFF07080B), OnPrimaryDark)
        assertEquals(Color(0xFF3B82F6), SecondaryDark)
        assertEquals(Color(0xFF8B5CF6), TertiaryDark)
    }

    @Test
    fun `dark glass surfaces sit above the obsidian base`() {
        assertEquals(Color(0xFF141821), SurfaceVariantDark)
        assertEquals(Color(0xFF141821), SurfaceContainerHighDark)
        assertEquals(Color(0xFF1A1F28), SurfaceContainerHighestDark)
    }

    @Test
    fun `light scheme keeps the same accent family`() {
        assertEquals(Color(0xFF4C7A00), PrimaryLight)
        assertEquals(Color(0xFFF8FAFC), BackgroundLight)
        assertEquals(Color(0xFF07080B), OnSurfaceLight)
    }
}
