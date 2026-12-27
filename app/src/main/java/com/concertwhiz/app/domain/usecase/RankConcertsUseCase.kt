package com.concertwhiz.app.domain.usecase

import com.concertwhiz.app.domain.model.AffinityMatch
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.normalizeArtistName
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ranks upcoming concerts by user music taste affinity:
 * 1. Exact favorite/followed artist match (pinned artists get highest boost)
 * 2. Similar artist match (from Last.fm artist.getSimilar)
 * 3. Genre/tag match
 * 4. Local discovery (sorted by date & distance)
 */
@Singleton
class RankConcertsUseCase @Inject constructor() {

    operator fun invoke(
        events: List<ConcertEvent>,
        artists: List<ArtistProfile>
    ): List<ConcertEvent> {
        if (events.isEmpty()) return emptyList()

        val followedByNorm = artists
            .filter { it.relationship == ArtistRelationship.FOLLOWED }
            .associateBy { it.normalizedName }

        val similarByNorm = artists
            .filter { it.relationship == ArtistRelationship.SIMILAR }
            .associateBy { it.normalizedName }

        val favoriteGenres = artists
            .filter { it.relationship == ArtistRelationship.FOLLOWED }
            .flatMap { it.genres }
            .map { it.lowercase().trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()

        return events.map { event ->
            val candidateNames = buildList {
                add(event.artistName)
                addAll(event.supportingArtists)
            }.map { normalizeArtistName(it) }

            val matchedFollowed = candidateNames.firstNotNullOfOrNull { followedByNorm[it] }
            val matchedSimilar = candidateNames.firstNotNullOfOrNull { similarByNorm[it] }

            when {
                matchedFollowed != null -> {
                    val pinnedBoost = if (matchedFollowed.isPinned) 30f else 0f
                    val playBoost = (matchedFollowed.playCount.coerceAtMost(500) / 500f) * 15f
                    val score = 100f + pinnedBoost + (matchedFollowed.affinityWeight * 20f) + playBoost
                    val reason = if (matchedFollowed.isPinned) {
                        "Pinned favorite"
                    } else {
                        "In your artists (${matchedFollowed.source.label})"
                    }
                    event.copy(
                        affinityMatch = AffinityMatch.EXACT_FAVORITE,
                        affinityScore = score,
                        matchReason = reason
                    )
                }

                matchedSimilar != null -> {
                    val score = 60f + (matchedSimilar.affinityWeight * 25f)
                    val reason = matchedSimilar.relatedToArtist?.let { "Similar to $it" }
                        ?: "Similar to your taste"
                    event.copy(
                        affinityMatch = AffinityMatch.SIMILAR_ARTIST,
                        affinityScore = score,
                        matchReason = reason
                    )
                }

                else -> {
                    val matchedGenre = event.genres
                        .firstOrNull { genre ->
                            val lower = genre.lowercase().trim()
                            favoriteGenres.keys.any { fav ->
                                fav == lower || fav.contains(lower) || lower.contains(fav)
                            }
                        }
                    if (matchedGenre != null) {
                        val weight = favoriteGenres[matchedGenre.lowercase()] ?: 1
                        val score = 30f + (weight.coerceAtMost(10) * 2f)
                        event.copy(
                            affinityMatch = AffinityMatch.GENRE_MATCH,
                            affinityScore = score,
                            matchReason = "Matches $matchedGenre"
                        )
                    } else {
                        event.copy(
                            affinityMatch = AffinityMatch.DISCOVERY,
                            affinityScore = 5f,
                            matchReason = "Upcoming nearby"
                        )
                    }
                }
            }
        }.sortedWith(
            compareByDescending<ConcertEvent> { it.affinityMatch.priority }
                .thenByDescending { it.affinityScore }
                .thenBy { it.localDate }
                .thenBy { it.distanceMiles ?: Double.MAX_VALUE }
        )
    }
}
