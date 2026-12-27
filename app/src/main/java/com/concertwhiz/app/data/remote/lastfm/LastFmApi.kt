package com.concertwhiz.app.data.remote.lastfm

import retrofit2.http.GET
import retrofit2.http.Query

interface LastFmApi {

    @GET("2.0/")
    suspend fun getTopArtists(
        @Query("method") method: String = "user.gettopartists",
        @Query("user") username: String,
        @Query("api_key") apiKey: String,
        @Query("period") period: String = "6month",
        @Query("limit") limit: Int = 25,
        @Query("format") format: String = "json"
    ): LastFmTopArtistsResponse

    @GET("2.0/")
    suspend fun getRecentTracks(
        @Query("method") method: String = "user.getrecenttracks",
        @Query("user") username: String,
        @Query("api_key") apiKey: String,
        @Query("limit") limit: Int = 30,
        @Query("format") format: String = "json"
    ): LastFmRecentTracksResponse

    @GET("2.0/")
    suspend fun getSimilarArtists(
        @Query("method") method: String = "artist.getsimilar",
        @Query("artist") artistName: String,
        @Query("api_key") apiKey: String,
        @Query("limit") limit: Int = 8,
        @Query("format") format: String = "json"
    ): LastFmSimilarArtistsResponse
}
