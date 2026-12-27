package com.concertwhiz.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistDao {
    @Query("SELECT * FROM artists ORDER BY isPinned DESC, affinityWeight DESC, playCount DESC, name ASC")
    fun observeAll(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE relationship = 'FOLLOWED' ORDER BY isPinned DESC, playCount DESC, affinityWeight DESC, name ASC")
    fun observeFollowed(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE relationship = 'SIMILAR' ORDER BY affinityWeight DESC, name ASC")
    fun observeSimilar(): Flow<List<ArtistEntity>>

    @Query("SELECT COUNT(*) FROM artists")
    suspend fun count(): Int

    @Query("SELECT * FROM artists WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): ArtistEntity?

    @Query("SELECT * FROM artists WHERE imageUrl IS NULL OR imageUrl = '' LIMIT :limit")
    suspend fun findMissingArtwork(limit: Int = 25): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE genresCsv = '' ORDER BY playCount DESC LIMIT :limit")
    suspend fun findMissingGenres(limit: Int = 30): List<ArtistEntity>

    @Query("UPDATE artists SET imageUrl = :imageUrl WHERE id = :artistId")
    suspend fun updateImageUrl(artistId: Long, imageUrl: String)

    @Query("UPDATE artists SET genresCsv = :genresCsv WHERE id = :artistId")
    suspend fun updateGenresCsv(artistId: Long, genresCsv: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ArtistEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<ArtistEntity>)

    @Query("UPDATE artists SET isPinned = :pinned WHERE id = :artistId")
    suspend fun updatePinned(artistId: Long, pinned: Boolean)

    @Query("DELETE FROM artists WHERE id = :artistId")
    suspend fun deleteById(artistId: Long)
}
