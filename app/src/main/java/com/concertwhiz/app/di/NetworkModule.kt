package com.concertwhiz.app.di

import com.concertwhiz.app.data.remote.artwork.ItunesArtworkApi
import com.concertwhiz.app.data.remote.lastfm.LastFmApi
import com.concertwhiz.app.data.remote.seatgeek.SeatGeekApi
import com.concertwhiz.app.data.remote.setlistfm.SetlistFmApi
import com.concertwhiz.app.data.remote.songkick.SongkickApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private fun buildRetrofit(baseUrl: String, client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideLastFmApi(client: OkHttpClient, json: Json): LastFmApi =
        buildRetrofit("https://ws.audioscrobbler.com/", client, json)
            .create(LastFmApi::class.java)

    @Provides
    @Singleton
    fun provideSeatGeekApi(client: OkHttpClient, json: Json): SeatGeekApi =
        buildRetrofit("https://api.seatgeek.com/", client, json)
            .create(SeatGeekApi::class.java)

    @Provides
    @Singleton
    fun provideSongkickApi(client: OkHttpClient, json: Json): SongkickApi =
        buildRetrofit("https://api.songkick.com/", client, json)
            .create(SongkickApi::class.java)

    @Provides
    @Singleton
    fun provideSetlistFmApi(client: OkHttpClient, json: Json): SetlistFmApi =
        buildRetrofit("https://api.setlist.fm/", client, json)
            .create(SetlistFmApi::class.java)

    @Provides
    @Singleton
    fun provideItunesArtworkApi(client: OkHttpClient, json: Json): ItunesArtworkApi =
        buildRetrofit("https://itunes.apple.com/", client, json)
            .create(ItunesArtworkApi::class.java)
}
