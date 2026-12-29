package com.concertwhiz.app.domain.repository

import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.BulkImportStats
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import com.concertwhiz.app.domain.model.SetlistSummary
import com.concertwhiz.app.domain.model.SongProfile
import kotlinx.coroutines.flow.Flow

interface ConcertRepository {
    suspend fun getRecommendedConcerts(
        location: LocationSettings,
        artists: List<ArtistProfile>,
        forceRefresh: Boolean = false
    ): AppResult<List<ConcertEvent>>

    suspend fun searchConcerts(
        query: String,
        genre: String?,
        location: LocationSettings,
        artists: List<ArtistProfile>
    ): AppResult<List<ConcertEvent>>

    suspend fun getArtistPastSetlists(artistName: String): AppResult<List<SetlistSummary>>
}

interface ArtistRepository {
    fun observeAllArtists(): Flow<List<ArtistProfile>>
    fun observeFollowedArtists(): Flow<List<ArtistProfile>>
    fun observeSimilarArtists(): Flow<List<ArtistProfile>>
    fun observeAllSongs(): Flow<List<SongProfile>>
    fun observeMonthlyListening(): Flow<List<MonthlyListeningRecord>>

    suspend fun addManualArtist(name: String, genres: List<String> = emptyList(), isPinned: Boolean = false)
    suspend fun togglePin(artistId: Long, pinned: Boolean)
    suspend fun removeArtist(artistId: Long)
    suspend fun removeSong(songId: Long)
    suspend fun bulkImportArtists(artists: List<ArtistProfile>): BulkImportStats
    suspend fun bulkImportSongs(songs: List<SongProfile>): BulkImportStats
    suspend fun bulkImportMonthlyListening(records: List<MonthlyListeningRecord>): BulkImportStats
    suspend fun recordArtistListen(artistName: String, trackTitle: String? = null)
    suspend fun refreshMissingArtwork(): Int
    fun startBackgroundArtworkSync()
    suspend fun syncFromLastFm(username: String): AppResult<Int>
    suspend fun seedDemoArtistsIfEmpty()
}

interface SettingsRepository {
    fun observeSettings(): Flow<LocationSettings>
    suspend fun updateLocation(
        cityName: String,
        region: String,
        latitude: Double,
        longitude: Double,
        useCurrentLocation: Boolean
    )
    suspend fun updateRadiusMiles(radiusMiles: Int)
    suspend fun updateLastFmUsername(username: String)
    suspend fun updateUseMockData(useMockData: Boolean)
    suspend fun updateTourNotificationsEnabled(enabled: Boolean)
    suspend fun updateNotifyPinnedArtistsOnly(pinnedOnly: Boolean)
}
