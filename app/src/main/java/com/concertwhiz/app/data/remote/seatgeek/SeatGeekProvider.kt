package com.concertwhiz.app.data.remote.seatgeek

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.location.LocationHelper
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.data.remote.provider.ConcertEventProvider
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.PriceInfo
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeatGeekProvider @Inject constructor(
    private val api: SeatGeekApi,
    private val apiKeyProvider: ApiKeyProvider
) : ConcertEventProvider {

    override val source: EventSource = EventSource.SEATGEEK
    override val isConfigured: Boolean get() = apiKeyProvider.hasSeatGeekKey

    override suspend fun fetchEvents(
        location: LocationSettings,
        keyword: String?,
        genre: String?
    ): AppResult<List<ConcertEvent>> {
        if (!isConfigured) {
            return AppResult.Error(AppError.MissingApiKey("SeatGeek"))
        }

        val combinedQuery = listOfNotNull(
            keyword?.takeIf { it.isNotBlank() },
            genre?.takeIf { it.isNotBlank() }
        ).joinToString(" ").takeIf { it.isNotBlank() }

        return try {
            val response = api.searchConcerts(
                clientId = apiKeyProvider.seatGeekClientId,
                clientSecret = apiKeyProvider.seatGeekClientSecret.takeIf { it.isNotBlank() },
                lat = location.latitude,
                lon = location.longitude,
                range = "${location.radiusMiles.coerceIn(10, 200)}mi",
                query = combinedQuery
            )

            val events = response.events.mapNotNull { mapToDomain(it, location) }
            AppResult.Success(events)
        } catch (ex: HttpException) {
            when (ex.code()) {
                429 -> AppResult.Error(AppError.RateLimited("SeatGeek"))
                401, 403 -> AppResult.Error(AppError.MissingApiKey("SeatGeek"))
                else -> AppResult.Error(AppError.Network("SeatGeek HTTP ${ex.code()}"))
            }
        } catch (ex: IOException) {
            AppResult.Error(AppError.Network("Unable to reach SeatGeek."))
        } catch (ex: Exception) {
            AppResult.Error(AppError.Unknown(ex.message))
        }
    }

    private fun mapToDomain(dto: SeatGeekEventDto, location: LocationSettings): ConcertEvent? {
        val localDateTime = dto.datetimeLocal ?: return null
        val localDate = localDateTime.substringBefore("T").take(10)
        val localTime = localDateTime.substringAfter("T", "").take(5).ifBlank { null }

        val primary = dto.performers.firstOrNull { it.primary } ?: dto.performers.firstOrNull()
        val headliner = primary?.name?.takeIf { it.isNotBlank() }
            ?: dto.title.takeIf { it.isNotBlank() }
            ?: return null
        val supporting = dto.performers
            .filter { it.name.isNotBlank() && it.name != headliner }
            .map { it.name }

        val lat = dto.venue?.location?.lat
        val lng = dto.venue?.location?.lon
        val distance = if (lat != null && lng != null) {
            LocationHelper.distanceMiles(location.latitude, location.longitude, lat, lng)
        } else {
            null
        }

        val stats = dto.stats
        val price = if (stats != null &&
            (stats.lowestPrice != null || stats.averagePrice != null || stats.highestPrice != null)
        ) {
            PriceInfo(
                minPrice = stats.lowestPrice,
                maxPrice = stats.highestPrice,
                averagePrice = stats.averagePrice,
                currency = "USD"
            )
        } else {
            null
        }

        val genres = dto.performers
            .flatMap { it.genres }
            .map { it.name }
            .filter { it.isNotBlank() }
            .distinct()

        return ConcertEvent(
            id = "sg_${dto.id}",
            artistName = headliner,
            supportingArtists = supporting,
            eventName = dto.title.ifBlank { headliner },
            venueName = dto.venue?.name?.ifBlank { "Venue TBA" } ?: "Venue TBA",
            city = dto.venue?.city?.ifBlank { location.cityName } ?: location.cityName,
            stateOrCountry = dto.venue?.state ?: dto.venue?.country ?: location.region,
            latitude = lat,
            longitude = lng,
            distanceMiles = distance,
            localDate = localDate,
            localTime = localTime,
            dateTimeIso = dto.datetimeUtc,
            priceInfo = price,
            ticketUrl = dto.url,
            imageUrl = primary?.image,
            genres = genres,
            sources = setOf(EventSource.SEATGEEK)
        )
    }
}
