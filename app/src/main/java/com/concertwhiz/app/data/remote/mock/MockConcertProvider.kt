package com.concertwhiz.app.data.remote.mock

import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.PriceInfo
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.sin

@Singleton
class MockConcertProvider @Inject constructor() {

    fun getDemoArtists(): List<ArtistProfile> = listOf(
        ArtistProfile(
            name = "Tame Impala",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.MANUAL,
            isPinned = true,
            playCount = 342,
            affinityWeight = 1.0f,
            genres = listOf("Psychedelic Rock", "Indie Rock", "Synth-Pop")
        ),
        ArtistProfile(
            name = "Khruangbin",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.MANUAL,
            isPinned = true,
            playCount = 215,
            affinityWeight = 0.92f,
            genres = listOf("Psychedelic Soul", "Funk", "Indie")
        ),
        ArtistProfile(
            name = "Phoebe Bridgers",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.MANUAL,
            isPinned = false,
            playCount = 180,
            affinityWeight = 0.85f,
            genres = listOf("Indie Folk", "Indie Rock")
        ),
        ArtistProfile(
            name = "Fred again..",
            relationship = ArtistRelationship.FOLLOWED,
            source = ArtistSource.MANUAL,
            isPinned = false,
            playCount = 156,
            affinityWeight = 0.80f,
            genres = listOf("Electronic", "House", "UK Garage")
        ),
        ArtistProfile(
            name = "Pond",
            relationship = ArtistRelationship.SIMILAR,
            source = ArtistSource.LASTFM_SIMILAR,
            affinityWeight = 0.88f,
            relatedToArtist = "Tame Impala",
            genres = listOf("Psychedelic Rock", "Indie Rock")
        ),
        ArtistProfile(
            name = "Parcels",
            relationship = ArtistRelationship.SIMILAR,
            source = ArtistSource.LASTFM_SIMILAR,
            affinityWeight = 0.82f,
            relatedToArtist = "Khruangbin",
            genres = listOf("Nu-Disco", "Funk", "Indie Pop")
        ),
        ArtistProfile(
            name = "Boygenius",
            relationship = ArtistRelationship.SIMILAR,
            source = ArtistSource.LASTFM_SIMILAR,
            affinityWeight = 0.90f,
            relatedToArtist = "Phoebe Bridgers",
            genres = listOf("Indie Rock", "Indie Folk")
        )
    )

