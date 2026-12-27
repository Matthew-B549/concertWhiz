package com.concertwhiz.app.data.remote.songkick

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.data.remote.provider.ConcertEventProvider
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.LocationSettings
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SongkickEventsResponse(
    val resultsPage: SongkickResultsPage? = null
)

@Serializable
data class SongkickResultsPage(
    val status: String? = null
)

interface SongkickApi {
    @GET("api/3.0/events.json")
    suspend fun searchEvents(
        @Query("apikey") apiKey: String,
        @Query("location") location: String,
        @Query("artist_name") artistName: String? = null
    ): SongkickEventsResponse
}

/**
 * Songkick adapter stub plugged into the multi-provider Set<ConcertEventProvider>.
 * Ready to activate once SONGKICK_API_KEY is configured and metro-area mapping is enabled.
 */
@Singleton
class SongkickProvider @Inject constructor(
    @Suppress("unused") private val api: SongkickApi,
    private val apiKeyProvider: ApiKeyProvider
) : ConcertEventProvider {

    override val source: EventSource = EventSource.SONGKICK
    override val isConfigured: Boolean get() = apiKeyProvider.hasSongkickKey

    override suspend fun fetchEvents(
        location: LocationSettings,
        keyword: String?,
        genre: String?
    ): AppResult<List<ConcertEvent>> {
        if (!isConfigured) {
            return AppResult.Error(AppError.MissingApiKey("Songkick"))
        }
        // Stub: Songkick requires commercial API approval. Return empty list gracefully when key is present.
        return AppResult.Success(
            data = emptyList(),
            warnings = listOf("Songkick adapter is currently in stub mode.")
        )
    }
}
