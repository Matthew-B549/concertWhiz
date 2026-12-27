package com.concertwhiz.app.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.EventSource
import com.concertwhiz.app.domain.model.PriceInfo

@Entity(tableName = "cached_concerts")
data class CachedConcertEntity(
    @PrimaryKey val id: String,
    val cacheKey: String,
    val artistName: String,
    val supportingArtistsCsv: String,
    val eventName: String,
    val venueName: String,
    val city: String,
    val stateOrCountry: String,
    val latitude: Double?,
    val longitude: Double?,
    val distanceMiles: Double?,
    val localDate: String,
    val localTime: String?,
    val dateTimeIso: String?,
    val minPrice: Double?,
    val maxPrice: Double?,
    val averagePrice: Double?,
    val currency: String,
    val ticketUrl: String,
    val imageUrl: String?,
    val genresCsv: String,
    val sourcesCsv: String,
    val cachedAtEpochMs: Long
) {
    fun toDomain(): ConcertEvent = ConcertEvent(
        id = id,
        artistName = artistName,
        supportingArtists = supportingArtistsCsv.split("|").filter { it.isNotBlank() },
        eventName = eventName,
        venueName = venueName,
        city = city,
        stateOrCountry = stateOrCountry,
        latitude = latitude,
        longitude = longitude,
        distanceMiles = distanceMiles,
        localDate = localDate,
        localTime = localTime,
        dateTimeIso = dateTimeIso,
        priceInfo = if (minPrice != null || maxPrice != null || averagePrice != null) {
            PriceInfo(minPrice, maxPrice, averagePrice, currency)
        } else {
            null
        },
        ticketUrl = ticketUrl,
        imageUrl = imageUrl,
        genres = genresCsv.split("|").filter { it.isNotBlank() },
        sources = sourcesCsv.split("|")
            .mapNotNull { runCatching { EventSource.valueOf(it) }.getOrNull() }
            .toSet()
    )

    companion object {
        fun fromDomain(event: ConcertEvent, cacheKey: String, nowMs: Long): CachedConcertEntity =
            CachedConcertEntity(
                id = "${cacheKey}_${event.id}",
                cacheKey = cacheKey,
                artistName = event.artistName,
                supportingArtistsCsv = event.supportingArtists.joinToString("|"),
                eventName = event.eventName,
                venueName = event.venueName,
                city = event.city,
                stateOrCountry = event.stateOrCountry,
                latitude = event.latitude,
                longitude = event.longitude,
                distanceMiles = event.distanceMiles,
                localDate = event.localDate,
                localTime = event.localTime,
                dateTimeIso = event.dateTimeIso,
                minPrice = event.priceInfo?.minPrice,
                maxPrice = event.priceInfo?.maxPrice,
                averagePrice = event.priceInfo?.averagePrice,
                currency = event.priceInfo?.currency ?: "USD",
                ticketUrl = event.ticketUrl,
                imageUrl = event.imageUrl,
                genresCsv = event.genres.joinToString("|"),
                sourcesCsv = event.sources.joinToString("|") { it.name },
                cachedAtEpochMs = nowMs
            )
    }
}

@Dao
interface CachedConcertDao {
    @Query("SELECT * FROM cached_concerts WHERE cacheKey = :cacheKey")
    suspend fun getByCacheKey(cacheKey: String): List<CachedConcertEntity>

    @Query("DELETE FROM cached_concerts WHERE cacheKey = :cacheKey")
    suspend fun deleteByCacheKey(cacheKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedConcertEntity>)
}
