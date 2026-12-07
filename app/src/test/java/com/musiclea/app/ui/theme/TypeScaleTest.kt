package com.musiclea.app.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The type scale of the Dark Studio Glass system.
 *
 * Technical data has to sit in a monospace face so digits do not jump while they update, and titles
 * carry tight tracking. Both are invisible to a behavioural test, so they are pinned here.
 */
class TypeScaleTest {

    @Test
    fun `technical metadata is monospace`() {
        assertEquals(FontFamily.Monospace, Typography.labelSmall.fontFamily)
    }

    @Test
    fun `headline tracking stays tight`() {
        assertEquals((-0.5).sp, Typography.headlineMedium.letterSpacing)
    }

    @Test
    fun `title weight stays marked`() {
        assertEquals(androidx.compose.ui.text.font.FontWeight.SemiBold, Typography.titleMedium.fontWeight)
    }
}
