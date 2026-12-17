package com.musiclea.app.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Pins what survives a relaunch, and what an older stored value becomes. */
@RunWith(AndroidJUnit4::class)
class SharedPreferencesDownloadSettingsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val preferences =
        context.getSharedPreferences("download-settings", Context.MODE_PRIVATE)

    @Before
    fun startFromNothingStored() {
        preferences.edit().clear().commit()
    }

    @Test
    fun `a stored format the picker no longer offers becomes opus`() {
        listOf("MP3", "FLAC").forEach { stored ->
            preferences.edit().putString("format", stored).commit()

            assertEquals(AudioFormat.OPUS, SharedPreferencesDownloadSettings(context).current().format)
        }
    }

    @Test
    fun `the old quality names migrate by meaning`() {
        mapOf("BEST" to AudioQuality.AUTO, "HIGH" to AudioQuality.Q160, "MEDIUM" to AudioQuality.Q96)
            .forEach { (stored, expected) ->
                preferences.edit().putString("quality", stored).commit()

                assertEquals(expected, SharedPreferencesDownloadSettings(context).current().quality)
            }
    }

    @Test
    fun `every choice survives a relaunch`() {
        val chosen = DownloadOptions(
            format = AudioFormat.M4A,
            quality = AudioQuality.Q128,
            askQualityOnPaste = false,
            embedCover = false,
            cropCover = false,
            cleanJunkTags = false,
            cleanTitle = false,
            cleanFileName = true,
            duplicatePolicy = DuplicatePolicy.REPLACE,
            folderLayout = FolderLayout.ARTIST_ALBUM,
            namePattern = NamePattern.INDEX_TITLE,
            downloadSubtitles = false,
        )

        SharedPreferencesDownloadSettings(context).update { chosen }

        assertEquals(chosen, SharedPreferencesDownloadSettings(context).current())
    }
}
