package com.concertwhiz.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.concertwhiz.app.data.local.db.ArtistDao
import com.concertwhiz.app.data.local.db.CachedConcertDao
import com.concertwhiz.app.data.local.db.ConcertWhizDatabase
import com.concertwhiz.app.data.local.db.MonthlyListeningDao
import com.concertwhiz.app.data.local.db.NotifiedTourDao
import com.concertwhiz.app.data.local.db.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `listening_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `artistName` TEXT NOT NULL,
                    `trackTitle` TEXT NOT NULL,
                    `sourceApp` TEXT NOT NULL,
                    `playedAtEpochMs` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `listening_history`")
        }
    }

    private val MIGRATION_1_3 = object : Migration(1, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `listening_history`")
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `songs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artistName` TEXT NOT NULL,
                    `albumTitle` TEXT,
                    `normalizedKey` TEXT NOT NULL,
                    `playCount` INTEGER NOT NULL,
                    `source` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_normalizedKey` ON `songs` (`normalizedKey`)"
            )
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `songs` ADD COLUMN `artworkUrl` TEXT")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `songs` ADD COLUMN `youtubeVideoId` TEXT")
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notified_tours` (
                    `eventId` TEXT NOT NULL,
                    `artistName` TEXT NOT NULL,
                    `eventName` TEXT NOT NULL,
                    `localDate` TEXT NOT NULL,
                    `notifiedAtEpochMs` INTEGER NOT NULL,
                    PRIMARY KEY(`eventId`)
                )
                """.trimIndent()
            )
        }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `monthly_listening` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `yearMonth` TEXT NOT NULL,
                    `itemType` TEXT NOT NULL,
                    `normalizedKey` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `artistName` TEXT NOT NULL,
                    `playCount` INTEGER NOT NULL,
                    `artworkUrl` TEXT,
                    `youtubeVideoId` TEXT
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_monthly_listening_yearMonth_itemType_normalizedKey` ON `monthly_listening` (`yearMonth`, `itemType`, `normalizedKey`)"
            )
        }
    }

    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Clean up any false-positive pre-2018 dates parsed from song titles in v8
            db.execSQL("DELETE FROM `monthly_listening` WHERE `yearMonth` < '2018-01'")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ConcertWhizDatabase =
        Room.databaseBuilder(
            context,
            ConcertWhizDatabase::class.java,
            "concert_whiz.db"
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_1_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9
            )
            .build()

    @Provides
    fun provideArtistDao(db: ConcertWhizDatabase): ArtistDao = db.artistDao()

    @Provides
    fun provideCachedConcertDao(db: ConcertWhizDatabase): CachedConcertDao = db.cachedConcertDao()

    @Provides
    fun provideSongDao(db: ConcertWhizDatabase): SongDao = db.songDao()

    @Provides
    fun provideNotifiedTourDao(db: ConcertWhizDatabase): NotifiedTourDao = db.notifiedTourDao()

    @Provides
    fun provideMonthlyListeningDao(db: ConcertWhizDatabase): MonthlyListeningDao =
        db.monthlyListeningDao()
}
