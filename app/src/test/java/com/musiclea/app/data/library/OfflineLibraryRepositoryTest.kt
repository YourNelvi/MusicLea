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
        val repository = repositoryWith(listOf(storedTrack(id = 7)))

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
        val repository = repositoryWith(
            listOf(
                storedTrack(id = 2, title = "Zebra"),
                storedTrack(id = 1, title = "Alpha"),
            ),
        )

        val titles = repository.observeTracks().first().map { it.title }

        assertEquals(listOf("Zebra", "Alpha"), titles)
    }

    @Test
    fun `emits an empty list for an empty library`() = runTest {
        val repository = repositoryWith(emptyList())

        val tracks = repository.observeTracks().first()

        assertEquals(emptyList<String>(), tracks.map { it.title })
    }

    @Test
    fun `refresh stores what the scanner reports`() = runTest {
        val dao = FakeTrackDao(emptyList())
        val repository = OfflineLibraryRepository(
            dao,
            LibraryScanner { listOf(storedTrack(id = 3, title = "Scanned")) },
        )

        repository.refresh()

        assertEquals(listOf("Scanned"), dao.current.map { it.title })
    }

    @Test
    fun `refresh drops tracks the device no longer reports`() = runTest {
        val dao = FakeTrackDao(listOf(storedTrack(id = 99, title = "Removed")))
        val repository = OfflineLibraryRepository(
            dao,
            LibraryScanner { listOf(storedTrack(id = 1, title = "Kept")) },
        )

        repository.refresh()

        assertEquals(listOf("Kept"), dao.current.map { it.title })
    }

    @Test
    fun `refresh empties the library when the device reports nothing`() = runTest {
        val dao = FakeTrackDao(listOf(storedTrack(id = 1)))
        val repository = OfflineLibraryRepository(dao, LibraryScanner { emptyList() })

        repository.refresh()

        assertEquals(emptyList<TrackEntity>(), dao.current)
    }

    @Test
    fun `a failing scan leaves the stored library untouched`() = runTest {
        val dao = FakeTrackDao(listOf(storedTrack(id = 1), storedTrack(id = 2)))
        val repository = OfflineLibraryRepository(dao, LibraryScanner { error("unreadable") })

        runCatching { repository.refresh() }

        assertEquals(listOf(1L, 2L), dao.current.map { it.id })
    }
}

private fun repositoryWith(tracks: List<TrackEntity>): OfflineLibraryRepository =
    OfflineLibraryRepository(FakeTrackDao(tracks), LibraryScanner { emptyList() })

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
) : TrackDao() {
    private val tracks = MutableStateFlow(initial)

    val current: List<TrackEntity> get() = tracks.value

    override fun observeAll(): Flow<List<TrackEntity>> = tracks

    /**
     * Mirrors the real table: an upsert merges by primary key, it never replaces the contents.
     * A fake that overwrote the list would hide a repository that forgets to delete first.
     */
    override suspend fun upsertAll(tracks: List<TrackEntity>) {
        val merged = this.tracks.value.associateBy { it.id }.toMutableMap()
        tracks.forEach { entity -> merged[entity.id] = entity }
        this.tracks.value = merged.values.toList()
    }

    override suspend fun deleteAll() {
        tracks.value = emptyList()
    }
}
