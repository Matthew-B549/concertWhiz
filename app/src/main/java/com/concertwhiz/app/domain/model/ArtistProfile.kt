package com.concertwhiz.app.domain.model

enum class ArtistRelationship {
    FOLLOWED,
    SIMILAR
}

enum class ArtistSource(val label: String) {
    MANUAL("Manual"),
    LASTFM("Last.fm"),
    YOUTUBE_TAKEOUT("YT Music"),
    LASTFM_SIMILAR("Last.fm Similar"),
    AUTO_TRACKED("Now Playing")
}

data class ArtistProfile(
    val id: Long = 0,
    val name: String,
    val normalizedName: String = normalizeArtistName(name),
    val relationship: ArtistRelationship = ArtistRelationship.FOLLOWED,
    val source: ArtistSource = ArtistSource.MANUAL,
    val isPinned: Boolean = false,
    val playCount: Int = 0,
    val affinityWeight: Float = 1.0f,
    val relatedToArtist: String? = null,
    val genres: List<String> = emptyList(),
    val imageUrl: String? = null,
    val mbid: String? = null,
    val addedAtEpochMs: Long = System.currentTimeMillis()
)

fun normalizeArtistName(raw: String): String =
    raw.lowercase()
        .removePrefix("the ")
        .replace(Regex("[^a-z0-9]"), "")
        .trim()
