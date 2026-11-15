package com.musiclea.app.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Proves the upgrade an installed copy of the app actually goes through.
 *
 * The test writes a version 1 database the way version 1 of the app left it on disk, then lets
 * Room open that file with the migration registered. That is the exact path an app takes when it
 * updates, so a migration that only works in isolation cannot pass here.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun `the upgrade keeps the scanned library`() {
        writeVersionOneDatabase(KEEPS_DATABASE, withTrack = true)

        val database = openVersionTwo(KEEPS_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT title, artist FROM tracks WHERE id = 7")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Song", cursor.getString(0))
                    assertEquals("Artist", cursor.getString(1))
                }
        } finally {
            database.close()
        }
    }

    @Test
    fun `the upgrade adds the downloads table`() {
        writeVersionOneDatabase(ADDS_DATABASE, withTrack = false)

        val database = openVersionTwo(ADDS_DATABASE)
        try {
            val columns = database.openHelper.writableDatabase
                .query("PRAGMA table_info(downloads)")
                .use { cursor ->
                    buildList {
                        val nameIndex = cursor.getColumnIndexOrThrow("name")
                        while (cursor.moveToNext()) add(cursor.getString(nameIndex))
                    }
                }

            assertEquals(EXPECTED_DOWNLOAD_COLUMNS, columns)

            database.openHelper.writableDatabase
                .query("PRAGMA user_version")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(2, cursor.getInt(0))
                }
        } finally {
            database.close()
        }
    }

    /**
     * Leaves a database on disk in exactly the shape version 1 shipped, including its version.
     */
    private fun writeVersionOneDatabase(name: String, withTrack: Boolean) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_ONE_TRACKS)
            if (withTrack) {
                database.execSQL(
                    "INSERT INTO tracks (id, title, artist, album, durationMs, uri) " +
                        "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
                )
            }
            database.version = 1
        }
    }

    /** Opens the file the way the app does on launch, with the migration registered. */
    private fun openVersionTwo(name: String): MusicLeaDatabase =
        Room.databaseBuilder(context, MusicLeaDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

    private companion object {
        const val KEEPS_DATABASE = "migration-keeps-test"
        const val ADDS_DATABASE = "migration-adds-test"

        /** The version 1 schema exactly as Room created it. */
        const val VERSION_ONE_TRACKS =
            "CREATE TABLE IF NOT EXISTS `tracks` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`album` TEXT, `durationMs` INTEGER NOT NULL, `uri` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))"

        val EXPECTED_DOWNLOAD_COLUMNS = listOf(
            "id",
            "sourceUrl",
            "sourceId",
            "title",
            "artist",
            "durationMs",
            "thumbnailUrl",
            "state",
            "bytesWritten",
            "destinationUri",
            "errorMessage",
            "createdAt",
        )
    }
}
