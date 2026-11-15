package com.musiclea.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MusicLeaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun `migration from version 1 keeps the scanned library`() {
        helper.createDatabase(TEST_DATABASE, 1).apply {
            execSQL(
                "INSERT INTO tracks (id, title, artist, album, durationMs, uri) " +
                    "VALUES (7, 'Song', 'Artist', 'Album', 1000, 'content://track/7')",
            )
            close()
        }

        val database = helper.runMigrationsAndValidate(TEST_DATABASE, 2, true, MIGRATION_1_2)

        database.query("SELECT title, artist FROM tracks WHERE id = 7").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Song", cursor.getString(0))
            assertEquals("Artist", cursor.getString(1))
        }
        database.close()
    }

    @Test
    @Throws(IOException::class)
    fun `migration from version 1 creates the downloads table`() {
        helper.createDatabase(DOWNLOADS_DATABASE, 1).close()

        val database = helper.runMigrationsAndValidate(
            DOWNLOADS_DATABASE,
            2,
            true,
            MIGRATION_1_2,
        )

        database.query("SELECT COUNT(*) FROM downloads").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        database.close()
    }

    private companion object {
        const val TEST_DATABASE = "library-migration-test"
        const val DOWNLOADS_DATABASE = "downloads-migration-test"
    }
}
