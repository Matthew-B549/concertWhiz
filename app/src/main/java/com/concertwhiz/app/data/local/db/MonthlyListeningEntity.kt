package com.concertwhiz.app.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "monthly_listening",
    indices = [Index(value = ["yearMonth", "itemType", "normalizedKey"], unique = true)]
)
data class MonthlyListeningEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val yearMonth: String,
    val itemType: String,
    val normalizedKey: String,
    val displayName: String,
    val artistName: String,
    val playCount: Int,
    val artworkUrl: String? = null,
    val youtubeVideoId: String? = null
) {
    fun toDomain(): MonthlyListeningRecord = MonthlyListeningRecord(
        yearMonth = yearMonth,
        itemType = runCatching { ListeningItemType.valueOf(itemType) }
            .getOrDefault(ListeningItemType.ARTIST),
        normalizedKey = normalizedKey,
        displayName = displayName,
        artistName = artistName,
        playCount = playCount,
        artworkUrl = artworkUrl,
        youtubeVideoId = youtubeVideoId
    )

    companion object {
        fun fromDomain(record: MonthlyListeningRecord): MonthlyListeningEntity =
            MonthlyListeningEntity(
                yearMonth = record.yearMonth,
                itemType = record.itemType.name,
                normalizedKey = record.normalizedKey,
                displayName = record.displayName,
                artistName = record.artistName,
                playCount = record.playCount,
                artworkUrl = record.artworkUrl,
                youtubeVideoId = record.youtubeVideoId
            )
    }
}

@Dao
interface MonthlyListeningDao {
    @Query("SELECT * FROM monthly_listening ORDER BY yearMonth ASC, playCount DESC")
    fun observeAll(): Flow<List<MonthlyListeningEntity>>

    @Query(
        "SELECT * FROM monthly_listening WHERE yearMonth = :yearMonth AND itemType = :itemType AND normalizedKey = :normalizedKey LIMIT 1"
    )
    suspend fun findByKey(
        yearMonth: String,
        itemType: String,
        normalizedKey: String
    ): MonthlyListeningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MonthlyListeningEntity): Long
}
