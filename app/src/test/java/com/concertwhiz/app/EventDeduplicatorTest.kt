package com.concertwhiz.app

import com.concertwhiz.app.core.util.EventDeduplicator
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.PriceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDeduplicatorTest {

    private val deduplicator = EventDeduplicator()

    @Test
    fun `merges overlapping SeatGeek and Songkick events preserving best ticket URL and avg price`() {
        val skEvent = ConcertEvent(
            id = "sk_1",
            artistName = "Tame Impala",
            eventName = "Tame Impala Live",
            venueName = "Moody Center",
            city = "Austin",
            stateOrCountry = "TX",
            localDate = "2026-08-14",
            priceInfo = PriceInfo(minPrice = 65.0, maxPrice = 220.0, averagePrice = null),
            ticketUrl = "https://songkick.com/event/1",
            genres = listOf("Psychedelic Rock"),
            sources = setOf(EventSource.SONGKICK)
        )

        val sgEvent = ConcertEvent(
            id = "sg_99",
            artistName = "Tame Impala",
            eventName = "Tame Impala",
            venueName = "The Moody Center Arena",
            city = "Austin",
            stateOrCountry = "TX",
            localDate = "2026-08-14",
            priceInfo = PriceInfo(minPrice = 72.0, maxPrice = 250.0, averagePrice = 135.0),
            ticketUrl = "https://seatgeek.com/event/99",
            genres = listOf("Indie Rock"),
            sources = setOf(EventSource.SEATGEEK)
        )

        val merged = deduplicator.deduplicate(listOf(skEvent, sgEvent))
        assertEquals(1, merged.size)

        val result = merged.first()
        assertEquals("https://seatgeek.com/event/99", result.ticketUrl)
        assertEquals(65.0, result.priceInfo?.minPrice ?: 0.0, 0.01)
        assertEquals(135.0, result.priceInfo?.averagePrice ?: 0.0, 0.01)
        assertTrue(EventSource.SEATGEEK in result.sources)
        assertTrue(EventSource.SONGKICK in result.sources)
        assertEquals(2, result.genres.size)
    }
}
