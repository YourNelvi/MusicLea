package com.musiclea.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pins the behaviour that only a real SQLite database can prove: the ordering comes from the
 * query, not from the caller, and replacing the library is a snapshot.
 */
@RunWith(AndroidJUnit4::class)
class TrackDaoTest {

    private lateinit var database: MusicLeaDatabase
    private lateinit var dao: TrackDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MusicLeaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.trackDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observesTitlesInCaseInsensitiveAlphabeticalOrder() = runBlocking {
        dao.upsertAll(
            listOf(
                entity(id = 1, title = "banana"),
                entity(id = 2, title = "Apple"),
                entity(id = 3, title = "cherry"),
                entity(id = 4, title = "Apricot"),
                entity(id = 5, title = "mango"),
                entity(id = 6, title = "Nectarine"),
            ),
        )

        val titles = dao.observeAll().first().map { it.title }

        // Under plain BINARY collation Nectarine would sort before banana and mango after
        // Nectarine, so this fixture fails if COLLATE NOCASE is ever dropped from the query.
        assertEquals(
            listOf("Apple", "Apricot", "banana", "cherry", "mango", "Nectarine"),
            titles,
        )
    }

    @Test
    fun replaceAllDropsTracksTheDeviceNoLongerReports() = runBlocking {
        dao.upsertAll(listOf(entity(id = 1), entity(id = 2)))

        dao.replaceAll(listOf(entity(id = 2), entity(id = 3)))

        assertEquals(listOf(2L, 3L), dao.observeAll().first().map { it.id }.sorted())
    }

    @Test
    fun replaceAllLeavesNoDuplicates() = runBlocking {
        val tracks = listOf(entity(id = 1), entity(id = 2))

        dao.replaceAll(tracks)
        dao.replaceAll(tracks)

        assertEquals(2, dao.observeAll().first().size)
    }

    @Test
    fun replaceAllFillsTheAlbumIdOfATrackStoredWithoutOne() = runBlocking {
        dao.replaceAll(listOf(entity(id = 1, albumId = null)))

        dao.replaceAll(listOf(entity(id = 1, albumId = 42L)))

        // A migration leaves the column empty on every stored row; the next scan is what fills it.
        // That only holds while replaceAll deletes the old rows instead of merging into them.
        assertEquals(42L, dao.observeAll().first().single().albumId)
    }
}

private fun entity(
    id: Long,
    title: String = "Title $id",
    albumId: Long? = null,
) = TrackEntity(
    id = id,
    title = title,
    artist = "Artist",
    album = "Album",
    durationMs = 1_000L,
    uri = "content://track/$id",
    albumId = albumId,
)
