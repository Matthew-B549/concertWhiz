package com.concertwhiz.app.domain.model

enum class EventSource(val displayName: String) {
    SEATGEEK("SeatGeek"),
    SONGKICK("Songkick"),
    MOCK("Demo")
}

enum class AffinityMatch(val label: String, val priority: Int) {
    EXACT_FAVORITE("Favorite Artist", 3),
    SIMILAR_ARTIST("Similar Artist", 2),
    GENRE_MATCH("Genre Match", 1),
    DISCOVERY("Local Discovery", 0)
}

data class PriceInfo(
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val averagePrice: Double? = null,
    val currency: String = "USD"
) {
    fun formattedSummary(): String {
        val symbol = when (currency.uppercase()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "CAD" -> "CA$"
            else -> "$currency "
        }
        return when {
            minPrice != null && averagePrice != null ->
                "From $symbol${minPrice.toInt()} · Avg $symbol${averagePrice.toInt()}"
            minPrice != null && maxPrice != null && maxPrice > minPrice ->
                "$symbol${minPrice.toInt()}–$symbol${maxPrice.toInt()}"
            minPrice != null ->
                "From $symbol${minPrice.toInt()}"
            averagePrice != null ->
                "Avg $symbol${averagePrice.toInt()}"
            else -> "Price TBA"
        }
    }
}

data class ConcertEvent(
    val id: String,
    val artistName: String,
    val supportingArtists: List<String> = emptyList(),
    val eventName: String,
    val venueName: String,
    val city: String,
    val stateOrCountry: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceMiles: Double? = null,
    val localDate: String,
    val localTime: String? = null,
    val dateTimeIso: String? = null,
    val priceInfo: PriceInfo? = null,
    val ticketUrl: String,
    val imageUrl: String? = null,
    val genres: List<String> = emptyList(),
    val sources: Set<EventSource> = emptySet(),
    val affinityMatch: AffinityMatch = AffinityMatch.DISCOVERY,
    val affinityScore: Float = 0f,
    val matchReason: String? = null
)
