package com.concertwhiz.app.data.remote.seatgeek

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SeatGeekEventsResponse(
    val events: List<SeatGeekEventDto> = emptyList()
)

@Serializable
data class SeatGeekEventDto(
    val id: Long = 0L,
    val title: String = "",
    val url: String = "",
    @SerialName("datetime_local") val datetimeLocal: String? = null,
    @SerialName("datetime_utc") val datetimeUtc: String? = null,
    val venue: SeatGeekVenueDto? = null,
    val performers: List<SeatGeekPerformerDto> = emptyList(),
    val stats: SeatGeekStatsDto? = null,
    val taxonomies: List<SeatGeekTaxonomyDto> = emptyList()
)

@Serializable
data class SeatGeekVenueDto(
    val name: String = "",
    val city: String = "",
    val state: String? = null,
    val country: String? = null,
    val location: SeatGeekLocationDto? = null
)

@Serializable
data class SeatGeekLocationDto(
    val lat: Double? = null,
    val lon: Double? = null
)

@Serializable
data class SeatGeekPerformerDto(
    val name: String = "",
    val image: String? = null,
    val primary: Boolean = false,
    val genres: List<SeatGeekGenreDto> = emptyList()
)

@Serializable
data class SeatGeekGenreDto(
    val name: String = ""
)

@Serializable
data class SeatGeekStatsDto(
    @SerialName("lowest_price") val lowestPrice: Double? = null,
    @SerialName("average_price") val averagePrice: Double? = null,
    @SerialName("highest_price") val highestPrice: Double? = null
)

@Serializable
data class SeatGeekTaxonomyDto(
    val name: String = ""
)