    fun getMockEvents(
        location: LocationSettings,
        query: String = "",
        genreFilter: String? = null
    ): List<ConcertEvent> {
        val today = LocalDate.now()
        val city = location.cityName.ifBlank { "Austin" }
        val region = location.region.ifBlank { "TX" }

        fun offsetCoords(distanceMiles: Double, bearingDeg: Double): Pair<Double, Double> {
            val rad = Math.toRadians(bearingDeg)
            val dLat = (distanceMiles * cos(rad)) / 69.0
            val cosLat = cos(Math.toRadians(location.latitude)).coerceAtLeast(0.2)
            val dLng = (distanceMiles * sin(rad)) / (69.0 * cosLat)
            return (location.latitude + dLat) to (location.longitude + dLng)
        }

        val (lat1, lng1) = offsetCoords(3.2, 25.0)
        val (lat2, lng2) = offsetCoords(1.8, 115.0)
        val (lat3, lng3) = offsetCoords(2.4, 210.0)
        val (lat4, lng4) = offsetCoords(4.1, 305.0)
        val (lat5, lng5) = offsetCoords(16.5, 65.0)
        val (lat6, lng6) = offsetCoords(6.7, 160.0)
        val (lat7, lng7) = offsetCoords(11.2, 250.0)
        val (lat8, lng8) = offsetCoords(34.0, 200.0)

        val allMock = listOf(
            ConcertEvent(
                id = "mock-1",
                artistName = "Tame Impala",
                supportingArtists = listOf("Junglepussy"),
                eventName = "Tame Impala: Currents & Beyond Tour",
                venueName = "Moody Center",
                city = city,
                stateOrCountry = region,
                latitude = lat1,
                longitude = lng1,
                distanceMiles = 3.2,
                localDate = today.plusDays(9).toString(),
                localTime = "20:00",
                priceInfo = PriceInfo(minPrice = 68.0, maxPrice = 245.0, averagePrice = 128.0),
                ticketUrl = "https://seatgeek.com/search?search=Tame+Impala",
                genres = listOf("Psychedelic Rock", "Indie Rock"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            ),
            ConcertEvent(
                id = "mock-2",
                artistName = "Khruangbin",
                supportingArtists = listOf("Hermanos Gutiérrez"),
                eventName = "Khruangbin: A LA SALA Live",
                venueName = "Stubb's Waller Creek Amphitheater",
                city = city,
                stateOrCountry = region,
                latitude = lat2,
                longitude = lng2,
                distanceMiles = 1.8,
                localDate = today.plusDays(14).toString(),
                localTime = "19:30",
                priceInfo = PriceInfo(minPrice = 54.0, maxPrice = 140.0, averagePrice = 89.0),
                ticketUrl = "https://seatgeek.com/search?search=Khruangbin",
                genres = listOf("Psychedelic Soul", "Funk"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            ),
            ConcertEvent(
                id = "mock-3",
                artistName = "Parcels",
                eventName = "Parcels Live in $city",
                venueName = "ACL Live at The Moody Theater",
                city = city,
                stateOrCountry = region,
                latitude = lat3,
                longitude = lng3,
                distanceMiles = 2.4,
                localDate = today.plusDays(21).toString(),
                localTime = "20:00",
                priceInfo = PriceInfo(minPrice = 45.0, maxPrice = 115.0, averagePrice = 74.0),
                ticketUrl = "https://seatgeek.com/search?search=Parcels",
                genres = listOf("Nu-Disco", "Funk", "Indie Pop"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            ),
            ConcertEvent(
                id = "mock-4",
                artistName = "Pond",
                eventName = "Pond — Stung! Tour",
                venueName = "Mohawk Outdoor",
                city = city,
                stateOrCountry = region,
                latitude = lat4,
                longitude = lng4,
                distanceMiles = 4.1,
                localDate = today.plusDays(25).toString(),
                localTime = "21:00",
                priceInfo = PriceInfo(minPrice = 32.0, maxPrice = 55.0, averagePrice = 41.0),
                ticketUrl = "https://seatgeek.com/search?search=Pond",
                genres = listOf("Psychedelic Rock", "Indie Rock"),
                sources = setOf(EventSource.MOCK)
            ),
            ConcertEvent(
                id = "mock-5",
                artistName = "Fred again..",
                eventName = "Fred again..: Places We've Never Been",
                venueName = "Germania Insurance Amphitheater",
                city = city,
                stateOrCountry = region,
                latitude = lat5,
                longitude = lng5,
                distanceMiles = 16.5,
                localDate = today.plusDays(32).toString(),
                localTime = "19:00",
                priceInfo = PriceInfo(minPrice = 79.0, maxPrice = 260.0, averagePrice = 152.0),
                ticketUrl = "https://seatgeek.com/search?search=Fred+again",
                genres = listOf("Electronic", "House"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            ),
            ConcertEvent(
                id = "mock-6",
                artistName = "Japanese Breakfast",
                eventName = "Japanese Breakfast — Evening Show",
                venueName = "Emo's",
                city = city,
                stateOrCountry = region,
                latitude = lat6,
                longitude = lng6,
                distanceMiles = 6.7,
                localDate = today.plusDays(38).toString(),
                localTime = "20:00",
                priceInfo = PriceInfo(minPrice = 38.0, maxPrice = 82.0, averagePrice = 58.0),
                ticketUrl = "https://seatgeek.com/search?search=Japanese+Breakfast",
                genres = listOf("Indie Rock", "Indie Pop"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            ),
            ConcertEvent(
                id = "mock-7",
                artistName = "Turnstile",
                eventName = "Turnstile — Glow On Forever",
                venueName = "Far Out Lounge",
                city = city,
                stateOrCountry = region,
                latitude = lat7,
                longitude = lng7,
                distanceMiles = 11.2,
                localDate = today.plusDays(44).toString(),
                localTime = "19:30",
                priceInfo = PriceInfo(minPrice = 42.0, maxPrice = 95.0, averagePrice = 64.0),
                ticketUrl = "https://seatgeek.com/search?search=Turnstile",
                genres = listOf("Hardcore Punk", "Alternative Rock"),
                sources = setOf(EventSource.MOCK)
            ),
            ConcertEvent(
                id = "mock-8",
                artistName = "Boygenius",
                eventName = "Boygenius Special Acoustic Night",
                venueName = "Paramount Theatre",
                city = "San Marcos",
                stateOrCountry = region,
                latitude = lat8,
                longitude = lng8,
                distanceMiles = 34.0,
                localDate = today.plusDays(51).toString(),
                localTime = "20:00",
                priceInfo = PriceInfo(minPrice = 65.0, maxPrice = 190.0, averagePrice = 118.0),
                ticketUrl = "https://seatgeek.com/search?search=Boygenius",
                genres = listOf("Indie Rock", "Indie Folk"),
                sources = setOf(EventSource.MOCK, EventSource.SEATGEEK)
            )
        )

        return allMock.filter { event ->
            val withinRadius = (event.distanceMiles ?: 0.0) <= location.radiusMiles
            val matchesQuery = query.isBlank() ||
                event.artistName.contains(query, ignoreCase = true) ||
                event.eventName.contains(query, ignoreCase = true) ||
                event.venueName.contains(query, ignoreCase = true) ||
                event.genres.any { it.contains(query, ignoreCase = true) }
            val matchesGenre = genreFilter.isNullOrBlank() ||
                event.genres.any { it.contains(genreFilter, ignoreCase = true) }
            withinRadius && matchesQuery && matchesGenre
        }
    }
}
