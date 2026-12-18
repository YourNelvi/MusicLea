package com.musiclea.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Readability of the Dark Studio Glass palette.
 *
 * A palette can be beautiful and unreadable at the same time, and no behavioural test notices. The
 * WCAG ratios are pinned here so a future hex change cannot silently dim the text.
 */
class ThemeContrastTest {

    @Test
    fun `dark body text clears the WCAG AA ratio`() {
        assertRatioAtLeast(4.5, OnSurfaceDark, SurfaceDark)
        assertRatioAtLeast(4.5, OnBackgroundDark, BackgroundDark)
        assertRatioAtLeast(4.5, OnSurfaceVariantDark, SurfaceDark)
    }

    @Test
    fun `dark accent labels clear the large-text ratio`() {
        assertRatioAtLeast(3.0, OnPrimaryDark, PrimaryDark)
        assertRatioAtLeast(3.0, OnSecondaryDark, SecondaryDark)
        assertRatioAtLeast(3.0, OnTertiaryDark, TertiaryDark)
    }

    @Test
    fun `light body text clears the WCAG AA ratio`() {
        assertRatioAtLeast(4.5, OnSurfaceLight, SurfaceLight)
        assertRatioAtLeast(4.5, OnSurfaceVariantLight, SurfaceLight)
    }

    @Test
    fun `light accent labels clear the large-text ratio`() {
        assertRatioAtLeast(3.0, OnPrimaryLight, PrimaryLight)
        assertRatioAtLeast(3.0, OnSecondaryLight, SecondaryLight)
        assertRatioAtLeast(3.0, OnTertiaryLight, TertiaryLight)
    }

    private fun assertRatioAtLeast(minimum: Double, foreground: Color, background: Color) {
        assertEquals(
            "contrast of $foreground on $background",
            true,
            contrastRatio(foreground, background) >= minimum,
        )
    }

    /** WCAG 2.1 relative-luminance ratio. */
    private fun contrastRatio(a: Color, b: Color): Double {
        val first = a.luminance().toDouble()
        val second = b.luminance().toDouble()
        val lighter = max(first, second)
        val darker = min(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
