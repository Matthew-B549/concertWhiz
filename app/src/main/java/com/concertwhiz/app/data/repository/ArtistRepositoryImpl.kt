package com.concertwhiz.app.data.repository

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.data.local.db.ArtistDao
import com.concertwhiz.app.data.local.db.ArtistEntity
import com.concertwhiz.app.data.local.db.MonthlyListeningDao
import com.concertwhiz.app.data.local.db.MonthlyListeningEntity
import com.concertwhiz.app.data.local.db.SongDao
import com.concertwhiz.app.data.local.db.SongEntity
import com.concertwhiz.app.data.remote.artwork.ItunesArtworkApi
import com.concertwhiz.app.data.remote.lastfm.LastFmApi
import com.concertwhiz.app.data.remote.mock.MockConcertProvider
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.BulkImportStats
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import com.concertwhiz.app.domain.model.SongProfile
import com.concertwhiz.app.domain.model.normalizeArtistName
import com.concertwhiz.app.domain.model.normalizeSongKey
import com.concertwhiz.app.domain.repository.ArtistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArtistRepositoryImpl @Inject constructor(
    private val artistDao: ArtistDao,
    private val songDao: SongDao,
    private val monthlyListeningDao: MonthlyListeningDao,
    private val itunesArtworkApi: ItunesArtworkApi,
    private val lastFmApi: LastFmApi,
    private val apiKeyProvider: ApiKeyProvider,
    private val mockConcertProvider: MockConcertProvider
) : ArtistRepository {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isBackfillingArtwork = AtomicBoolean(false)

    override fun observeAllArtists(): Flow<List<ArtistProfile>> =
        artistDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeFollowedArtists(): Flow<List<ArtistProfile>> =
        artistDao.observeFollowed().map { list -> list.map { it.toDomain() } }

    override fun observeSimilarArtists(): Flow<List<ArtistProfile>> =
        artistDao.observeSimilar().map { list -> list.map { it.toDomain() } }

    override fun observeAllSongs(): Flow<List<SongProfile>> =
        songDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeMonthlyListening(): Flow<List<MonthlyListeningRecord>> =
        monthlyListeningDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun bulkImportMonthlyListening(
        records: List<MonthlyListeningRecord>
    ): BulkImportStats {
        var added = 0
        var updated = 0
        var skipped = 0
        for (record in records) {
            val existing = monthlyListeningDao.findByKey(
                yearMonth = record.yearMonth,
                itemType = record.itemType.name,
                normalizedKey = record.normalizedKey
            )
            if (existing == null) {
                monthlyListeningDao.upsert(MonthlyListeningEntity.fromDomain(record))
                added++
            } else {
                // Uses maxOf so re-importing the same Takeout file never double-counts any month.
                val merged = existing.copy(
                    playCount = maxOf(existing.playCount, record.playCount),
                    artworkUrl = existing.artworkUrl ?: record.artworkUrl,
                    youtubeVideoId = existing.youtubeVideoId ?: record.youtubeVideoId
                )
                if (merged != existing) {
                    monthlyListeningDao.upsert(merged)
                    updated++
                } else {
                    skipped++
                }
            }
        }
        return BulkImportStats(added = added, updated = updated, skipped = skipped)
    }

    override suspend fun removeSong(songId: Long) {
        songDao.deleteById(songId)
    }

    override suspend fun bulkImportSongs(songs: List<SongProfile>): BulkImportStats {
        var added = 0
        var updated = 0
        var skipped = 0
        for (song in songs) {
            val existing = songDao.findByNormalizedKey(song.normalizedKey)
            if (existing == null) {
                songDao.upsert(SongEntity.fromDomain(song))
                added++
            } else {
                val merged = existing.copy(
                    albumTitle = existing.albumTitle ?: song.albumTitle,
                    artworkUrl = existing.artworkUrl ?: song.artworkUrl,
                    youtubeVideoId = existing.youtubeVideoId ?: song.youtubeVideoId,
                    playCount = maxOf(existing.playCount, song.playCount)
                )
                if (merged != existing) {
                    songDao.upsert(merged)
                    updated++
                } else {
                    skipped++
                }
            }
            // Propagate song thumbnail to the artist if the artist has no image yet
            if (!song.artworkUrl.isNullOrBlank()) {
                val artist = artistDao.findByNormalizedName(normalizeArtistName(song.artistName))
                if (artist != null && artist.imageUrl.isNullOrBlank()) {
                    artistDao.updateImageUrl(artist.id, song.artworkUrl)
                }
            }
        }
        return BulkImportStats(added = added, updated = updated, skipped = skipped)
    }

    override fun startBackgroundArtworkSync() {
        if (!isBackfillingArtwork.compareAndSet(false, true)) return
        backgroundScope.launch {
            try {
                // Fast zero-API pass: copy existing song thumbnails to any artist missing an image
                propagateSongArtworkToArtists()

                val attemptedArtistIds = mutableSetOf<Long>()
                val attemptedGenreArtistIds = mutableSetOf<Long>()
                val attemptedSongIds = mutableSetOf<Long>()
                var consecutiveRateLimits = 0

                while (consecutiveRateLimits < 3) {
                    val missingArtists = artistDao.findMissingArtwork(limit = 20)
                        .filter { it.id !in attemptedArtistIds }
                    val missingGenreArtists = artistDao.findMissingGenres(limit = 20)
                        .filter { it.id !in attemptedGenreArtistIds }
                    val missingSongs = songDao.findMissingArtwork(limit = 20)
                        .filter { it.id !in attemptedSongIds }

                    if (missingArtists.isEmpty() && missingGenreArtists.isEmpty() && missingSongs.isEmpty()) break

                    // Prioritize top artists missing genres or artwork (1 API call fills both!)
                    val artistsToEnrich = (missingGenreArtists + missingArtists).distinctBy { it.id }
                    for (artist in artistsToEnrich) {
                        attemptedArtistIds.add(artist.id)
                        attemptedGenreArtistIds.add(artist.id)
                        when (val outcome = fetchItunesMetadata(artist.name)) {
                            is MetadataOutcome.Found -> {
                                consecutiveRateLimits = 0
                                if (artist.imageUrl.isNullOrBlank() && !outcome.artworkUrl.isNullOrBlank()) {
                                    artistDao.updateImageUrl(artist.id, outcome.artworkUrl)
                                }
                                if (artist.genresCsv.isBlank() && !outcome.genre.isNullOrBlank()) {
                                    artistDao.updateGenresCsv(artist.id, outcome.genre)
                                }
                            }
                            MetadataOutcome.RateLimited -> {
                                consecutiveRateLimits++
                                delay(15_000L * consecutiveRateLimits)
                                if (consecutiveRateLimits >= 3) break
                            }
                            MetadataOutcome.NotFound -> Unit
                        }
                        delay(2_500L)
                    }

                    if (consecutiveRateLimits >= 3) break

                    for (song in missingSongs) {
                        attemptedSongIds.add(song.id)
                        when (val outcome = fetchItunesMetadata("${song.artistName} ${song.title}")) {
                            is MetadataOutcome.Found -> {
                                consecutiveRateLimits = 0
                                if (!outcome.artworkUrl.isNullOrBlank()) {
                                    songDao.updateArtwork(song.id, outcome.artworkUrl)
                                }
                                val artistRow = artistDao.findByNormalizedName(normalizeArtistName(song.artistName))
                                if (artistRow != null) {
                                    if (artistRow.imageUrl.isNullOrBlank() && !outcome.artworkUrl.isNullOrBlank()) {
                                        artistDao.updateImageUrl(artistRow.id, outcome.artworkUrl)
                                    }
                                    if (artistRow.genresCsv.isBlank() && !outcome.genre.isNullOrBlank()) {
                                        artistDao.updateGenresCsv(artistRow.id, outcome.genre)
                                    }
                                }
                            }
                            MetadataOutcome.RateLimited -> {
                                consecutiveRateLimits++
                                delay(15_000L * consecutiveRateLimits)
                                if (consecutiveRateLimits >= 3) break
                            }
                            MetadataOutcome.NotFound -> Unit
                        }
                        delay(2_500L)
                    }
                }
            } finally {
                isBackfillingArtwork.set(false)
            }
        }
    }

    private suspend fun propagateSongArtworkToArtists() {
        val allSongs = songDao.observeAll().first()
        val artworkByNormArtist = allSongs
            .filter { !it.artworkUrl.isNullOrBlank() }
            .associate { normalizeArtistName(it.artistName) to it.artworkUrl!! }

        if (artworkByNormArtist.isEmpty()) return

        val missingArtists = artistDao.findMissingArtwork(limit = 500)
        for (artist in missingArtists) {
            val url = artworkByNormArtist[artist.normalizedName]
            if (!url.isNullOrBlank()) {
                artistDao.updateImageUrl(artist.id, url)
            }
        }
    }

    override suspend fun refreshMissingArtwork(): Int {
        propagateSongArtworkToArtists()
        startBackgroundArtworkSync()
        return 0
    }

    private sealed interface MetadataOutcome {
        data class Found(val artworkUrl: String?, val genre: String?) : MetadataOutcome
        data object RateLimited : MetadataOutcome
        data object NotFound : MetadataOutcome
    }

    private suspend fun fetchItunesMetadata(term: String): MetadataOutcome =
        try {
            val dto = itunesArtworkApi.searchArtwork(term = term).results.firstOrNull()
            val art = dto?.bestArtworkUrl()
            val genre = dto?.cleanGenre()
            if (!art.isNullOrBlank() || !genre.isNullOrBlank()) {
                MetadataOutcome.Found(art, genre)
            } else {
                MetadataOutcome.NotFound
            }
        } catch (ex: HttpException) {
            if (ex.code() == 429 || ex.code() == 403) {
                MetadataOutcome.RateLimited
            } else {
                MetadataOutcome.NotFound
            }
        } catch (_: Exception) {
            MetadataOutcome.NotFound
        }

    private suspend fun fetchItunesThumbnail(term: String): String? =
        (fetchItunesMetadata(term) as? MetadataOutcome.Found)?.artworkUrl

    override suspend fun recordArtistListen(artistName: String, trackTitle: String?) {
        val cleanedArtist = artistName.trim()
        if (cleanedArtist.isBlank()) return

        val norm = normalizeArtistName(cleanedArtist)
        if (norm.isBlank()) return
        val existing = artistDao.findByNormalizedName(norm)
        if (existing == null) {
            artistDao.upsert(
                ArtistEntity.fromDomain(
                    ArtistProfile(
                        name = cleanedArtist,
                        relationship = ArtistRelationship.FOLLOWED,
                        source = ArtistSource.AUTO_TRACKED,
                        playCount = 1,
                        affinityWeight = 0.7f
                    )
                )
            )
        } else {
            val newPlayCount = existing.playCount + 1
            val bumpedWeight = (existing.affinityWeight + 0.03f).coerceAtMost(1.0f)
            artistDao.upsert(
                existing.copy(
                    relationship = ArtistRelationship.FOLLOWED.name,
                    playCount = newPlayCount,
                    affinityWeight = bumpedWeight
                )
            )
        }

        // Record month/year-only listening count (YYYY-MM, never exact timestamps)
        val currentYearMonth = YearMonth.now().toString()
        incrementMonthlyRecord(
            yearMonth = currentYearMonth,
            itemType = ListeningItemType.ARTIST,
            normalizedKey = norm,
            displayName = cleanedArtist,
            artistName = cleanedArtist,
            artworkUrl = existing?.imageUrl
        )

        val cleanedTitle = trackTitle?.trim().orEmpty()
        if (cleanedTitle.isNotBlank()) {
            val songKey = normalizeSongKey(cleanedArtist, cleanedTitle)
            val existingSong = songDao.findByNormalizedKey(songKey)
            var resolvedArt = existingSong?.artworkUrl
            if (existingSong == null) {
                val meta = fetchItunesMetadata("$cleanedArtist $cleanedTitle") as? MetadataOutcome.Found
                val art = meta?.artworkUrl
                resolvedArt = art
                songDao.upsert(
                    SongEntity.fromDomain(
                        SongProfile(
                            title = cleanedTitle,
                            artistName = cleanedArtist,
                            playCount = 1,
                            source = ArtistSource.AUTO_TRACKED,
                            artworkUrl = art
                        )
                    )
                )
                val artistRow = artistDao.findByNormalizedName(norm)
                if (artistRow != null) {
                    if (artistRow.imageUrl.isNullOrBlank() && !art.isNullOrBlank()) {
                        artistDao.updateImageUrl(artistRow.id, art)
                    }
                    if (artistRow.genresCsv.isBlank() && !meta?.genre.isNullOrBlank()) {
                        artistDao.updateGenresCsv(artistRow.id, meta!!.genre!!)
                    }
                }
            } else {
                songDao.upsert(existingSong.copy(playCount = existingSong.playCount + 1))
            }
            incrementMonthlyRecord(
                yearMonth = currentYearMonth,
                itemType = ListeningItemType.SONG,
                normalizedKey = songKey,
                displayName = cleanedTitle,
                artistName = cleanedArtist,
                artworkUrl = resolvedArt
            )
        }
    }

    private suspend fun incrementMonthlyRecord(
        yearMonth: String,
        itemType: ListeningItemType,
        normalizedKey: String,
        displayName: String,
        artistName: String,
        artworkUrl: String?
    ) {
        val existing = monthlyListeningDao.findByKey(yearMonth, itemType.name, normalizedKey)
        if (existing == null) {
            monthlyListeningDao.upsert(
                MonthlyListeningEntity(
                    yearMonth = yearMonth,
                    itemType = itemType.name,
                    normalizedKey = normalizedKey,
                    displayName = displayName,
                    artistName = artistName,
                    playCount = 1,
                    artworkUrl = artworkUrl
                )
            )
        } else {
            monthlyListeningDao.upsert(
                existing.copy(
                    playCount = existing.playCount + 1,
                    artworkUrl = existing.artworkUrl ?: artworkUrl
                )
            )
        }
    }

    override suspend fun addManualArtist(name: String, genres: List<String>, isPinned: Boolean) {
        val norm = normalizeArtistName(name)
        val existing = artistDao.findByNormalizedName(norm)
        val entity = if (existing != null) {
            existing.copy(
                name = name.trim(),
                relationship = ArtistRelationship.FOLLOWED.name,
                isPinned = isPinned || existing.isPinned,
                genresCsv = (existing.genresCsv.split("|") + genres)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("|")
            )
        } else {
            ArtistEntity.fromDomain(
                ArtistProfile(
                    name = name.trim(),
                    relationship = ArtistRelationship.FOLLOWED,
                    source = ArtistSource.MANUAL,
                    isPinned = isPinned,
                    genres = genres
                )
            )
        }
        artistDao.upsert(entity)
    }

    override suspend fun togglePin(artistId: Long, pinned: Boolean) {
        artistDao.updatePinned(artistId, pinned)
    }

    override suspend fun removeArtist(artistId: Long) {
        artistDao.deleteById(artistId)
    }

    override suspend fun bulkImportArtists(artists: List<ArtistProfile>): BulkImportStats {
        var added = 0
        var updated = 0
        var skipped = 0
        for (artist in artists) {
            val existing = artistDao.findByNormalizedName(artist.normalizedName)
            if (existing == null) {
                artistDao.upsert(ArtistEntity.fromDomain(artist))
                added++
            } else {
                // Preserve pinned status & upgrade SIMILAR -> FOLLOWED when imported as a favorite.
                // Uses maxOf for playCount/affinityWeight so re-importing never double-counts.
                val upgradedRelationship = if (artist.relationship == ArtistRelationship.FOLLOWED) {
                    ArtistRelationship.FOLLOWED.name
                } else {
                    existing.relationship
                }
                val merged = existing.copy(
                    relationship = upgradedRelationship,
                    playCount = maxOf(existing.playCount, artist.playCount),
                    affinityWeight = maxOf(existing.affinityWeight, artist.affinityWeight),
                    mbid = existing.mbid ?: artist.mbid,
                    imageUrl = existing.imageUrl ?: artist.imageUrl
                )
                if (merged != existing) {
                    artistDao.upsert(merged)
                    updated++
                } else {
                    skipped++
                }
            }
        }
        return BulkImportStats(added = added, updated = updated, skipped = skipped)
    }

    override suspend fun syncFromLastFm(username: String): AppResult<Int> {
        if (!apiKeyProvider.hasLastFmKey) {
            return AppResult.Error(AppError.MissingApiKey("Last.fm"))
        }

        val apiKey = apiKeyProvider.lastFmApiKey
        return try {
            val topResponse = lastFmApi.getTopArtists(username = username, apiKey = apiKey)
            if (topResponse.error != null) {
                return mapLastFmError(topResponse.error, topResponse.message, username)
            }

            val topList = topResponse.topArtists?.artist.orEmpty()
            val maxPlays = topList.maxOfOrNull { it.playcount.toIntOrNull() ?: 0 }?.coerceAtLeast(1) ?: 1

            val followedProfiles = topList.mapNotNull { dto ->
                if (dto.name.isBlank()) return@mapNotNull null
                val plays = dto.playcount.toIntOrNull() ?: 0
                ArtistProfile(
                    name = dto.name.trim(),
                    relationship = ArtistRelationship.FOLLOWED,
                    source = ArtistSource.LASTFM,
                    playCount = plays,
                    affinityWeight = (0.5f + 0.5f * (plays.toFloat() / maxPlays)).coerceIn(0.5f, 1.0f),
                    imageUrl = dto.image.lastOrNull { it.url.isNotBlank() }?.url,
                    mbid = dto.mbid?.takeIf { it.isNotBlank() }
                )
            }.toMutableList()

            // Also pull recent listening history to capture newly discovered favorites
            runCatching {
                val recentResponse = lastFmApi.getRecentTracks(username = username, apiKey = apiKey)
                val recentNames = recentResponse.recentTracks?.track.orEmpty()
                    .mapNotNull { it.artist?.name?.trim()?.takeIf { n -> n.isNotBlank() } }
                    .distinctBy { normalizeArtistName(it) }

                val alreadyPresent = followedProfiles.map { it.normalizedName }.toSet()
                recentNames.forEach { recentArtist ->
                    if (normalizeArtistName(recentArtist) !in alreadyPresent) {
                        followedProfiles.add(
                            ArtistProfile(
                                name = recentArtist,
                                relationship = ArtistRelationship.FOLLOWED,
                                source = ArtistSource.LASTFM,
                                playCount = 1,
                                affinityWeight = 0.6f
                            )
                        )
                    }
                }
            }

            // Fetch similar artists for the user's top 5 artists in parallel
            val seedArtists = followedProfiles.take(5)
            val similarProfiles = coroutineScope {
                seedArtists.map { seed ->
                    async {
                        runCatching {
                            val simResp = lastFmApi.getSimilarArtists(
                                artistName = seed.name,
                                apiKey = apiKey
                            )
                            simResp.similarArtists?.artist.orEmpty().mapNotNull { simDto ->
                                if (simDto.name.isBlank()) return@mapNotNull null
                                ArtistProfile(
                                    name = simDto.name.trim(),
                                    relationship = ArtistRelationship.SIMILAR,
                                    source = ArtistSource.LASTFM_SIMILAR,
                                    affinityWeight = (simDto.match.toFloatOrNull() ?: 0.5f).coerceIn(0.1f, 1.0f),
                                    relatedToArtist = seed.name,
                                    imageUrl = simDto.image.lastOrNull { it.url.isNotBlank() }?.url,
                                    mbid = simDto.mbid?.takeIf { it.isNotBlank() }
                                )
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }

            val allToSave = followedProfiles + similarProfiles
            bulkImportArtists(allToSave)
            AppResult.Success(allToSave.size)
        } catch (ex: HttpException) {
            when (ex.code()) {
                404 -> AppResult.Error(AppError.InvalidUsername(username))
                429 -> AppResult.Error(AppError.RateLimited("Last.fm"))
                else -> AppResult.Error(AppError.Network("Last.fm HTTP ${ex.code()}"))
            }
        } catch (ex: IOException) {
            AppResult.Error(AppError.Network())
        } catch (ex: Exception) {
            AppResult.Error(AppError.Unknown(ex.message))
        }
    }

    override suspend fun seedDemoArtistsIfEmpty() {
        if (artistDao.count() == 0) {
            val demo = mockConcertProvider.getDemoArtists().map { ArtistEntity.fromDomain(it) }
            artistDao.insertAllIgnore(demo)
        }
    }

    private fun mapLastFmError(code: Int, message: String?, username: String): AppResult.Error =
        when (code) {
            6 -> AppResult.Error(AppError.InvalidUsername(username))
            29 -> AppResult.Error(AppError.RateLimited("Last.fm"))
            10, 26 -> AppResult.Error(AppError.MissingApiKey("Last.fm"))
            else -> AppResult.Error(AppError.Unknown(message ?: "Last.fm error $code"))
        }
}
