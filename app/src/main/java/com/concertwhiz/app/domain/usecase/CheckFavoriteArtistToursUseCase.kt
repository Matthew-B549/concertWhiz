package com.concertwhiz.app.domain.usecase

import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.normalizeArtistName
import com.concertwhiz.app.domain.repository.ConcertRepository
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks upcoming concert events against the user's favorited (followed/pinned) artists
 * and returns new upcoming events that have not yet triggered a notification.
 */
@Singleton
class CheckFavoriteArtistToursUseCase @Inject constructor(
    private val concertRepository: ConcertRepository
) {

    suspend fun checkForNewTours(
        settings: LocationSettings,
        artists: List<ArtistProfile>,
        alreadyNotifiedEventIds: Set<String>,
        forceRefresh: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): AppResult<List<ConcertEvent>> {
        val eligibleArtists = filterEligibleFavoriteArtists(artists, settings.notifyPinnedArtistsOnly)
        if (eligibleArtists.isEmpty()) {
            return AppResult.Success(emptyList())
        }

        return when (val result = concertRepository.getRecommendedConcerts(settings, artists, forceRefresh)) {
            is AppResult.Success -> {
                val newTours = findNewFavoriteTourEvents(
                    events = result.data,
                    artists = artists,
                    alreadyNotifiedEventIds = alreadyNotifiedEventIds,
                    pinnedOnly = settings.notifyPinnedArtistsOnly,
                    today = today
                )
                AppResult.Success(newTours, warnings = result.warnings)
            }
            is AppResult.Error -> result
        }
    }

    fun findNewFavoriteTourEvents(
        events: List<ConcertEvent>,
        artists: List<ArtistProfile>,
        alreadyNotifiedEventIds: Set<String>,
        pinnedOnly: Boolean = false,
        today: LocalDate = LocalDate.now()
    ): List<ConcertEvent> {
        if (events.isEmpty()) return emptyList()

        val eligibleByNormalizedName = filterEligibleFavoriteArtists(artists, pinnedOnly)
            .associateBy { it.normalizedName }

        if (eligibleByNormalizedName.isEmpty()) return emptyList()

        return events
            .asSequence()
            .filter { it.id !in alreadyNotifiedEventIds }
            .filter { isUpcomingDate(it.localDate, today) }
            .filter { event ->
                val performers = buildList {
                    add(event.artistName)
                    addAll(event.supportingArtists)
                }
                performers.any { normalizeArtistName(it) in eligibleByNormalizedName }
            }
            .sortedWith(
                compareBy<ConcertEvent> { it.localDate }
                    .thenBy { it.distanceMiles ?: Double.MAX_VALUE }
            )
            .toList()
    }

    private fun filterEligibleFavoriteArtists(
        artists: List<ArtistProfile>,
        pinnedOnly: Boolean
    ): List<ArtistProfile> = artists.filter { artist ->
        artist.relationship == ArtistRelationship.FOLLOWED && (!pinnedOnly || artist.isPinned)
    }

    private fun isUpcomingDate(rawDate: String, today: LocalDate): Boolean {
        val trimmed = rawDate.trim()
        if (trimmed.isBlank()) return true
        return try {
            val eventDate = LocalDate.parse(trimmed.take(10))
            !eventDate.isBefore(today)
        } catch (_: DateTimeParseException) {
            true
        }
    }
}
