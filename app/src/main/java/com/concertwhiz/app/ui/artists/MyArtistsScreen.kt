package com.concertwhiz.app.ui.artists

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.concertwhiz.app.core.media.NotificationAccessHelper
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.SongProfile
import com.concertwhiz.app.ui.components.EmptyStateView
import com.concertwhiz.app.ui.components.StatusBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyArtistsScreen(
    viewModel: MyArtistsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var artistPendingDelete by remember { mutableStateOf<ArtistProfile?>(null) }
    var songPendingDelete by remember { mutableStateOf<SongProfile?>(null) }
    var notificationAccessEnabled by remember {
        mutableStateOf(NotificationAccessHelper.isNotificationAccessEnabled(context))
    }

    LifecycleResumeEffect(Unit) {
        notificationAccessEnabled = NotificationAccessHelper.isNotificationAccessEnabled(context)
        onPauseOrDispose { }
    }

    val takeoutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importTakeoutUri(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = "My Data", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "${state.followedArtists.size} artists · ${state.songs.size} songs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            notificationAccessEnabled =
                                NotificationAccessHelper.isNotificationAccessEnabled(context)
                            viewModel.refreshData()
                        },
                        enabled = !state.isRefreshing
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh data and thumbnails"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add artist")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            FilledTonalButton(
                onClick = {
                    takeoutPickerLauncher.launch(
                        arrayOf(
                            "text/html",
                            "text/csv",
                            "text/comma-separated-values",
                            "application/json",
                            "text/plain",
                            "*/*"
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                enabled = !state.isImporting
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import YT Music Takeout (HTML / CSV / JSON)")
            }

            if (!notificationAccessEnabled) {
                OutlinedButton(
                    onClick = { NotificationAccessHelper.openNotificationAccessSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Headphones, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Enable Now Playing Frequency Tracking")
                }
            }

            if (state.isImporting || state.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.statusMessage?.let { msg ->
                StatusBanner(
                    message = msg,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            state.errorMessage?.let { err ->
                StatusBanner(
                    message = err,
                    isWarning = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Artists (${state.followedArtists.size})", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Songs (${state.songs.size})", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Stats", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Timeline", maxLines = 1) }
                )
            }

            if (selectedTab == 0 || selectedTab == 1) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = {
                        Text(
                            if (selectedTab == 0) {
                                "Filter artists or genres..."
                            } else {
                                "Filter songs, artists, or albums..."
                            }
                        )
                    },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear filter")
                            }
                        }
                    }
                )
            }

            when (selectedTab) {
                0 -> ArtistsTabContent(
                    artists = state.filteredArtists,
                    hasQuery = state.searchQuery.isNotBlank(),
                    onArtistClick = viewModel::selectArtist,
                    onTogglePin = viewModel::togglePin,
                    onDelete = { artistPendingDelete = it }
                )
                1 -> SongsTabContent(
                    songs = state.filteredSongs,
                    hasQuery = state.searchQuery.isNotBlank(),
                    onDelete = { songPendingDelete = it }
                )
                2 -> StatsTabContent(
                    stats = state.stats,
                    onGenreClick = { genre ->
                        viewModel.onSearchQueryChange(genre)
                        selectedTab = 0
                    }
                )
                3 -> {
                    val artistArtMap = remember(state.followedArtists) {
                        state.followedArtists
                            .filter { !it.imageUrl.isNullOrBlank() }
                            .associate { it.normalizedName to it.imageUrl!! }
                    }
                    ListeningTimelineTab(
                        records = state.monthlyRecords,
                        artistArtworkByNorm = artistArtMap,
                        onImportTakeoutClick = {
                            takeoutPickerLauncher.launch(
                                arrayOf(
                                    "text/html",
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/json",
                                    "text/plain",
                                    "*/*"
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    state.selectedArtist?.let { artist ->
        ArtistSongsBottomSheet(
            artist = artist,
            songs = state.selectedArtistSongs,
            onDismiss = { viewModel.selectArtist(null) },
            onTogglePin = { viewModel.togglePin(artist) },
            onDeleteSong = { songPendingDelete = it }
        )
    }

    artistPendingDelete?.let { artist ->
        AlertDialog(
            onDismissRequest = { artistPendingDelete = null },
            title = { Text("Remove Artist?") },
            text = {
                Text("Remove \"${artist.name}\" from your tracked artists? You can always add them again later.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeArtist(artist)
                        artistPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { artistPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    songPendingDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { songPendingDelete = null },
            title = { Text("Remove Song?") },
            text = {
                Text("Remove \"${song.title}\" by ${song.artistName} from your tracked songs?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeSong(song)
                        songPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { songPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddDialog) {
        AddArtistDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, genres, pinned ->
                viewModel.addManualArtist(name, genres, pinned)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistSongsBottomSheet(
    artist: ArtistProfile,
    songs: List<SongProfile>,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onDeleteSong: (SongProfile) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThumbnailBox(imageUrl = artist.imageUrl, isArtist = true, sizeDp = 52)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = artist.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${artist.playCount} plays · ${songs.size} songs tracked",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = if (artist.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (artist.isPinned) "Unpin" else "Pin",
                        tint = if (artist.isPinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            if (songs.isEmpty()) {
                Text(
                    text = "No individual songs logged for ${artist.name} yet. Play a track in YouTube Music or re-import your Takeout CSV to populate songs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(songs, key = { it.id }) { song ->
                        SongRowCard(song = song, onDelete = { onDeleteSong(song) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsTabContent(
    artists: List<ArtistProfile>,
    hasQuery: Boolean,
    onArtistClick: (ArtistProfile) -> Unit,
    onTogglePin: (ArtistProfile) -> Unit,
    onDelete: (ArtistProfile) -> Unit
) {
    if (artists.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.LibraryMusic,
            title = if (hasQuery) "No matching artists" else "No artists yet",
            subtitle = if (hasQuery) {
                "Try a different search term."
            } else {
                "Tap + to add artists manually, enable Now Playing tracking, or import your YouTube Music Takeout CSV."
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(artists, key = { it.id }) { artist ->
                ArtistRowCard(
                    artist = artist,
                    onClick = { onArtistClick(artist) },
                    onTogglePin = { onTogglePin(artist) },
                    onDelete = { onDelete(artist) }
                )
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun SongsTabContent(
    songs: List<SongProfile>,
    hasQuery: Boolean,
    onDelete: (SongProfile) -> Unit
) {
    if (songs.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.MusicNote,
            title = if (hasQuery) "No matching songs" else "No songs yet",
            subtitle = if (hasQuery) {
                "Try a different song, artist, or album search."
            } else {
                "Import your YouTube Music Takeout CSV or play music with Now Playing enabled to build your frequency-only song list."
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(songs, key = { it.id }) { song ->
                SongRowCard(song = song, onDelete = { onDelete(song) })
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsTabContent(
    stats: TasteStats,
    onGenreClick: (String) -> Unit
) {
    if (stats.totalArtists == 0 && stats.totalSongs == 0) {
        EmptyStateView(
            icon = Icons.Default.BarChart,
            title = "No stats yet",
            subtitle = "Import your YouTube Music Takeout CSV or listen to music to see your top artists and taste breakdown.",
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatMetricCard(
                label = "Artists",
                value = stats.totalArtists.toString(),
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                label = "Songs",
                value = stats.totalSongs.toString(),
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatMetricCard(
                label = "Total Plays",
                value = stats.totalFrequencyScore.toString(),
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                label = "Pinned Favorites",
                value = stats.pinnedCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        // Genres You're Into Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Genres You're Into", style = MaterialTheme.typography.titleLarge)
                if (stats.topGenres.isEmpty()) {
                    Text(
                        text = "Discovering genres for your artists in the background...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val maxGenrePlays = stats.topGenres.maxOf { it.totalPlays }.coerceAtLeast(1)
                    stats.topGenres.take(6).forEach { genre ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onGenreClick(genre.name) },
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = genre.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${genre.sharePercent}% · ${genre.artistCount} artists",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (genre.totalPlays.toFloat() / maxGenrePlays).coerceIn(0.06f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        stats.topGenres.forEach { genre ->
                            AssistChip(
                                onClick = { onGenreClick(genre.name) },
                                label = { Text("${genre.name} (${genre.artistCount})") }
                            )
                        }
                    }
                }
            }
        }

        if (stats.topArtists.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Top Artists by Frequency", style = MaterialTheme.typography.titleLarge)
                    val maxPlays = stats.topArtists.maxOf { it.playCount }.coerceAtLeast(1)
                    stats.topArtists.forEach { artist ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${artist.playCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (artist.playCount.toFloat() / maxPlays).coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (stats.sourceCounts.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Data Sources", style = MaterialTheme.typography.titleLarge)
                    stats.sourceCounts.entries.sortedByDescending { it.value }.forEach { (source, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = source.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "$count artists",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbnailBox(
    imageUrl: String?,
    isArtist: Boolean,
    sizeDp: Int = 46
) {
    if (!imageUrl.isNullOrBlank()) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isArtist) Icons.Default.Person else Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SongRowCard(
    song: SongProfile,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val openInYouTubeMusic = {
        val uri = Uri.parse(song.youtubeMusicUrl())
        val ytMusicIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.youtube.music")
        }
        val opened = runCatching { context.startActivity(ytMusicIntent) }.isSuccess
        if (!opened) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = openInYouTubeMusic),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThumbnailBox(imageUrl = song.artworkUrl, isArtist = false)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOfNotNull(
                    song.artistName,
                    song.albumTitle
                ).joinToString(" · ")
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.source.label} · ${song.playCount}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = openInYouTubeMusic) {
                Icon(
                    imageVector = Icons.Default.PlayCircleOutline,
                    contentDescription = "Open in YouTube Music",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove song",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ArtistRowCard(
    artist: ArtistProfile,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThumbnailBox(imageUrl = artist.imageUrl, isArtist = true)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium
                )
                val metaParts = buildList {
                    add(artist.source.label)
                    if (artist.playCount > 0) add("${artist.playCount} plays")
                    artist.relatedToArtist?.let { add("Similar to $it") }
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (artist.genres.isNotEmpty()) {
                    Text(
                        text = artist.genres.take(3).joinToString(", "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (artist.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (artist.isPinned) "Unpin artist" else "Pin favorite",
                    tint = if (artist.isPinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove artist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddArtistDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, genres: String, isPinned: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var genres by remember { mutableStateOf("") }
    var pinned by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Favorite Artist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Artist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = genres,
                    onValueChange = { genres = it },
                    label = { Text("Genres (optional, comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text("Pin as top priority favorite")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, genres, pinned) },
                enabled = name.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
