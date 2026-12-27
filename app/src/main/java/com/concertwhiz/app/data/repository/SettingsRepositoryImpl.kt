package com.concertwhiz.app.data.repository

import com.concertwhiz.app.data.local.datastore.UserPreferencesDataStore
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: UserPreferencesDataStore
) : SettingsRepository {

    override fun observeSettings(): Flow<LocationSettings> = dataStore.settingsFlow

    override suspend fun updateLocation(
        cityName: String,
        region: String,
        latitude: Double,
        longitude: Double,
        useCurrentLocation: Boolean
    ) = dataStore.updateLocation(cityName, region, latitude, longitude, useCurrentLocation)

    override suspend fun updateRadiusMiles(radiusMiles: Int) =
        dataStore.updateRadiusMiles(radiusMiles)

    override suspend fun updateLastFmUsername(username: String) =
        dataStore.updateLastFmUsername(username)

    override suspend fun updateUseMockData(useMockData: Boolean) =
        dataStore.updateUseMockData(useMockData)

    override suspend fun updateTourNotificationsEnabled(enabled: Boolean) =
        dataStore.updateTourNotificationsEnabled(enabled)

    override suspend fun updateNotifyPinnedArtistsOnly(pinnedOnly: Boolean) =
        dataStore.updateNotifyPinnedArtistsOnly(pinnedOnly)
}
