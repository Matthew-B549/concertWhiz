package com.concertwhiz.app

import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.SetlistSummary
import com.concertwhiz.app.domain.repository.ConcertRepository
import com.concertwhiz.app.domain.usecase.CheckFavoriteArtistToursUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CheckFavoriteArtistToursUseCaseTest {

    private val fakeRepository = object : ConcertRepository {
        var eventsToReturn: List<ConcertEvent> = emptyList()

        override suspend fun getRecommendedConcerts(
            location: LocationSettings,
            artists: List<ArtistProfile>,
            forceRefresh: Boolean
        ): AppResult<List<ConcertEvent>> = AppResult.Success(eventsToReturn)

        override suspend fun searchConcerts(
            query: String,
            genre: String?,
            location: LocationSettings,
            artists: List<ArtistProfile>
        ): AppResult<List<ConcertEvent>> = AppResult.Success(emptyList())

        override suspend fun getArtistPastSetlists(artistName: String): AppResult<List<SetlistSummary>> =
            AppResult.Success(emptyList())
    }

    private val useCase = CheckFavoriteArtistToursUseCase(fakeRepository)
    private val today = LocalDate.of(2026, 12, 27)

    private val sampleArtists = listOf(
        ArtistProfile(
            name = "Khruangbin",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.MANUAL,
            isPinned = true
        ),
        ArtistProfile(
            name = "Tame Impala",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.LASTFM,
            isPinned = false
        ),
        ArtistProfile(
            name = "Parcels",
            relationship = ArtistRelationship.SIMILAR,
            source = ArtistSource.LASTFM_SIMILAR,
            relatedToArtist = "Khruangbin"
        )
    )

    private fun event(
        id: String,
        artist: String,
        supporting: List<String> = emptyList(),
        date: String = "2027-02-15"
    ) = ConcertEvent(
        id = id,
        artistName = artist,
        supportingArtists = supporting,
        eventName = "$artist Tour",
        venueName = "Moody Center",
        city = "Austin",
        stateOrCountry = "TX",
        localDate = date,
        ticketUrl = "https://example.com/$id"
    )

    @Test
    fun `matches upcoming headliner and supporting favorite artists and excludes similar or past or notified`() {
        val events = listOf(
            event(id = "headliner", artist = "Khruangbin", date = "2027-02-10"),
            event(id = "supporting", artist = "Unknown Opener", supporting = listOf("Tame Impala"), date = "2027-01-20"),
            event(id = "similar_only", artist = "Parcels", date = "2027-03-01"),
            event(id = "already_notified", artist = "Khruangbin", date = "2027-04-01"),
            event(id = "past_show", artist = "Khruangbin", date = "2026-12-01")
        )

        val result = useCase.findNewFavoriteTourEvents(
            events = events,
            artists = sampleArtists,
            alreadyNotifiedEventIds = setOf("already_notified"),
            pinnedOnly = false,
            today = today
        )

        assertEquals(listOf("supporting", "headliner"), result.map { it.id })
    }

    @Test
    fun `respects pinnedOnly flag`() {
        val events = listOf(
            event(id = "pinned", artist = "Khruangbin", date = "2027-02-10"),
            event(id = "unpinned", artist = "Tame Impala", date = "2027-02-11")
        )

        val result = useCase.findNewFavoriteTourEvents(
            events = events,
            artists = sampleArtists,
            alreadyNotifiedEventIds = emptySet(),
            pinnedOnly = true,
            today = today
        )

        assertEquals(listOf("pinned"), result.map { it.id })
    }

    @Test
    fun `checkForNewTours returns filtered results from repository`() = runTest {
        fakeRepository.eventsToReturn = listOf(
            event(id = "ev1", artist = "Khruangbin", date = "2026-12-27"),
            event(id = "ev2", artist = "Random Band", date = "2027-01-10")
        )

        val result = useCase.checkForNewTours(
            settings = LocationSettings(notifyPinnedArtistsOnly = false),
            artists = sampleArtists,
            alreadyNotifiedEventIds = emptySet(),
            today = today
        )

        assertTrue(result is AppResult.Success)
        val events = (result as AppResult.Success).data
        assertEquals(listOf("ev1"), events.map { it.id })
    }
}
