package com.concertwhiz.app

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.data.local.db.ArtistDao
import com.concertwhiz.app.data.local.db.ArtistEntity
import com.concertwhiz.app.data.local.db.MonthlyListeningDao
import com.concertwhiz.app.data.local.db.MonthlyListeningEntity
import com.concertwhiz.app.data.local.db.SongDao
import com.concertwhiz.app.data.local.db.SongEntity
import com.concertwhiz.app.data.remote.artwork.ItunesArtworkApi
import com.concertwhiz.app.data.remote.artwork.ItunesSearchResponse
import com.concertwhiz.app.data.remote.lastfm.LastFmApi
import com.concertwhiz.app.data.remote.lastfm.LastFmRecentTracksResponse
import com.concertwhiz.app.data.remote.lastfm.LastFmSimilarArtistsResponse
import com.concertwhiz.app.data.remote.lastfm.LastFmTopArtistsResponse
import com.concertwhiz.app.data.remote.mock.MockConcertProvider
import com.concertwhiz.app.data.repository.ArtistRepositoryImpl
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import com.concertwhiz.app.domain.model.SongProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistBulkImportDeduplicationTest {

    private class FakeArtistDao : ArtistDao {
        val items = LinkedHashMap<String, ArtistEntity>()
        private var nextId = 1L

        override fun observeAll(): Flow<List<ArtistEntity>> = MutableStateFlow(items.values.toList())
        override fun observeFollowed(): Flow<List<ArtistEntity>> = MutableStateFlow(items.values.toList())
        override fun observeSimilar(): Flow<List<ArtistEntity>> = MutableStateFlow(emptyList())
        override suspend fun count(): Int = items.size
        override suspend fun findByNormalizedName(normalizedName: String): ArtistEntity? = items[normalizedName]
        override suspend fun findMissingArtwork(limit: Int): List<ArtistEntity> = emptyList()
        override suspend fun findMissingGenres(limit: Int): List<ArtistEntity> = emptyList()
        override suspend fun updateImageUrl(artistId: Long, imageUrl: String) {
            val found = items.values.firstOrNull { it.id == artistId } ?: return
            items[found.normalizedName] = found.copy(imageUrl = imageUrl)
        }
        override suspend fun updateGenresCsv(artistId: Long, genresCsv: String) = Unit
        override suspend fun upsert(entity: ArtistEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items[entity.normalizedName] = entity.copy(id = id)
            return id
        }
        override suspend fun insertAllIgnore(entities: List<ArtistEntity>) = Unit
        override suspend fun updatePinned(artistId: Long, pinned: Boolean) = Unit
        override suspend fun deleteById(artistId: Long) = Unit
    }

    private class FakeSongDao : SongDao {
        val items = LinkedHashMap<String, SongEntity>()
        private var nextId = 1L

        override fun observeAll(): Flow<List<SongEntity>> = MutableStateFlow(items.values.toList())
        override suspend fun findMissingArtwork(limit: Int): List<SongEntity> = emptyList()
        override suspend fun findByNormalizedKey(normalizedKey: String): SongEntity? = items[normalizedKey]
        override suspend fun upsert(entity: SongEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items[entity.normalizedKey] = entity.copy(id = id)
            return id
        }
        override suspend fun updateArtwork(songId: Long, artworkUrl: String) = Unit
        override suspend fun deleteById(songId: Long) = Unit
    }

    private class FakeMonthlyListeningDao : MonthlyListeningDao {
        val items = LinkedHashMap<String, MonthlyListeningEntity>()
        private var nextId = 1L

        override fun observeAll(): Flow<List<MonthlyListeningEntity>> =
            MutableStateFlow(items.values.toList())

        override suspend fun findByKey(
            yearMonth: String,
            itemType: String,
            normalizedKey: String
        ): MonthlyListeningEntity? = items["$yearMonth|$itemType|$normalizedKey"]

        override suspend fun upsert(entity: MonthlyListeningEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            val key = "${entity.yearMonth}|${entity.itemType}|${entity.normalizedKey}"
            items[key] = entity.copy(id = id)
            return id
        }
    }

    private val dummyItunes = object : ItunesArtworkApi {
        override suspend fun searchArtwork(term: String, media: String, entity: String, limit: Int): ItunesSearchResponse =
            ItunesSearchResponse()
    }

    private val dummyLastFm = object : LastFmApi {
        override suspend fun getTopArtists(method: String, username: String, apiKey: String, period: String, limit: Int, format: String): LastFmTopArtistsResponse =
            LastFmTopArtistsResponse()
        override suspend fun getRecentTracks(method: String, username: String, apiKey: String, limit: Int, format: String): LastFmRecentTracksResponse =
            LastFmRecentTracksResponse()
        override suspend fun getSimilarArtists(method: String, artistName: String, apiKey: String, limit: Int, format: String): LastFmSimilarArtistsResponse =
            LastFmSimilarArtistsResponse()
    }

    @Test
    fun `importing the same Takeout artists and songs multiple times does not double count`() = runTest {
        val artistDao = FakeArtistDao()
        val songDao = FakeSongDao()
        val monthlyDao = FakeMonthlyListeningDao()
        val repo = ArtistRepositoryImpl(
            artistDao = artistDao,
            songDao = songDao,
            monthlyListeningDao = monthlyDao,
            itunesArtworkApi = dummyItunes,
            lastFmApi = dummyLastFm,
            apiKeyProvider = ApiKeyProvider(),
            mockConcertProvider = MockConcertProvider()
        )

        val artists = listOf(
            ArtistProfile(name = "Tame Impala", playCount = 42, affinityWeight = 1.0f, source = ArtistSource.YOUTUBE_TAKEOUT)
        )
        val songs = listOf(
            SongProfile(title = "Mind Mischief", artistName = "Tame Impala", playCount = 12, source = ArtistSource.YOUTUBE_TAKEOUT)
        )

        // First import
        val firstArtists = repo.bulkImportArtists(artists)
        val firstSongs = repo.bulkImportSongs(songs)
        assertEquals(1, firstArtists.added)
        assertEquals(0, firstArtists.skipped)
        assertEquals(1, firstSongs.added)
        assertEquals(42, artistDao.findByNormalizedName("tameimpala")?.playCount)
        assertEquals(12, songDao.findByNormalizedKey("tameimpala|mindmischief")?.playCount)

        // Second import of exact same file -> zero changes, zero double counting
        val secondArtists = repo.bulkImportArtists(artists)
        val secondSongs = repo.bulkImportSongs(songs)
        assertEquals(0, secondArtists.added)
        assertEquals(0, secondArtists.updated)
        assertEquals(1, secondArtists.skipped)
        assertEquals(0, secondSongs.added)
        assertEquals(0, secondSongs.updated)
        assertEquals(1, secondSongs.skipped)
        assertEquals(42, artistDao.findByNormalizedName("tameimpala")?.playCount)
        assertEquals(12, songDao.findByNormalizedKey("tameimpala|mindmischief")?.playCount)

        // Newer export with higher counts -> updates to new max without adding to old count
        val newerArtists = repo.bulkImportArtists(listOf(artists.first().copy(playCount = 50)))
        assertEquals(0, newerArtists.added)
        assertEquals(1, newerArtists.updated)
        assertEquals(50, artistDao.findByNormalizedName("tameimpala")?.playCount)

        // Monthly timeline records also deduplicate via maxOf on re-import
        val monthly = listOf(
            MonthlyListeningRecord(
                yearMonth = "2026-12",
                itemType = ListeningItemType.ARTIST,
                normalizedKey = "tameimpala",
                displayName = "Tame Impala",
                artistName = "Tame Impala",
                playCount = 15
            )
        )
        val m1 = repo.bulkImportMonthlyListening(monthly)
        val m2 = repo.bulkImportMonthlyListening(monthly)
        assertEquals(1, m1.added)
        assertEquals(0, m2.added)
        assertEquals(0, m2.updated)
        assertEquals(1, m2.skipped)
        assertEquals(15, monthlyDao.findByKey("2026-12", "ARTIST", "tameimpala")?.playCount)
    }
}
