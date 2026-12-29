package com.concertwhiz.app.ui.artists

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.BulkImportStats
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import com.concertwhiz.app.domain.model.SongProfile
import com.concertwhiz.app.domain.model.normalizeArtistName
import com.concertwhiz.app.domain.repository.ArtistRepository
import com.concertwhiz.app.domain.usecase.ParseTakeoutJsonUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class GenreStat(
    val name: String,
    val artistCount: Int,
    val totalPlays: Int,
    val sharePercent: Int
)

data class TasteStats(
    val totalArtists: Int = 0,
    val totalSongs: Int = 0,
    val totalFrequencyScore: Int = 0,
    val pinnedCount: Int = 0,
    val topArtists: List<ArtistProfile> = emptyList(),
    val sourceCounts: Map<ArtistSource, Int> = emptyMap(),
    val topGenres: List<GenreStat> = emptyList()
)

data class MyArtistsUiState(
    val followedArtists: List<ArtistProfile> = emptyList(),
    val similarArtists: List<ArtistProfile> = emptyList(),
    val songs: List<SongProfile> = emptyList(),
    val monthlyRecords: List<MonthlyListeningRecord> = emptyList(),
    val searchQuery: String = "",
    val selectedArtist: ArtistProfile? = null,
    val stats: TasteStats = TasteStats(),
    val isImporting: Boolean = false,
    val isRefreshing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val filteredArtists: List<ArtistProfile>
        get() {
            val q = searchQuery.trim()
            if (q.isBlank()) return followedArtists
            return followedArtists.filter { artist ->
                artist.name.contains(q, ignoreCase = true) ||
                    artist.genres.any { it.contains(q, ignoreCase = true) }
            }
        }

    val filteredSongs: List<SongProfile>
        get() {
            val q = searchQuery.trim()
            if (q.isBlank()) return songs
            return songs.filter { song ->
                song.title.contains(q, ignoreCase = true) ||
                    song.artistName.contains(q, ignoreCase = true) ||
                    (song.albumTitle?.contains(q, ignoreCase = true) == true)
            }
        }

    val selectedArtistSongs: List<SongProfile>
        get() {
            val artist = selectedArtist ?: return emptyList()
            val norm = artist.normalizedName
            return songs.filter { normalizeArtistName(it.artistName) == norm }
        }
}

