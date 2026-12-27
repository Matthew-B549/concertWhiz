package com.concertwhiz.app.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.SongProfile
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "songs",
    indices = [Index(value = ["normalizedKey"], unique = true)]
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artistName: String,
    val albumTitle: String?,
    val normalizedKey: String,
    val playCount: Int,
    val source: String,
    val artworkUrl: String? = null,
    val youtubeVideoId: String? = null
) {
    fun toDomain(): SongProfile = SongProfile(
        id = id,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        normalizedKey = normalizedKey,
        playCount = playCount,
        source = runCatching { ArtistSource.valueOf(source) }
            .getOrDefault(ArtistSource.AUTO_TRACKED),
        artworkUrl = artworkUrl,
        youtubeVideoId = youtubeVideoId
    )

    companion object {
        fun fromDomain(song: SongProfile): SongEntity = SongEntity(
            id = song.id,
            title = song.title,
            artistName = song.artistName,
            albumTitle = song.albumTitle,
            normalizedKey = song.normalizedKey,
            playCount = song.playCount,
            source = song.source.name,
            artworkUrl = song.artworkUrl,
            youtubeVideoId = song.youtubeVideoId
        )
    }
}

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY playCount DESC, artistName ASC, title ASC")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE artworkUrl IS NULL OR artworkUrl = '' LIMIT :limit")
    suspend fun findMissingArtwork(limit: Int = 25): List<SongEntity>

    @Query("SELECT * FROM songs WHERE normalizedKey = :normalizedKey LIMIT 1")
    suspend fun findByNormalizedKey(normalizedKey: String): SongEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SongEntity): Long

    @Query("UPDATE songs SET artworkUrl = :artworkUrl WHERE id = :songId")
    suspend fun updateArtwork(songId: Long, artworkUrl: String)

    @Query("DELETE FROM songs WHERE id = :songId")
    suspend fun deleteById(songId: Long)
}
