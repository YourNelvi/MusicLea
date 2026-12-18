package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackDao
import com.musiclea.app.data.local.TrackEntity
import com.musiclea.app.data.local.VideoDao
import com.musiclea.app.data.local.VideoEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineLibraryRepositoryTest {

    @Test
    fun `maps every stored track field to the domain model`() = runTest {
        val repository = repositoryWith(tracks = listOf(storedTrack(id = 7)))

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
            tracks = listOf(
                storedTrack(id = 2, title = "Zebra"),
                storedTrack(id = 1, title = "Alpha"),
            ),
        )

        val titles = repository.observeTracks().first().map { it.title }

        assertEquals(listOf("Zebra", "Alpha"), titles)
    }

    @Test
    fun `emits an empty list for an empty library`() = runTest {
        val repository = repositoryWith(tracks = emptyList())

        val tracks = repository.observeTracks().first()

        assertEquals(emptyList<String>(), tracks.map { it.title })
    }

    @Test
    fun `maps every stored video field to the domain model`() = runTest {
        val repository = repositoryWith(videos = listOf(storedVideo(id = 9)))

        val video = repository.observeVideos().first().single()

        assertEquals(9L, video.id)
        assertEquals("Clip", video.title)
        assertEquals("Channel", video.artist)
        assertEquals(120_000L, video.durationMs)
        assertEquals(1920, video.width)
        assertEquals(1080, video.height)
        assertEquals("content://video/9", video.uri)
        assertEquals(9_000L, video.sizeBytes)
        assertEquals(1_700_000_000_000L, video.dateAddedMs)
    }

    @Test
    fun `refresh stores the audio the scanner reports`() = runTest {
        val trackDao = FakeTrackDao(emptyList())
        val repository = repositoryWith(
            trackDao = trackDao,
            scanner = FakeScanner(audio = listOf(storedTrack(id = 3, title = "Scanned"))),
        )

        repository.refresh(audio = true, video = false)

        assertEquals(listOf("Scanned"), trackDao.current.map { it.title })
    }

    @Test
    fun `refresh stores the videos the scanner reports`() = runTest {
        val videoDao = FakeVideoDao(emptyList())
        val repository = repositoryWith(
            videoDao = videoDao,
            scanner = FakeScanner(video = listOf(storedVideo(id = 4, title = "Scanned clip"))),
        )

        repository.refresh(audio = false, video = true)

        assertEquals(listOf("Scanned clip"), videoDao.current.map { it.title })
    }

    @Test
    fun `refresh drops tracks the device no longer reports`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 99, title = "Removed")))
        val repository = repositoryWith(
            trackDao = trackDao,
            scanner = FakeScanner(audio = listOf(storedTrack(id = 1, title = "Kept"))),
        )

        repository.refresh(audio = true, video = false)

        assertEquals(listOf("Kept"), trackDao.current.map { it.title })
    }

    @Test
    fun `refresh empties the library when the device reports nothing`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 1)))
        val repository = repositoryWith(trackDao = trackDao, scanner = FakeScanner(audio = emptyList()))

        repository.refresh(audio = true, video = false)

        assertEquals(emptyList<TrackEntity>(), trackDao.current)
    }

    @Test
    fun `a refresh that read only audio leaves the stored videos alone`() = runTest {
        val videoDao = FakeVideoDao(listOf(storedVideo(id = 5)))
        val repository = repositoryWith(videoDao = videoDao, scanner = FakeScanner(video = emptyList()))

        repository.refresh(audio = true, video = false)

        assertEquals(listOf(5L), videoDao.current.map { it.id })
    }

    @Test
    fun `a refresh that read only video leaves the stored tracks alone`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 6)))
        val repository = repositoryWith(trackDao = trackDao, scanner = FakeScanner(audio = emptyList()))

        repository.refresh(audio = false, video = true)

        assertEquals(listOf(6L), trackDao.current.map { it.id })
    }

    @Test
    fun `a failing scan leaves the stored library untouched`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 1), storedTrack(id = 2)))
        val repository = repositoryWith(
            trackDao = trackDao,
            scanner = FakeScanner(failure = IllegalStateException("unreadable")),
        )

        runCatching { repository.refresh(audio = true, video = true) }

        assertEquals(listOf(1L, 2L), trackDao.current.map { it.id })
    }

    @Test
    fun `a failing video scan leaves the tracks that were already read untouched`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 1)))
        val videoDao = FakeVideoDao(listOf(storedVideo(id = 2)))
        val repository = repositoryWith(
            trackDao = trackDao,
            videoDao = videoDao,
            scanner = FakeScanner(
                audio = listOf(storedTrack(id = 9, title = "New")),
                failureOnVideo = IllegalStateException("unreadable"),
            ),
        )

        runCatching { repository.refresh(audio = true, video = true) }

        assertEquals(listOf(1L), trackDao.current.map { it.id })
        assertEquals(listOf(2L), videoDao.current.map { it.id })
    }

    @Test
    fun `removing a track deletes only that row and leaves the videos alone`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 1), storedTrack(id = 2)))
        val videoDao = FakeVideoDao(listOf(storedVideo(id = 5)))
        val repository = repositoryWith(trackDao = trackDao, videoDao = videoDao)

        repository.removeTrack(1L)

        assertEquals(listOf(2L), trackDao.current.map { it.id })
        assertEquals(listOf(5L), videoDao.current.map { it.id })
    }

    @Test
    fun `removing a video deletes only that row and leaves the tracks alone`() = runTest {
        val trackDao = FakeTrackDao(listOf(storedTrack(id = 1)))
        val videoDao = FakeVideoDao(listOf(storedVideo(id = 5), storedVideo(id = 6)))
        val repository = repositoryWith(trackDao = trackDao, videoDao = videoDao)

        repository.removeVideo(5L)

        assertEquals(listOf(6L), videoDao.current.map { it.id })
        assertEquals(listOf(1L), trackDao.current.map { it.id })
    }
}

