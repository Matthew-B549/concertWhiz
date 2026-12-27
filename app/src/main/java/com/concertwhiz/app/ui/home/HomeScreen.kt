package com.concertwhiz.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.concertwhiz.app.domain.model.AffinityMatch
import com.concertwhiz.app.ui.components.ConcertCard
import com.concertwhiz.app.ui.components.ConcertMapView
import com.concertwhiz.app.ui.components.EmptyStateView
import com.concertwhiz.app.ui.components.StatusBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToArtists: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isMapMode by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(text = "Concert Whiz", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "For You · ${state.location.displayLocation} (${state.location.radiusMiles} mi)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(onClick = { isMapMode = !isMapMode }) {
                    Icon(
                        imageVector = if (isMapMode) Icons.Default.ViewList else Icons.Default.Map,
                        contentDescription = if (isMapMode) "Switch to list view" else "Switch to map view"
                    )
                }
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh concerts")
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = onNavigateToSettings,
                label = { Text("${state.location.displayLocation} · ${state.location.radiusMiles} mi") },
                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) }
            )
            AssistChip(
                onClick = onNavigateToArtists,
                label = { Text("${state.followedArtistCount} artists tracked") }
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = state.selectedFilter == null,
                    onClick = { viewModel.selectFilter(null) },
                    label = { Text("All (${state.events.size})") }
                )
            }
            items(AffinityMatch.entries) { match ->
                val count = state.events.count { it.affinityMatch == match }
                if (count > 0) {
                    FilterChip(
                        selected = state.selectedFilter == match,
                        onClick = { viewModel.selectFilter(match) },
                        label = { Text("${match.label} ($count)") }
                    )
                }
            }
        }

        if (state.isMockModeActive) {
            StatusBanner(
                message = "Demo mode active. Add a SeatGeek API key in local.properties for live shows.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        state.warnings.forEach { warning ->
            StatusBanner(
                message = warning,
                isWarning = true,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        state.errorMessage?.let { error ->
            StatusBanner(
                message = error,
                isWarning = true,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        when {
            state.isLoading && state.events.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            state.filteredEvents.isEmpty() -> {
                EmptyStateView(
                    icon = Icons.Default.MusicOff,
                    title = "No matching concerts found",
                    subtitle = "Try expanding your travel radius in Settings or importing more favorite artists.",
                    actionLabel = "Adjust Location & Radius",
                    onAction = onNavigateToSettings,
                    modifier = Modifier.fillMaxSize()
                )
            }

            isMapMode -> {
                ConcertMapView(
                    events = state.filteredEvents,
                    location = state.location,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.filteredEvents, key = { it.id }) { event ->
                        ConcertCard(event = event)
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
