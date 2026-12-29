package com.concertwhiz.app.domain.model

enum class ListeningItemType {
    ARTIST,
    SONG
}

/**
 * Privacy-preserving monthly listening aggregate.
 * Stores ONLY year-month (`YYYY-MM`) accuracy — never exact dates or timestamps.
 */
data class MonthlyListeningRecord(
    val yearMonth: String,
    val itemType: ListeningItemType,
    val normalizedKey: String,
    val displayName: String,
    val artistName: String,
    val playCount: Int,
    val artworkUrl: String? = null,
    val youtubeVideoId: String? = null
)
