package com.concertwhiz.app.core.util

import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.PriceInfo
import com.concertwhiz.app.domain.model.normalizeArtistName
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deduplicates overlapping concert events across multiple APIs by matching
 * normalized (artistName + venueName + localDate).
 *
 * When merging duplicates:
 * - Combines all EventSource tags
 * - Prefers Ticketmaster's official ticket URL when present
 * - Combines min/max/average pricing (e.g., Ticketmaster minPrice + SeatGeek averagePrice)
 * - Keeps non-null coordinates, images, and union of genres
 */
@Singleton
class EventDeduplicator @Inject constructor() {

    fun deduplicate(events: List<ConcertEvent>): List<ConcertEvent> {
        if (events.size <= 1) return events

        val grouped = LinkedHashMap<String, ConcertEvent>()
        for (event in events) {
            val key = dedupeKey(event)
            val existing = grouped[key]
            grouped[key] = if (existing == null) event else mergeEvents(existing, event)
        }
        return grouped.values.toList()
    }

    fun dedupeKey(event: ConcertEvent): String {
        val artist = normalizeArtistName(event.artistName)
        val venue = normalizeVenue(event.venueName)
        val date = event.localDate.take(10)
        return "$artist|$venue|$date"
    }

    private fun normalizeVenue(raw: String): String =
        raw.lowercase()
            .replace(Regex("\\b(the|center|centre|amphitheater|amphitheatre|arena|theater|theatre|hall|club|stadium|music)\\b"), "")
            .replace(Regex("[^a-z0-9]"), "")
            .trim()

    private fun mergeEvents(a: ConcertEvent, b: ConcertEvent): ConcertEvent {
        val combinedSources = a.sources + b.sources
        val preferredTicketUrl = when {
            EventSource.SEATGEEK in a.sources && a.ticketUrl.isNotBlank() -> a.ticketUrl
            EventSource.SEATGEEK in b.sources && b.ticketUrl.isNotBlank() -> b.ticketUrl
            a.ticketUrl.isNotBlank() -> a.ticketUrl
            else -> b.ticketUrl
        }

        val mergedPrice = mergePrices(a.priceInfo, b.priceInfo)
        val mergedGenres = (a.genres + b.genres)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        val mergedSupport = (a.supportingArtists + b.supportingArtists)
            .filter { it.isNotBlank() }
            .distinctBy { normalizeArtistName(it) }

        return a.copy(
            supportingArtists = mergedSupport,
            latitude = a.latitude ?: b.latitude,
            longitude = a.longitude ?: b.longitude,
            distanceMiles = a.distanceMiles ?: b.distanceMiles,
            localTime = a.localTime ?: b.localTime,
            dateTimeIso = a.dateTimeIso ?: b.dateTimeIso,
            priceInfo = mergedPrice,
            ticketUrl = preferredTicketUrl,
            imageUrl = a.imageUrl ?: b.imageUrl,
            genres = mergedGenres,
            sources = combinedSources
        )
    }

    private fun mergePrices(a: PriceInfo?, b: PriceInfo?): PriceInfo? {
        if (a == null) return b
        if (b == null) return a
        val min = listOfNotNull(a.minPrice, b.minPrice).minOrNull()
        val max = listOfNotNull(a.maxPrice, b.maxPrice).maxOrNull()
        val avg = a.averagePrice ?: b.averagePrice
        return PriceInfo(
            minPrice = min,
            maxPrice = max,
            averagePrice = avg,
            currency = a.currency.ifBlank { b.currency }
        )
    }
}
