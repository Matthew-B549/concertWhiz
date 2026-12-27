package com.concertwhiz.app.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource

@Entity(
    tableName = "artists",
    indices = [Index(value = ["normalizedName"], unique = true)]
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val normalizedName: String,
    val relationship: String,
    val source: String,
    val isPinned: Boolean,
    val playCount: Int,
    val affinityWeight: Float,
    val relatedToArtist: String?,
    val genresCsv: String,
    val imageUrl: String?,
    val mbid: String?,
    val addedAtEpochMs: Long
) {
    fun toDomain(): ArtistProfile = ArtistProfile(
        id = id,
        name = name,
        normalizedName = normalizedName,
        relationship = runCatching { ArtistRelationship.valueOf(relationship) }
            .getOrDefault(ArtistRelationship.FOLLOWED),
        source = runCatching { ArtistSource.valueOf(source) }
            .getOrDefault(ArtistSource.MANUAL),
        isPinned = isPinned,
        playCount = playCount,
        affinityWeight = affinityWeight,
        relatedToArtist = relatedToArtist,
        genres = genresCsv.split("|").map { it.trim() }.filter { it.isNotBlank() },
        imageUrl = imageUrl,
        mbid = mbid,
        addedAtEpochMs = addedAtEpochMs
    )

    companion object {
        fun fromDomain(profile: ArtistProfile): ArtistEntity = ArtistEntity(
            id = profile.id,
            name = profile.name,
            normalizedName = profile.normalizedName,
            relationship = profile.relationship.name,
            source = profile.source.name,
            isPinned = profile.isPinned,
            playCount = profile.playCount,
            affinityWeight = profile.affinityWeight,
            relatedToArtist = profile.relatedToArtist,
            genresCsv = profile.genres.joinToString("|"),
            imageUrl = profile.imageUrl,
            mbid = profile.mbid,
            addedAtEpochMs = profile.addedAtEpochMs
        )
    }
}
