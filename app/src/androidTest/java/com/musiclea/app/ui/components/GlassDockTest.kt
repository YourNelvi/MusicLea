package com.musiclea.app.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.navigation.MusicLeaDestination
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Draws the dock itself, so the three places, the badge and the tap are checked where the user
 * meets them instead of only through the navigation graph.
 */
@RunWith(AndroidJUnit4::class)
class GlassDockTest {

    companion object {
        /** The rule starts `runTest` in its own `apply`, before any `@Before`. */
        @JvmStatic
        @BeforeClass
        fun letRunTestStartOnThisDevice() {
            seedCoroutinesTestExceptionCollector()
        }
    }

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun offersTheThreePlacesWithoutTextLabels() {
        show()

        MusicLeaDestination.entries.forEach { destination ->
            compose.onNodeWithContentDescription(destination.label).assertIsDisplayed()
        }
        MusicLeaDestination.entries.forEach { destination ->
            compose.onAllNodesWithText(destination.label).assertCountEquals(0)
        }
    }

    @Test
    fun showsTheActiveCountWhileSomethingIsRunning() {
        show(activeDownloads = 2)

        compose.onNodeWithText("2").assertIsDisplayed()
    }

    @Test
    fun carriesNoBadgeWhenNothingIsRunning() {
        show(activeDownloads = 0)

        compose.onAllNodesWithText("0").assertCountEquals(0)
    }

    @Test
    fun reportsThePlaceThatWasTapped() {
        var tapped: MusicLeaDestination? = null
        show(onSelect = { tapped = it })

        compose.onNodeWithContentDescription("Downloads").performClick()

        assertEquals(MusicLeaDestination.Downloads, tapped)
    }

    private fun show(
        selectedRoute: String = MusicLeaDestination.Home.route,
        activeDownloads: Int = 0,
        onSelect: (MusicLeaDestination) -> Unit = {},
    ) {
        compose.setContent {
            MusicLeaTheme(darkTheme = true) {
                GlassDock(
                    selectedRoute = selectedRoute,
                    activeDownloads = activeDownloads,
                    onSelect = onSelect,
                )
            }
        }
    }
}