@HiltViewModel
class MyArtistsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val artistRepository: ArtistRepository,
    private val parseTakeoutJsonUseCase: ParseTakeoutJsonUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyArtistsUiState())
    val uiState: StateFlow<MyArtistsUiState> = _uiState.asStateFlow()

    init {
        artistRepository.startBackgroundArtworkSync()
        viewModelScope.launch {
            combine(
                artistRepository.observeFollowedArtists(),
                artistRepository.observeSimilarArtists(),
                artistRepository.observeAllSongs(),
                artistRepository.observeMonthlyListening()
            ) { followed, similar, songs, monthly ->
                listOf(followed, similar, songs, monthly)
            }.collect { combined ->
                @Suppress("UNCHECKED_CAST")
                val followed = combined[0] as List<ArtistProfile>
                @Suppress("UNCHECKED_CAST")
                val similar = combined[1] as List<ArtistProfile>
                @Suppress("UNCHECKED_CAST")
                val songs = combined[2] as List<SongProfile>
                @Suppress("UNCHECKED_CAST")
                val monthly = combined[3] as List<MonthlyListeningRecord>
                val stats = computeStats(followed, songs)
                _uiState.update { current ->
                    val updatedSelected = current.selectedArtist?.let { sel ->
                        followed.firstOrNull { it.id == sel.id }
                    }
                    current.copy(
                        followedArtists = followed,
                        similarArtists = similar,
                        songs = songs,
                        monthlyRecords = monthly,
                        selectedArtist = updatedSelected,
                        stats = stats
                    )
                }
            }
        }
    }

    private fun computeStats(
        followed: List<ArtistProfile>,
        songs: List<SongProfile>
    ): TasteStats {
        val totalPlays = followed.sumOf { it.playCount }
        val pinnedCount = followed.count { it.isPinned }
        val topArtists = followed
            .sortedWith(compareByDescending<ArtistProfile> { it.playCount }.thenByDescending { it.affinityWeight })
            .take(8)
        val sourceCounts = followed.groupingBy { it.source }.eachCount()
        val genreMap = LinkedHashMap<String, Pair<Int, Int>>() // genre -> (artistCount, totalPlays)
        for (artist in followed) {
            val weight = artist.playCount.coerceAtLeast(1)
            artist.genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { genre ->
                val cur = genreMap[genre] ?: (0 to 0)
                genreMap[genre] = (cur.first + 1) to (cur.second + weight)
            }
        }
        val totalGenrePlays = genreMap.values.sumOf { it.second }.coerceAtLeast(1)
        val topGenres = genreMap.entries
            .sortedByDescending { it.value.second }
            .take(10)
            .map { (genre, counts) ->
                GenreStat(
                    name = genre,
                    artistCount = counts.first,
                    totalPlays = counts.second,
                    sharePercent = ((counts.second * 100.0) / totalGenrePlays).toInt().coerceAtLeast(1)
                )
            }

        return TasteStats(
            totalArtists = followed.size,
            totalSongs = songs.size,
            totalFrequencyScore = totalPlays,
            pinnedCount = pinnedCount,
            topArtists = topArtists,
            sourceCounts = sourceCounts,
            topGenres = topGenres
        )
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectArtist(artist: ArtistProfile?) {
        _uiState.update { it.copy(selectedArtist = artist) }
    }

    fun refreshData() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null, statusMessage = null) }
            withContext(Dispatchers.IO) {
                runCatching { artistRepository.refreshMissingArtwork() }
            }
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    statusMessage = "Syncing missing thumbnails automatically in the background."
                )
            }
        }
    }

    fun addManualArtist(name: String, genreInput: String, isPinned: Boolean) {
        val cleaned = name.trim()
        if (cleaned.isBlank()) return
        val genres = genreInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
        viewModelScope.launch {
            artistRepository.addManualArtist(cleaned, genres, isPinned)
            _uiState.update {
                it.copy(statusMessage = "Added \"$cleaned\" to your artists.", errorMessage = null)
            }
        }
    }

    fun togglePin(artist: ArtistProfile) {
        viewModelScope.launch {
            artistRepository.togglePin(artist.id, !artist.isPinned)
        }
    }

    fun removeArtist(artist: ArtistProfile) {
        viewModelScope.launch {
            artistRepository.removeArtist(artist.id)
            _uiState.update {
                it.copy(statusMessage = "Removed \"${artist.name}\".", errorMessage = null)
            }
        }
    }

    fun removeSong(song: SongProfile) {
        viewModelScope.launch {
            artistRepository.removeSong(song.id)
        }
    }

    fun importTakeoutUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null, statusMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        parseTakeoutJsonUseCase.parse(stream)
                    } ?: AppResult.Error(
                        com.concertwhiz.app.core.util.AppError.ParseError("Unable to open selected file.")
                    )
                }.getOrElse { ex ->
                    AppResult.Error(
                        com.concertwhiz.app.core.util.AppError.ParseError(ex.message ?: "File read error")
                    )
                }
            }

            when (result) {
                is AppResult.Success -> {
                    val parsed = result.data
                    val artistStats = artistRepository.bulkImportArtists(parsed.topArtists)
                    val songStats = if (parsed.songs.isNotEmpty()) {
                        artistRepository.bulkImportSongs(parsed.songs)
                    } else {
                        BulkImportStats()
                    }
                    val monthlyStats = if (parsed.monthlyRecords.isNotEmpty()) {
                        artistRepository.bulkImportMonthlyListening(parsed.monthlyRecords)
                    } else {
                        BulkImportStats()
                    }
                    artistRepository.startBackgroundArtworkSync()

                    val nothingChanged = artistStats.added == 0 &&
                        artistStats.updated == 0 &&
                        songStats.added == 0 &&
                        songStats.updated == 0 &&
                        monthlyStats.added == 0 &&
                        monthlyStats.updated == 0

                    val message = if (nothingChanged) {
                        "Already imported — no new artists, songs, or timeline entries added (duplicates skipped)."
                    } else {
                        val parts = buildList {
                            if (artistStats.added > 0) add("${artistStats.added} new artists")
                            if (artistStats.updated > 0) add("${artistStats.updated} updated artists")
                            if (songStats.added > 0) add("${songStats.added} new songs")
                            if (songStats.updated > 0) add("${songStats.updated} updated songs")
                            val timelineChanges = monthlyStats.added + monthlyStats.updated
                            if (timelineChanges > 0) add("$timelineChanges timeline entries")
                        }
                        val skippedTotal = artistStats.skipped + songStats.skipped + monthlyStats.skipped
                        val suffix = if (skippedTotal > 0) " (duplicates skipped)" else ""
                        "Imported ${parts.joinToString(", ")} from YouTube Music$suffix."
                    }

                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusMessage = message,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            errorMessage = result.error.userMessage
                        )
                    }
                }
            }
        }
    }
}
