package com.concertwhiz.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ArtistEntity::class, CachedConcertEntity::class, SongEntity::class],
    version = 6,
    exportSchema = false
)
abstract class ConcertWhizDatabase : RoomDatabase() {
    abstract fun artistDao(): ArtistDao
    abstract fun cachedConcertDao(): CachedConcertDao
    abstract fun songDao(): SongDao
}
