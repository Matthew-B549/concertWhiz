package com.concertwhiz.app.data.remote.setlistfm

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.SetlistSummary
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SetlistFmSearchResponse(
    val setlist: List<SetlistFmItemDto> = emptyList()
)

@Serializable
data class SetlistFmItemDto(
    val eventDate: String = "",
    val url: String? = null,
    val venue: SetlistFmVenueDto? = null,
    val tour: SetlistFmTourDto? = null
)

@Serializable
data class SetlistFmVenueDto(
    val name: String = "",
    val city: SetlistFmCityDto? = null
)

@Serializable
data class SetlistFmCityDto(
    val name: String = ""
)

@Serializable
data class SetlistFmTourDto(
    val name: String? = null
)

interface SetlistFmApi {
    @GET("rest/1.0/search/setlists")
    suspend fun searchSetlists(
        @Header("x-api-key") apiKey: String,
        @Header("Accept") accept: String = "application/json",
        @Query("artistName") artistName: String,
        @Query("p") page: Int = 1
    ): SetlistFmSearchResponse
}

/**
 * Optional Setlist.fm enrichment adapter for past setlists and tour history.
 */
@Singleton
class SetlistFmProvider @Inject constructor(
    private val api: SetlistFmApi,
    private val apiKeyProvider: ApiKeyProvider
) {
    val isConfigured: Boolean get() = apiKeyProvider.hasSetlistFmKey

    suspend fun getPastSetlists(artistName: String): AppResult<List<SetlistSummary>> {
        if (!isConfigured) {
            return AppResult.Error(AppError.MissingApiKey("Setlist.fm"))
        }
        return runCatching {
            val response = api.searchSetlists(
                apiKey = apiKeyProvider.setlistFmApiKey,
                artistName = artistName
            )
            val summaries = response.setlist.take(10).map { item ->
                SetlistSummary(
                    eventDate = item.eventDate,
                    venueName = item.venue?.name.orEmpty(),
                    city = item.venue?.city?.name.orEmpty(),
                    tourName = item.tour?.name,
                    songCount = 0,
                    url = item.url
                )
            }
            AppResult.Success(summaries)
        }.getOrElse { ex ->
            AppResult.Error(AppError.Unknown(ex.message))
        }
    }
}
