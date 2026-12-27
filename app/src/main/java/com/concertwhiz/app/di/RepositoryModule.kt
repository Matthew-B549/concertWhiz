package com.concertwhiz.app.di

import com.concertwhiz.app.data.remote.provider.ConcertEventProvider
import com.concertwhiz.app.data.remote.seatgeek.SeatGeekProvider
import com.concertwhiz.app.data.remote.songkick.SongkickProvider
import com.concertwhiz.app.data.repository.ArtistRepositoryImpl
import com.concertwhiz.app.data.repository.SettingsRepositoryImpl
import com.concertwhiz.app.data.repository.UnifiedConcertRepositoryImpl
import com.concertwhiz.app.domain.repository.ArtistRepository
import com.concertwhiz.app.domain.repository.ConcertRepository
import com.concertwhiz.app.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindConcertRepository(impl: UnifiedConcertRepositoryImpl): ConcertRepository

    @Binds
    @Singleton
    abstract fun bindArtistRepository(impl: ArtistRepositoryImpl): ArtistRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @IntoSet
    abstract fun bindSeatGeekProvider(impl: SeatGeekProvider): ConcertEventProvider

    @Binds
    @IntoSet
    abstract fun bindSongkickProvider(impl: SongkickProvider): ConcertEventProvider
}
