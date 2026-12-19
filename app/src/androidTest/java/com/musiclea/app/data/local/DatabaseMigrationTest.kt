package com.musiclea.app.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.domain.model.DownloadState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Proves the upgrade an installed copy of the app actually goes through.
 *
 * Each test writes a database the way an older version left it on disk, then lets Room open that
 * file with the migrations registered. That is the exact path an app takes when it updates, so a
 * migration that only works in isolation cannot pass here.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun `the upgrade keeps the scanned library`() {
        writeVersionOneDatabase(KEEPS_DATABASE, withTrack = true)

        val database = openLatest(KEEPS_DATABASE)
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

        val database = openLatest(ADDS_DATABASE)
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
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version two gains the album column empty`() {
        writeVersionTwoDatabase(ALBUM_DATABASE)

        val database = openLatest(ALBUM_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT title, albumId FROM tracks WHERE id = 7")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Song", cursor.getString(0))
                    // The next scan fills it; until then the row keeps its music mark.
                    assertTrue(cursor.isNull(1))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version three gains the warning column empty`() {
        writeVersionThreeDatabase(WARNING_DATABASE)

        val database = openLatest(WARNING_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT warning FROM downloads WHERE id = 'download-1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // Nothing was verified before this version, so the column starts empty.
                    assertTrue(cursor.isNull(0))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version four gains the medium column with the audio mark`() {
        writeVersionFourDatabase(MEDIUM_DATABASE)

        val database = openLatest(MEDIUM_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT outputType FROM downloads WHERE id = 'download-1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // Every attempt made before this version downloaded sound, so the row keeps
                    // meaning what it meant then.
                    assertEquals("AUDIO", cursor.getString(0))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version five gains an empty video library`() {
        writeVersionFiveDatabase(VIDEOS_DATABASE)

        val database = openLatest(VIDEOS_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT COUNT(*) FROM videos")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // Nothing was scanned before this version, and a video is not a song that
                    // could be copied over from the audio table.
                    assertEquals(0, cursor.getInt(0))
                }
            // The existing rows of both other tables survive the upgrade untouched.
            database.openHelper.writableDatabase
                .query("SELECT title FROM tracks WHERE id = 7")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Song", cursor.getString(0))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version six gains the size and date columns at zero`() {
        writeVersionSixDatabase(COLUMNS_DATABASE)

        val database = openLatest(COLUMNS_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT sizeBytes, dateAddedMs FROM tracks WHERE id = 7")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // Nothing was measured before this version, so the row says nothing yet
                    // instead of claiming a size of negative or a date in 1970.
                    assertEquals(0L, cursor.getLong(0))
                    assertEquals(0L, cursor.getLong(1))
                }
            database.openHelper.writableDatabase
                .query("SELECT sizeBytes, dateAddedMs, title FROM videos WHERE id = 8")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0L, cursor.getLong(0))
                    assertEquals(0L, cursor.getLong(1))
                    assertEquals("Clip", cursor.getString(2))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version seven keeps its legacy running row active`() {
        writeVersionSevenDatabase(LEGACY_RUNNING_DATABASE)

        val database = openLatest(LEGACY_RUNNING_DATABASE)
        try {
            // The row was written with the old name of the running state. The upgrade rewrites it
            // in place, so the queue still knows it is an attempt that was running.
            database.openHelper.writableDatabase
                .query("SELECT state FROM downloads WHERE id = 'download-legacy'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("DOWNLOADING", cursor.getString(0))
                }
            assertEquals(
                1,
                runBlocking {
                    database.downloadDao().countActiveForUrl(
                        url = "https://example.com/legacy",
                        states = ACTIVE_STATES,
                    )
                },
            )
            // The recovery the app runs when it opens closes it as failed, the way every other
            // attempt left running by a closed app is closed.
            assertEquals(
                1,
                runBlocking {
                    database.downloadDao().failAllInStates(
                        fromStates = ACTIVE_STATES,
                        state = DownloadState.FAILED,
                        errorMessage = "The app closed before the download finished",
                    )
                },
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun `an installed version seven gains the quality column empty`() {
        writeVersionSevenDatabase(QUALITY_DATABASE)

        val database = openLatest(QUALITY_DATABASE)
        try {
            database.openHelper.writableDatabase
                .query("SELECT qualityLabel FROM downloads WHERE id = 'download-1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // Nothing was recorded about the quality before this version, so the column
                    // starts empty instead of naming a quality the attempt never had.
                    assertTrue(cursor.isNull(0))
                }
            assertEquals(CURRENT_VERSION, readVersion(database))
        } finally {
            database.close()
        }
    }

    private fun readVersion(database: MusicLeaDatabase): Int =
        database.openHelper.writableDatabase
            .query("PRAGMA user_version")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getInt(0)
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

    /** Leaves a database in the shape version 2 shipped, with one scanned track. */
    private fun writeVersionTwoDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_ONE_TRACKS)
            database.execSQL(VERSION_TWO_DOWNLOADS)
            database.execSQL(
                "INSERT INTO tracks (id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            database.version = 2
        }
    }

    /** Leaves a database in the shape version 3 shipped, with one scanned track and one download. */
    private fun writeVersionThreeDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_THREE_TRACKS)
            database.execSQL(VERSION_TWO_DOWNLOADS)
            database.execSQL(
                "INSERT INTO tracks (id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-1', 'https://example.com/song', 'Song', 'COMPLETED', 5, 0)",
            )
            database.version = 3
        }
    }

    /** Leaves a database in the shape version 4 shipped, with one scanned track and one download. */
    private fun writeVersionFourDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_THREE_TRACKS)
            database.execSQL(VERSION_FOUR_DOWNLOADS)
            database.execSQL(
                "INSERT INTO tracks " +
                    "(id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-1', 'https://example.com/song', 'Song', 'COMPLETED', 5, 0)",
            )
            database.version = 4
        }
    }

    /** Leaves a database in the shape version 5 shipped, with one scanned track and one download. */
    private fun writeVersionFiveDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_THREE_TRACKS)
            database.execSQL(VERSION_FIVE_DOWNLOADS)
            database.execSQL(
                "INSERT INTO tracks " +
                    "(id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-1', 'https://example.com/song', 'Song', 'COMPLETED', 5, 0)",
            )
            database.version = 5
        }
    }

    /** Leaves a database in the shape version 6 shipped, with a track, a download and a video. */
    private fun writeVersionSixDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_THREE_TRACKS)
            database.execSQL(VERSION_FIVE_DOWNLOADS)
            database.execSQL(VERSION_SIX_VIDEOS)
            database.execSQL(
                "INSERT INTO tracks " +
                    "(id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-1', 'https://example.com/song', 'Song', 'COMPLETED', 5, 0)",
            )
            database.execSQL(
                "INSERT INTO videos " +
                    "(id, title, artist, durationMs, uri) " +
                    "VALUES (8, 'Clip', 'Channel', 1000, 'content://video/8')",
            )
            database.version = 6
        }
    }

    /**
     * Leaves a database in the shape version 7 shipped, with a track, a download and a video.
     *
     * The two libraries gained their size and date at version 7, so the fixture carries those
     * columns too: it is the table a device really left on disk, not an approximation. One of
     * the downloads still carries the old name of the running state, the way a device that
     * downloaded before the split left it.
     */
    private fun writeVersionSevenDatabase(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(VERSION_SEVEN_TRACKS)
            database.execSQL(VERSION_FIVE_DOWNLOADS)
            database.execSQL(VERSION_SEVEN_VIDEOS)
            database.execSQL(
                "INSERT INTO tracks " +
                    "(id, title, artist, album, durationMs, uri, sizeBytes, dateAddedMs) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7', 5, 0)",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-1', 'https://example.com/song', 'Song', 'COMPLETED', 5, 0)",
            )
            database.execSQL(
                "INSERT INTO downloads " +
                    "(id, sourceUrl, title, state, bytesWritten, createdAt) " +
                    "VALUES ('download-legacy', 'https://example.com/legacy', 'Legacy', " +
                    "'RUNNING', 5, 0)",
            )
            database.execSQL(
                "INSERT INTO videos " +
                    "(id, title, artist, durationMs, uri, sizeBytes, dateAddedMs) " +
                    "VALUES (8, 'Clip', 'Channel', 1000, 'content://video/8', 5, 0)",
            )
            database.version = 7
        }
    }

    /** Opens the file the way the app does on launch, with every migration registered. */
    private fun openLatest(name: String): MusicLeaDatabase =
        Room.databaseBuilder(context, MusicLeaDatabase::class.java, name)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
            )
            .allowMainThreadQueries()
            .build()

    private companion object {
        const val KEEPS_DATABASE = "migration-keeps-test"
        const val ADDS_DATABASE = "migration-adds-test"
        const val ALBUM_DATABASE = "migration-album-test"
        const val WARNING_DATABASE = "migration-warning-test"
        const val MEDIUM_DATABASE = "migration-medium-test"
        const val VIDEOS_DATABASE = "migration-videos-test"
        const val COLUMNS_DATABASE = "migration-columns-test"
        const val LEGACY_RUNNING_DATABASE = "migration-legacy-running-test"
        const val QUALITY_DATABASE = "migration-quality-test"
        const val CURRENT_VERSION = 8

        /** The version 1 schema exactly as Room created it. */
        const val VERSION_ONE_TRACKS =
            "CREATE TABLE IF NOT EXISTS `tracks` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`album` TEXT, `durationMs` INTEGER NOT NULL, `uri` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))"

        /** The version 2 downloads table exactly as Room created it. */
        const val VERSION_TWO_DOWNLOADS =
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                "`id` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, `sourceId` TEXT, " +
                "`title` TEXT NOT NULL, `artist` TEXT, `durationMs` INTEGER, " +
                "`thumbnailUrl` TEXT, `state` TEXT NOT NULL, `bytesWritten` INTEGER NOT NULL, " +
                "`destinationUri` TEXT, `errorMessage` TEXT, `createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"

        /** The version 3 tracks table, which gained `albumId` at the end. */
        const val VERSION_THREE_TRACKS =
            "CREATE TABLE IF NOT EXISTS `tracks` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`album` TEXT, `durationMs` INTEGER NOT NULL, `uri` TEXT NOT NULL, " +
                "`albumId` INTEGER, PRIMARY KEY(`id`))"

        /**
         * The version 4 downloads table, which gained `warning`.
         *
         * The columns keep the order the exported schema 4 has, so the fixture is the table a
         * device really shipped and not an approximation of it.
         */
        const val VERSION_FOUR_DOWNLOADS =
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                "`id` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, `sourceId` TEXT, " +
                "`title` TEXT NOT NULL, `artist` TEXT, `durationMs` INTEGER, " +
                "`thumbnailUrl` TEXT, `state` TEXT NOT NULL, `bytesWritten` INTEGER NOT NULL, " +
                "`destinationUri` TEXT, `errorMessage` TEXT, `warning` TEXT, " +
                "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        /** The version 5 downloads table, which gained `outputType` at the end. */
        const val VERSION_FIVE_DOWNLOADS =
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                "`id` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, `sourceId` TEXT, " +
                "`title` TEXT NOT NULL, `artist` TEXT, `durationMs` INTEGER, " +
                "`thumbnailUrl` TEXT, `state` TEXT NOT NULL, `bytesWritten` INTEGER NOT NULL, " +
                "`destinationUri` TEXT, `errorMessage` TEXT, `createdAt` INTEGER NOT NULL, " +
                "`warning` TEXT, `outputType` TEXT NOT NULL DEFAULT 'AUDIO', PRIMARY KEY(`id`))"

        /** The version 6 videos table, which gained nothing yet after its creation. */
        const val VERSION_SIX_VIDEOS =
            "CREATE TABLE IF NOT EXISTS `videos` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `width` INTEGER, `height` INTEGER, " +
                "`uri` TEXT NOT NULL, PRIMARY KEY(`id`))"

        /** The version 7 tracks table, which gained the size and the date. */
        const val VERSION_SEVEN_TRACKS =
            "CREATE TABLE IF NOT EXISTS `tracks` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`album` TEXT, `durationMs` INTEGER NOT NULL, `uri` TEXT NOT NULL, " +
                "`albumId` INTEGER, `sizeBytes` INTEGER NOT NULL DEFAULT 0, " +
                "`dateAddedMs` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"

        /** The version 7 videos table, which gained the size and the date too. */
        const val VERSION_SEVEN_VIDEOS =
            "CREATE TABLE IF NOT EXISTS `videos` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `width` INTEGER, `height` INTEGER, " +
                "`uri` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL DEFAULT 0, " +
                "`dateAddedMs` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"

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
            // Version 3 to 4 appends the column, so on the upgrade path it sits last.
            "warning",
            // Version 4 to 5 appends the medium of the download, so it follows the warning.
            "outputType",
            // Version 7 to 8 appends the quality the attempt was produced with.
            "qualityLabel",
        )

        /** The states an attempt can still move on from, as the queue reads them. */
        val ACTIVE_STATES = listOf(
            DownloadState.QUEUED,
            DownloadState.INSPECTING,
            DownloadState.DOWNLOADING,
            DownloadState.POST_PROCESSING,
        )
    }
}
