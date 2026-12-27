package com.concertwhiz.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.AffinityMatch
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.repository.ArtistRepository
import com.concertwhiz.app.domain.repository.ConcertRepository
import com.concertwhiz.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val events: List<ConcertEvent> = emptyList(),
    val selectedFilter: AffinityMatch? = null,
    val location: LocationSettings = LocationSettings(),
    val followedArtistCount: Int = 0,
    val isMockModeActive: Boolean = false,
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val filteredEvents: List<ConcertEvent>
        get() = if (selectedFilter == null) events else events.filter { it.affinityMatch == selectedFilter }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val concertRepository: ConcertRepository,
    private val artistRepository: ArtistRepository,
    private val settingsRepository: SettingsRepository,
    private val apiKeyProvider: ApiKeyProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            artistRepository.seedDemoArtistsIfEmpty()
            artistRepository.startBackgroundArtworkSync()
        }
        observeInputsAndLoad()
    }

    private fun observeInputsAndLoad() {
        viewModelScope.launch {
            combine(
                settingsRepository.observeSettings(),
                artistRepository.observeAllArtists()
            ) { settings, artists -> settings to artists }
                .collect { (settings, artists) ->
                    loadConcerts(settings, artists, forceRefresh = false)
                }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val (settings, artists) = combine(
                settingsRepository.observeSettings(),
                artistRepository.observeAllArtists()
            ) { settings, artists -> settings to artists }.first()
            loadConcerts(settings, artists, forceRefresh = true)
        }
    }

    fun selectFilter(filter: AffinityMatch?) {
        _uiState.update { it.copy(selectedFilter = if (it.selectedFilter == filter) null else filter) }
    }

    private suspend fun loadConcerts(
        settings: LocationSettings,
        artists: List<com.concertwhiz.app.domain.model.ArtistProfile>,
        forceRefresh: Boolean
    ) {
        val mockActive = settings.useMockData || !apiKeyProvider.hasAnyConcertProviderKey
        _uiState.update {
            it.copy(
                isLoading = true,
                location = settings,
                followedArtistCount = artists.size,
                isMockModeActive = mockActive,
                errorMessage = null
            )
        }

        when (val result = concertRepository.getRecommendedConcerts(settings, artists, forceRefresh)) {
            is AppResult.Success -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        events = result.data,
                        warnings = result.warnings,
                        errorMessage = null
                    )
                }
            }
            is AppResult.Error -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.error.userMessage
                    )
                }
            }
        }
    }
}
