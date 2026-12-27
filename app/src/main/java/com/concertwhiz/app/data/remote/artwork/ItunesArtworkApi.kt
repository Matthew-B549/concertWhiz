package com.concertwhiz.app.data.remote.artwork

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class ItunesSearchResponse(
    val results: List<ItunesTrackDto> = emptyList()
)

@Serializable
data class ItunesTrackDto(
    val artworkUrl100: String? = null,
    val artworkUrl60: String? = null,
    val primaryGenreName: String? = null
) {
    /** Upgrades Apple's 100x100 thumbnail URL to a crisp 300x300 album cover. */
    fun bestArtworkUrl(): String? {
        val raw = artworkUrl100 ?: artworkUrl60 ?: return null
        return raw.replace("100x100bb", "300x300bb")
    }

    fun cleanGenre(): String? = primaryGenreName?.trim()?.takeIf { it.isNotBlank() }
}

/**
 * Free, zero-API-key Apple iTunes Search API used to look up album/song/artist thumbnails.
 */
interface ItunesArtworkApi {
    @GET("search")
    suspend fun searchArtwork(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 1
    ): ItunesSearchResponse
}
