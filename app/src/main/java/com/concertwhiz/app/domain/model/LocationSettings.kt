package com.concertwhiz.app.domain.model

data class LocationSettings(
    val cityName: String = "Austin",
    val region: String = "TX",
    val latitude: Double = 30.2672,
    val longitude: Double = -97.7431,
    val radiusMiles: Int = 50,
    val useCurrentLocation: Boolean = false,
    val lastFmUsername: String = "",
    val useMockData: Boolean = false,
    val tourNotificationsEnabled: Boolean = true,
    val notifyPinnedArtistsOnly: Boolean = false
) {
    val displayLocation: String
        get() = if (region.isNotBlank()) "$cityName, $region" else cityName
}

data class SetlistSummary(
    val eventDate: String,
    val venueName: String,
    val city: String,
    val tourName: String?,
    val songCount: Int,
    val url: String?
)

data class SongProfile(
    val id: Long = 0,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val normalizedKey: String = normalizeSongKey(artistName, title),
    val playCount: Int = 1,
    val source: ArtistSource = ArtistSource.AUTO_TRACKED,
    val artworkUrl: String? = null,
    val youtubeVideoId: String? = null
) {
    fun youtubeMusicUrl(): String {
        val resolvedId = youtubeVideoId?.takeIf { it.isNotBlank() }
            ?: artworkUrl?.let { url ->
                Regex("i\\.ytimg\\.com/vi/([^/]+)/").find(url)?.groupValues?.getOrNull(1)
            }
        return if (!resolvedId.isNullOrBlank()) {
            "https://music.youtube.com/watch?v=$resolvedId"
        } else {
            val q = java.net.URLEncoder.encode("$artistName $title", "UTF-8")
            "https://music.youtube.com/search?q=$q"
        }
    }
}

fun normalizeSongKey(artistName: String, title: String): String =
    "${normalizeArtistName(artistName)}|${title.lowercase().replace(Regex("[^a-z0-9]"), "").trim()}"

data class TakeoutImportResult(
    val totalPlaysParsed: Int,
    val uniqueArtistsFound: Int,
    val topArtists: List<ArtistProfile>,
    val songs: List<SongProfile> = emptyList(),
    val monthlyRecords: List<MonthlyListeningRecord> = emptyList()
)

data class BulkImportStats(
    val added: Int = 0,
    val updated: Int = 0,
    val skipped: Int = 0
)
