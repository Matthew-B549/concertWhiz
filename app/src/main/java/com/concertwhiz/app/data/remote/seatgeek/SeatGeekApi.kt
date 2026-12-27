package com.concertwhiz.app.data.remote.seatgeek

import retrofit2.http.GET
import retrofit2.http.Query

interface SeatGeekApi {

    @GET("2/events")
    suspend fun searchConcerts(
        @Query("client_id") clientId: String,
        @Query("client_secret") clientSecret: String? = null,
        @Query("taxonomies.name") taxonomy: String = "concert",
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("range") range: String,
        @Query("q") query: String? = null,
        @Query("per_page") perPage: Int = 40,
        @Query("sort") sort: String = "datetime_local.asc"
    ): SeatGeekEventsResponse
}
