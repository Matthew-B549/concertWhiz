package com.concertwhiz.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.concertwhiz.app.domain.model.LocationSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "concert_whiz_prefs")

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val CITY_NAME = stringPreferencesKey("city_name")
        val REGION = stringPreferencesKey("region")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val RADIUS_MILES = intPreferencesKey("radius_miles")
        val USE_CURRENT_LOCATION = booleanPreferencesKey("use_current_location")
        val LASTFM_USERNAME = stringPreferencesKey("lastfm_username")
        val USE_MOCK_DATA = booleanPreferencesKey("use_mock_data")
        val TOUR_NOTIFICATIONS_ENABLED = booleanPreferencesKey("tour_notifications_enabled")
        val NOTIFY_PINNED_ARTISTS_ONLY = booleanPreferencesKey("notify_pinned_artists_only")
    }

    val settingsFlow: Flow<LocationSettings> = context.dataStore.data.map { prefs ->
        LocationSettings(
            cityName = prefs[Keys.CITY_NAME] ?: "Austin",
            region = prefs[Keys.REGION] ?: "TX",
            latitude = prefs[Keys.LATITUDE] ?: 30.2672,
            longitude = prefs[Keys.LONGITUDE] ?: -97.7431,
            radiusMiles = prefs[Keys.RADIUS_MILES] ?: 50,
            useCurrentLocation = prefs[Keys.USE_CURRENT_LOCATION] ?: false,
            lastFmUsername = prefs[Keys.LASTFM_USERNAME] ?: "",
            useMockData = prefs[Keys.USE_MOCK_DATA] ?: false,
            tourNotificationsEnabled = prefs[Keys.TOUR_NOTIFICATIONS_ENABLED] ?: true,
            notifyPinnedArtistsOnly = prefs[Keys.NOTIFY_PINNED_ARTISTS_ONLY] ?: false
        )
    }

    suspend fun updateLocation(
        cityName: String,
        region: String,
        latitude: Double,
        longitude: Double,
        useCurrentLocation: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CITY_NAME] = cityName
            prefs[Keys.REGION] = region
            prefs[Keys.LATITUDE] = latitude
            prefs[Keys.LONGITUDE] = longitude
            prefs[Keys.USE_CURRENT_LOCATION] = useCurrentLocation
        }
    }

    suspend fun updateRadiusMiles(radiusMiles: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RADIUS_MILES] = radiusMiles.coerceIn(10, 200)
        }
    }

    suspend fun updateLastFmUsername(username: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LASTFM_USERNAME] = username.trim()
        }
    }

    suspend fun updateUseMockData(useMockData: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_MOCK_DATA] = useMockData
        }
    }

    suspend fun updateTourNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOUR_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun updateNotifyPinnedArtistsOnly(pinnedOnly: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NOTIFY_PINNED_ARTISTS_ONLY] = pinnedOnly
        }
    }
}
