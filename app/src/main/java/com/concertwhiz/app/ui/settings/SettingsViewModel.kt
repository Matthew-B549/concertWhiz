package com.concertwhiz.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.location.LocationHelper
import com.concertwhiz.app.core.notification.TourAlertCheckResult
import com.concertwhiz.app.core.notification.TourAlertManager
import com.concertwhiz.app.core.notification.TourNotificationHelper
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: LocationSettings = LocationSettings(),
    val cityQuery: String = "",
    val isResolvingLocation: Boolean = false,
    val isCheckingTours: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val hasSeatGeekKey: Boolean = false,
    val hasSongkickKey: Boolean = false,
    val hasSetlistFmKey: Boolean = false,
    val hasAnyConcertProviderKey: Boolean = false
)

data class PresetCity(
    val city: String,
    val region: String,
    val lat: Double,
    val lng: Double
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val locationHelper: LocationHelper,
    private val apiKeyProvider: ApiKeyProvider,
    private val tourAlertManager: TourAlertManager,
    private val tourNotificationHelper: TourNotificationHelper
) : ViewModel() {

    val presetCities = listOf(
        PresetCity("Austin", "TX", 30.2672, -97.7431),
        PresetCity("New York", "NY", 40.7128, -74.0060),
        PresetCity("Los Angeles", "CA", 34.0522, -118.2437),
        PresetCity("Chicago", "IL", 41.8781, -87.6298),
        PresetCity("Seattle", "WA", 47.6062, -122.3321),
        PresetCity("Nashville", "TN", 36.1627, -86.7816),
        PresetCity("London", "UK", 51.5074, -0.1278)
    )

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            hasSeatGeekKey = apiKeyProvider.hasSeatGeekKey,
            hasSongkickKey = apiKeyProvider.hasSongkickKey,
            hasSetlistFmKey = apiKeyProvider.hasSetlistFmKey,
            hasAnyConcertProviderKey = apiKeyProvider.hasAnyConcertProviderKey
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun onCityQueryChange(query: String) {
        _uiState.update { it.copy(cityQuery = query) }
    }

    fun searchAndSetCity() {
        val query = _uiState.value.cityQuery.trim()
        if (query.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingLocation = true, errorMessage = null, statusMessage = null) }
            val resolved = locationHelper.geocodeCity(query)
            if (resolved != null) {
                settingsRepository.updateLocation(
                    cityName = resolved.cityName,
                    region = resolved.region,
                    latitude = resolved.latitude,
                    longitude = resolved.longitude,
                    useCurrentLocation = false
                )
                _uiState.update {
                    it.copy(
                        isResolvingLocation = false,
                        cityQuery = "",
                        statusMessage = "Target area set to ${resolved.cityName}, ${resolved.region}."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isResolvingLocation = false,
                        errorMessage = "Could not find \"$query\". Try including state or country (e.g., \"Denver, CO\")."
                    )
                }
            }
        }
    }

    fun selectPresetCity(preset: PresetCity) {
        viewModelScope.launch {
            settingsRepository.updateLocation(
                cityName = preset.city,
                region = preset.region,
                latitude = preset.lat,
                longitude = preset.lng,
                useCurrentLocation = false
            )
            _uiState.update {
                it.copy(
                    statusMessage = "Target area set to ${preset.city}, ${preset.region}.",
                    errorMessage = null
                )
            }
        }
    }

    fun useCurrentGpsLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingLocation = true, errorMessage = null, statusMessage = null) }
            val resolved = locationHelper.getCurrentLocation()
            if (resolved != null) {
                settingsRepository.updateLocation(
                    cityName = resolved.cityName,
                    region = resolved.region,
                    latitude = resolved.latitude,
                    longitude = resolved.longitude,
                    useCurrentLocation = true
                )
                _uiState.update {
                    it.copy(
                        isResolvingLocation = false,
                        statusMessage = "Updated to current GPS location: ${resolved.cityName}, ${resolved.region}."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isResolvingLocation = false,
                        errorMessage = "Unable to fetch GPS location. Ensure location services & permissions are enabled."
                    )
                }
            }
        }
    }

    fun onRadiusChange(radiusMiles: Int) {
        val clamped = radiusMiles.coerceIn(10, 200)
        viewModelScope.launch {
            settingsRepository.updateRadiusMiles(clamped)
        }
    }

    fun onMockModeToggle(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateUseMockData(enabled)
        }
    }

    fun onTourNotificationsToggle(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateTourNotificationsEnabled(enabled)
            tourAlertManager.syncSchedule(enabled)
            val message = when {
                !enabled -> "Upcoming tour notifications turned off."
                !apiKeyProvider.hasAnyConcertProviderKey ->
                    "Tour notifications enabled. Live alerts will activate once a concert API key is configured."
                else -> "Tour notifications enabled. We'll check for upcoming tours in the background."
            }
            _uiState.update { it.copy(statusMessage = message, errorMessage = null) }
        }
    }

    fun onNotifyPinnedOnlyToggle(pinnedOnly: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateNotifyPinnedArtistsOnly(pinnedOnly)
        }
    }

    fun onNotificationPermissionDenied() {
        _uiState.update {
            it.copy(
                errorMessage = "Notification permission was denied. Enable notifications in Android Settings to receive tour alerts.",
                statusMessage = null
            )
        }
    }

    fun checkForFavoriteToursNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingTours = true, statusMessage = null, errorMessage = null) }
            when (val result = tourAlertManager.checkAndNotify(ignoreDisabledFlag = true)) {
                is TourAlertCheckResult.ApiNotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isCheckingTours = false,
                            errorMessage = "No concert API key is configured yet. Add a SeatGeek or Songkick key in local.properties to check live tours."
                        )
                    }
                }
                is TourAlertCheckResult.NotificationPermissionMissing -> {
                    _uiState.update {
                        it.copy(
                            isCheckingTours = false,
                            errorMessage = "Notifications are disabled for Concert Whiz. Grant notification permission to receive tour alerts."
                        )
                    }
                }
                is TourAlertCheckResult.NoNewTours -> {
                    _uiState.update {
                        it.copy(
                            isCheckingTours = false,
                            statusMessage = "Checked upcoming shows — no new tours found for your favorited artists."
                        )
                    }
                }
                is TourAlertCheckResult.Notified -> {
                    val artistsText = result.artistNames.take(3).joinToString(", ")
                    _uiState.update {
                        it.copy(
                            isCheckingTours = false,
                            statusMessage = "Sent alert for ${result.count} upcoming show(s): $artistsText."
                        )
                    }
                }
                is TourAlertCheckResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isCheckingTours = false,
                            errorMessage = "Tour check failed: ${result.message}"
                        )
                    }
                }
                is TourAlertCheckResult.Disabled -> {
                    _uiState.update { it.copy(isCheckingTours = false) }
                }
            }
        }
    }

    fun sendTestTourNotification() {
        val posted = tourNotificationHelper.sendTestNotification()
        if (posted) {
            _uiState.update {
                it.copy(
                    statusMessage = "Test tour alert sent. Check your notification shade.",
                    errorMessage = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    errorMessage = "Unable to post notification. Please grant notification permission for Concert Whiz.",
                    statusMessage = null
                )
            }
        }
    }
}
