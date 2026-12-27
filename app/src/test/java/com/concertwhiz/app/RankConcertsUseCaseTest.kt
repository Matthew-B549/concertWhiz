package com.concertwhiz.app

import com.concertwhiz.app.domain.model.AffinityMatch
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.usecase.RankConcertsUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class RankConcertsUseCaseTest {

    private val ranker = RankConcertsUseCase()

    @Test
    fun `ranks exact favorite above similar artist above genre match above discovery`() {
        val artists = listOf(
            ArtistProfile(
                name = "Khruangbin",
                relationship = ArtistRelationship.FOLLOWED,
                source = ArtistSource.MANUAL,
                isPinned = true,
                genres = listOf("Funk", "Psychedelic Soul")
            ),
            ArtistProfile(
                name = "Parcels",
                relationship = ArtistRelationship.SIMILAR,
                source = ArtistSource.LASTFM_SIMILAR,
                relatedToArtist = "Khruangbin",
                affinityWeight = 0.85f
            )
        )

        val events = listOf(
            ConcertEvent(
                id = "4",
                artistName = "Random Metal Band",
                eventName = "Show",
                venueName = "Club",
                city = "Austin",
                stateOrCountry = "TX",
                localDate = "2026-06-01",
                ticketUrl = "https://example.com/4",
                genres = listOf("Metal")
            ),
            ConcertEvent(
                id = "3",
                artistName = "Vulfpeck",
                eventName = "Show",
                venueName = "Club",
                city = "Austin",
                stateOrCountry = "TX",
                localDate = "2026-06-02",
                ticketUrl = "https://example.com/3",
                genres = listOf("Funk")
            ),
            ConcertEvent(
                id = "2",
                artistName = "Parcels",
                eventName = "Show",
                venueName = "Club",
                city = "Austin",
                stateOrCountry = "TX",
                localDate = "2026-06-03",
                ticketUrl = "https://example.com/2",
                genres = listOf("Nu-Disco")
            ),
            ConcertEvent(
                id = "1",
                artistName = "Khruangbin",
                eventName = "Show",
                venueName = "Club",
                city = "Austin",
                stateOrCountry = "TX",
                localDate = "2026-06-04",
                ticketUrl = "https://example.com/1",
                genres = listOf("Funk")
            )
        )

        val ranked = ranker(events, artists)
        assertEquals(listOf("1", "2", "3", "4"), ranked.map { it.id })
        assertEquals(AffinityMatch.EXACT_FAVORITE, ranked[0].affinityMatch)
        assertEquals(AffinityMatch.SIMILAR_ARTIST, ranked[1].affinityMatch)
        assertEquals(AffinityMatch.GENRE_MATCH, ranked[2].affinityMatch)
        assertEquals(AffinityMatch.DISCOVERY, ranked[3].affinityMatch)
    }
}