private fun repositoryWith(
    tracks: List<TrackEntity> = emptyList(),
    videos: List<VideoEntity> = emptyList(),
    trackDao: FakeTrackDao = FakeTrackDao(tracks),
    videoDao: FakeVideoDao = FakeVideoDao(videos),
    scanner: FakeScanner = FakeScanner(),
): OfflineLibraryRepository =
    OfflineLibraryRepository(trackDao, videoDao, scanner)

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

private fun storedVideo(
    id: Long,
    title: String = "Clip",
): VideoEntity = VideoEntity(
    id = id,
    title = title,
    artist = "Channel",
    durationMs = 120_000L,
    width = 1920,
    height = 1080,
    uri = "content://video/$id",
    sizeBytes = 9_000L,
    dateAddedMs = 1_700_000_000_000L,
)

private class FakeScanner(
    private val audio: List<TrackEntity> = emptyList(),
    private val video: List<VideoEntity> = emptyList(),
    private val failure: Throwable? = null,
    private val failureOnVideo: Throwable? = null,
) : LibraryScanner {

    override suspend fun scanAudio(): List<TrackEntity> {
        failure?.let { throw it }
        return audio
    }

    override suspend fun scanVideos(): List<VideoEntity> {
        failure?.let { throw it }
        failureOnVideo?.let { throw it }
        return video
    }
}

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

    override suspend fun deleteById(id: Long) {
        tracks.value = tracks.value.filterNot { it.id == id }
    }
}

private class FakeVideoDao(
    initial: List<VideoEntity>,
) : VideoDao() {
    private val videos = MutableStateFlow(initial)

    val current: List<VideoEntity> get() = videos.value

    override fun observeAll(): Flow<List<VideoEntity>> = videos

    override suspend fun upsertAll(videos: List<VideoEntity>) {
        val merged = this.videos.value.associateBy { it.id }.toMutableMap()
        videos.forEach { entity -> merged[entity.id] = entity }
        this.videos.value = merged.values.toList()
    }

    override suspend fun deleteAll() {
        videos.value = emptyList()
    }

    override suspend fun deleteById(id: Long) {
        videos.value = videos.value.filterNot { it.id == id }
    }
}
