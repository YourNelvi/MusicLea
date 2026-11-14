package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackDao
import com.musiclea.app.data.local.TrackEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineLibraryRepositoryTest {

    @Test
    fun `maps every stored field to the domain model`() = runTest {
        val repository = OfflineLibraryRepository(FakeTrackDao(listOf(storedTrack(id = 7))))

        val track = repository.observeTracks().first().single()

        assertEquals(7L, track.id)
        assertEquals("Title", track.title)
        assertEquals("Artist", track.artist)
        assertEquals("Album", track.album)
        assertEquals(180_000L, track.durationMs)
        assertEquals("content://track/7", track.uri)
    }

    @Test
    fun `preserves the order emitted by the dao`() = runTest {
        val dao = FakeTrackDao(
            listOf(
                storedTrack(id = 2, title = "Zebra"),
                storedTrack(id = 1, title = "Alpha"),
            ),
        )
        val repository = OfflineLibraryRepository(dao)

        val titles = repository.observeTracks().first().map { it.title }

        assertEquals(listOf("Zebra", "Alpha"), titles)
    }

    @Test
    fun `emits an empty list for an empty library`() = runTest {
        val repository = OfflineLibraryRepository(FakeTrackDao(emptyList()))

        val tracks = repository.observeTracks().first()

        assertEquals(emptyList<String>(), tracks.map { it.title })
    }
}

private fun storedTrack(
    id: Long,
    title: String = "Title",
): TrackEntity = TrackEntity(
    id = id,
    title = title,
    artist = "Artist",
    album = "Album",
    durationMs = 180_000L,
    uri = "content://track/$id",
)

private class FakeTrackDao(
    initial: List<TrackEntity>,
) : TrackDao {
    private val tracks = MutableStateFlow(initial)

    override fun observeAll(): Flow<List<TrackEntity>> = tracks

    override suspend fun upsertAll(tracks: List<TrackEntity>) {
        this.tracks.value = tracks
    }
}
