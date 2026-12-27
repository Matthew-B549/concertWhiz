package com.concertwhiz.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.repository.ArtistRepository
import com.concertwhiz.app.domain.repository.ConcertRepository
import com.concertwhiz.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val selectedGenre: String? = null,
    val isSearching: Boolean = false,
    val results: List<ConcertEvent> = emptyList(),
    val location: LocationSettings = LocationSettings(),
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null,
    val hasSearched: Boolean = false
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val concertRepository: ConcertRepository,
    private val artistRepository: ArtistRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val popularGenres = listOf(
        "Rock", "Indie", "Pop", "Hip-Hop", "Electronic", "Jazz", "Metal", "Country", "Folk", "R&B"
    )

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var latestLocation: LocationSettings = LocationSettings()
    private var latestArtists: List<ArtistProfile> = emptyList()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.observeSettings(),
                artistRepository.observeAllArtists()
            ) { settings, artists -> settings to artists }
                .collect { (settings, artists) ->
                    latestLocation = settings
                    latestArtists = artists
                    _uiState.update { it.copy(location = settings) }
                    if (_uiState.value.hasSearched) {
                        executeSearch()
                    }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            executeSearch()
        }
    }

    fun onGenreSelected(genre: String?) {
        val next = if (_uiState.value.selectedGenre == genre) null else genre
        _uiState.update { it.copy(selectedGenre = next) }
        executeSearch()
    }

    fun submitSearch() {
        searchJob?.cancel()
        executeSearch()
    }

    private fun executeSearch() {
        val state = _uiState.value
        if (state.query.isBlank() && state.selectedGenre == null) {
            _uiState.update { it.copy(results = emptyList(), hasSearched = false, errorMessage = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, hasSearched = true, errorMessage = null) }
            when (
                val result = concertRepository.searchConcerts(
                    query = state.query.trim(),
                    genre = state.selectedGenre,
                    location = latestLocation,
                    artists = latestArtists
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            results = result.data,
                            warnings = result.warnings,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            errorMessage = result.error.userMessage
                        )
                    }
                }
            }
        }
    }
}
