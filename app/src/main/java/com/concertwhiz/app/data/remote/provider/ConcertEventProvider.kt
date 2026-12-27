package com.concertwhiz.app.data.remote.provider

import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.LocationSettings

/**
 * Pluggable event provider adapter interface.
 * New concert APIs only need to implement this interface and bind via Hilt @IntoSet.
 */
interface ConcertEventProvider {
    val source: EventSource
    val isConfigured: Boolean

    suspend fun fetchEvents(
        location: LocationSettings,
        keyword: String? = null,
        genre: String? = null
    ): AppResult<List<ConcertEvent>>
}
