package com.concertwhiz.app.data.remote.lastfm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LastFmTopArtistsResponse(
    @SerialName("topartists") val topArtists: LastFmTopArtistsWrapper? = null,
    val error: Int? = null,
    val message: String? = null
)

@Serializable
data class LastFmTopArtistsWrapper(
    val artist: List<LastFmTopArtistDto> = emptyList()
)

@Serializable
data class LastFmTopArtistDto(
    val name: String = "",
    val playcount: String = "0",
    val mbid: String? = null,
    val image: List<LastFmImageDto> = emptyList()
)

@Serializable
data class LastFmRecentTracksResponse(
    @SerialName("recenttracks") val recentTracks: LastFmRecentTracksWrapper? = null,
    val error: Int? = null,
    val message: String? = null
)

@Serializable
data class LastFmRecentTracksWrapper(
    val track: List<LastFmTrackDto> = emptyList()
)

@Serializable
data class LastFmTrackDto(
    val artist: LastFmTrackArtistDto? = null,
    val name: String = ""
)

@Serializable
data class LastFmTrackArtistDto(
    @SerialName("#text") val name: String = "",
    val mbid: String? = null
)

@Serializable
data class LastFmSimilarArtistsResponse(
    @SerialName("similarartists") val similarArtists: LastFmSimilarArtistsWrapper? = null,
    val error: Int? = null,
    val message: String? = null
)

@Serializable
data class LastFmSimilarArtistsWrapper(
    val artist: List<LastFmSimilarArtistDto> = emptyList()
)

@Serializable
data class LastFmSimilarArtistDto(
    val name: String = "",
    val match: String = "0.5",
    val mbid: String? = null,
    val image: List<LastFmImageDto> = emptyList()
)

@Serializable
data class LastFmImageDto(
    @SerialName("#text") val url: String = "",
    val size: String = ""
)
