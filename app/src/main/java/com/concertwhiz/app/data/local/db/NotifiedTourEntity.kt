package com.concertwhiz.app.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "notified_tours")
data class NotifiedTourEntity(
    @PrimaryKey val eventId: String,
    val artistName: String,
    val eventName: String,
    val localDate: String,
    val notifiedAtEpochMs: Long
)

@Dao
interface NotifiedTourDao {
    @Query("SELECT eventId FROM notified_tours")
    suspend fun getAllNotifiedEventIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<NotifiedTourEntity>)

    @Query("DELETE FROM notified_tours WHERE notifiedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long)

    @Query("DELETE FROM notified_tours")
    suspend fun clearAll()
}
