package com.concertwhiz.app.ui.artists

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
import java.net.URLEncoder
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class TimelineBreakdownMode(val label: String) {
    ARTISTS("Top Artists"),
    SONGS("Top Songs"),
    DISCOVERIES("New Artists")
}

private data class MonthSummary(
    val yearMonth: String,
    val totalPlays: Int,
    val uniqueArtists: Int,
    val spotlightPlays: Int
)

private data class ArtistMonthRank(
    val record: MonthlyListeningRecord,
    val previousMonthPlays: Int?,
    val isFirstEverMonth: Boolean
)

@Composable
fun ListeningTimelineTab(
    records: List<MonthlyListeningRecord>,
    artistArtworkByNorm: Map<String, String>,
    onImportTakeoutClick: () -> Unit
) {
    if (records.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Your Listening Timeline",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Track how your favorite artists and songs evolve month by month. Re-import your YouTube Music Takeout (watch-history.html or JSON) to populate past months — duplicates are automatically skipped, and only month/year accuracy is stored.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                FilledTonalButton(onClick = onImportTakeoutClick) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import Takeout History")
                }
            }
        }
        return
    }

    val artistRecords = remember(records) {
        records.filter { it.itemType == ListeningItemType.ARTIST }
    }
    val songRecords = remember(records) {
        records.filter { it.itemType == ListeningItemType.SONG }
    }

    val availableYears = remember(artistRecords) {
        artistRecords.mapNotNull { it.yearMonth.take(4).takeIf { y -> y.length == 4 } }
            .distinct()
            .sortedDescending()
    }
    var selectedYear by remember { mutableStateOf<String?>(null) }

    val filteredArtistRecords = remember(artistRecords, selectedYear) {
        if (selectedYear == null) artistRecords
        else artistRecords.filter { it.yearMonth.startsWith(selectedYear!!) }
    }
    val filteredSongRecords = remember(songRecords, selectedYear) {
        if (selectedYear == null) songRecords
        else songRecords.filter { it.yearMonth.startsWith(selectedYear!!) }
    }

    // Earliest month ever recorded for each artist (across ALL years, so "New Artists" is accurate)
    val firstMonthByArtist = remember(artistRecords) {
        artistRecords
            .groupBy { it.normalizedKey }
            .mapValues { (_, list) -> list.minOf { it.yearMonth } }
    }

    // Top overall artists in current year filter for quick spotlight chips
    val topSpotlightCandidates = remember(filteredArtistRecords) {
        filteredArtistRecords
            .groupBy { it.normalizedKey }
            .map { (norm, list) ->
                Triple(norm, list.first().displayName, list.sumOf { it.playCount })
            }
            .sortedByDescending { it.third }
            .take(12)
    }

    var spotlightArtistNorm by remember { mutableStateOf<String?>(null) }
    val spotlightArtistName = remember(spotlightArtistNorm, filteredArtistRecords) {
        spotlightArtistNorm?.let { norm ->
            filteredArtistRecords.firstOrNull { it.normalizedKey == norm }?.displayName
        }
    }

    val orderedMonths = remember(filteredArtistRecords) {
        filteredArtistRecords.map { it.yearMonth }.distinct().sorted()
    }

    val monthSummaries = remember(orderedMonths, filteredArtistRecords, spotlightArtistNorm) {
        val byMonth = filteredArtistRecords.groupBy { it.yearMonth }
        orderedMonths.map { ym ->
            val list = byMonth[ym].orEmpty()
            MonthSummary(
                yearMonth = ym,
                totalPlays = list.sumOf { it.playCount },
                uniqueArtists = list.size,
                spotlightPlays = if (spotlightArtistNorm != null) {
                    list.firstOrNull { it.normalizedKey == spotlightArtistNorm }?.playCount ?: 0
                } else {
                    0
                }
            )
        }
    }

    var selectedMonthIndex by remember(orderedMonths) {
        mutableIntStateOf((orderedMonths.size - 1).coerceAtLeast(0))
    }
    if (selectedMonthIndex >= orderedMonths.size && orderedMonths.isNotEmpty()) {
        selectedMonthIndex = orderedMonths.size - 1
    }

    val selectedYearMonth = orderedMonths.getOrNull(selectedMonthIndex)
    val previousYearMonth = orderedMonths.getOrNull(selectedMonthIndex - 1)

    var breakdownMode by remember { mutableStateOf(TimelineBreakdownMode.ARTISTS) }

    val selectedMonthArtists = remember(selectedYearMonth, previousYearMonth, filteredArtistRecords, firstMonthByArtist) {
        if (selectedYearMonth == null) emptyList()
        else {
            val prevCounts = if (previousYearMonth != null) {
                filteredArtistRecords
                    .filter { it.yearMonth == previousYearMonth }
                    .associate { it.normalizedKey to it.playCount }
            } else {
                emptyMap()
            }
            filteredArtistRecords
                .filter { it.yearMonth == selectedYearMonth }
                .sortedByDescending { it.playCount }
                .map { rec ->
                    ArtistMonthRank(
                        record = rec,
                        previousMonthPlays = prevCounts[rec.normalizedKey],
                        isFirstEverMonth = firstMonthByArtist[rec.normalizedKey] == selectedYearMonth
                    )
                }
        }
    }

    val selectedMonthSongs = remember(selectedYearMonth, filteredSongRecords, spotlightArtistNorm) {
        if (selectedYearMonth == null) emptyList()
        else {
            val base = filteredSongRecords
                .filter { it.yearMonth == selectedYearMonth }
                .sortedByDescending { it.playCount }
            if (spotlightArtistNorm != null) {
                val targetName = spotlightArtistName
                base.filter {
                    it.normalizedKey.startsWith("$spotlightArtistNorm|") ||
                        (targetName != null && it.artistName.equals(targetName, ignoreCase = true))
                }
            } else {
                base
            }
        }
    }

    val selectedMonthDiscoveries = remember(selectedMonthArtists) {
        selectedMonthArtists.filter { it.isFirstEverMonth }
    }

    val totalPlaysAll = remember(monthSummaries) { monthSummaries.sumOf { it.totalPlays } }
    val peakMonth = remember(monthSummaries) { monthSummaries.maxByOrNull { it.totalPlays } }
    val uniqueArtistsAll = remember(filteredArtistRecords) {
        filteredArtistRecords.map { it.normalizedKey }.distinct().size
    }

    val chartListState = rememberLazyListState()
    LaunchedEffect(selectedMonthIndex, orderedMonths.size) {
        if (orderedMonths.isNotEmpty()) {
            chartListState.animateScrollToItem(selectedMonthIndex.coerceIn(0, orderedMonths.lastIndex))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Year filter row (shown when multiple years exist)
        if (availableYears.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedYear == null,
                            onClick = { selectedYear = null },
                            label = { Text("All Years") }
                        )
                    }
                    items(availableYears) { year ->
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = { selectedYear = if (selectedYear == year) null else year },
                            label = { Text(year) }
                        )
                    }
                }
            }
        }

        // Overview KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimelineKpiCard(
                    value = "$totalPlaysAll",
                    label = "Plays across ${orderedMonths.size} mo",
                    modifier = Modifier.weight(1f)
                )
                TimelineKpiCard(
                    value = peakMonth?.let { formatShortMonth(it.yearMonth) } ?: "—",
                    label = peakMonth?.let { "Peak (${it.totalPlays} plays)" } ?: "Peak Month",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Artist Spotlight selector strip
        if (topSpotlightCandidates.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Track an Artist Over Time",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (spotlightArtistNorm != null) {
                            FilterChip(
                                selected = true,
                                onClick = { spotlightArtistNorm = null },
                                label = { Text("Clear") },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear spotlight",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(topSpotlightCandidates, key = { it.first }) { (norm, name, total) ->
                            val isSelected = spotlightArtistNorm == norm
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    spotlightArtistNorm = if (isSelected) null else norm
                                },
                                label = { Text("$name ($total)") }
                            )
                        }
                    }
                }
            }
        }

        // Spotlight Journey Insight Banner
        if (spotlightArtistNorm != null && spotlightArtistName != null) {
            item {
                val activeMonths = monthSummaries.filter { it.spotlightPlays > 0 }
                val spotlightTotal = activeMonths.sumOf { it.spotlightPlays }
                val spotlightPeak = activeMonths.maxByOrNull { it.spotlightPlays }
                val firstHeard = firstMonthByArtist[spotlightArtistNorm]

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Spotlight: $spotlightArtistName",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        val details = buildList {
                            add("$spotlightTotal plays")
                            firstHeard?.let { add("First heard ${formatFullMonth(it)}") }
                            spotlightPeak?.let {
                                add("Peak ${formatShortMonth(it.yearMonth)} (${it.spotlightPlays}x)")
                            }
                            add("Active ${activeMonths.size}/${monthSummaries.size} mo")
                        }.joinToString(" · ")
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // Interactive Monthly Bar Chart + Scrubber
        item {
            val maxPlays = remember(monthSummaries, spotlightArtistNorm) {
                if (spotlightArtistNorm != null) {
                    monthSummaries.maxOfOrNull { it.spotlightPlays }?.coerceAtLeast(1) ?: 1
                } else {
                    monthSummaries.maxOfOrNull { it.totalPlays }?.coerceAtLeast(1) ?: 1
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (spotlightArtistName != null) {
                                    "$spotlightArtistName · Monthly Plays"
                                } else {
                                    "Monthly Listening Activity"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tap any bar or scrub the slider to explore",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "$uniqueArtistsAll artists",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LazyRow(
                        state = chartListState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        itemsIndexed(monthSummaries, key = { _, item -> item.yearMonth }) { index, summary ->
                            val isSelected = index == selectedMonthIndex
                            val value = if (spotlightArtistNorm != null) {
                                summary.spotlightPlays
                            } else {
                                summary.totalPlays
                            }
                            val targetFraction = (value.toFloat() / maxPlays).coerceIn(0f, 1f)
                            val animatedFraction by animateFloatAsState(
                                targetValue = targetFraction,
                                animationSpec = tween(320),
                                label = "barHeight"
                            )
                            val barColor by animateColorAsState(
                                targetValue = when {
                                    spotlightArtistNorm != null && isSelected -> MaterialTheme.colorScheme.tertiary
                                    spotlightArtistNorm != null -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                },
                                label = "barColor"
                            )

                            Column(
                                modifier = Modifier
                                    .width(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = if (spotlightArtistNorm != null) {
                                                    MaterialTheme.colorScheme.tertiary
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedMonthIndex = index }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$value",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .height(110.dp)
                                        .width(24.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(
                                                if (value > 0) animatedFraction.coerceAtLeast(0.06f) else 0.02f
                                            )
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(barColor)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = formatShortMonth(summary.yearMonth),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Timeline Scrubber + Prev / Next controls
                    if (orderedMonths.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (selectedMonthIndex > 0) selectedMonthIndex--
                                },
                                enabled = selectedMonthIndex > 0
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous month"
                                )
                            }
                            Slider(
                                value = selectedMonthIndex.toFloat(),
                                onValueChange = { selectedMonthIndex = it.roundToInt().coerceIn(0, orderedMonths.lastIndex) },
                                valueRange = 0f..orderedMonths.lastIndex.toFloat(),
                                steps = (orderedMonths.size - 2).coerceAtLeast(0),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (selectedMonthIndex < orderedMonths.lastIndex) selectedMonthIndex++
                                },
                                enabled = selectedMonthIndex < orderedMonths.lastIndex
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next month"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Month Header + Mode Selector
        if (selectedYearMonth != null) {
            val activeSummary = monthSummaries.getOrNull(selectedMonthIndex)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatFullMonth(selectedYearMonth),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeSummary != null) {
                            Text(
                                text = "${activeSummary.totalPlays} plays · ${activeSummary.uniqueArtists} artists",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        TimelineBreakdownMode.entries.forEachIndexed { idx, mode ->
                            val label = when (mode) {
                                TimelineBreakdownMode.DISCOVERIES ->
                                    "${mode.label} (${selectedMonthDiscoveries.size})"
                                else -> mode.label
                            }
                            SegmentedButton(
                                selected = breakdownMode == mode,
                                onClick = { breakdownMode = mode },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = TimelineBreakdownMode.entries.size
                                )
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            when (breakdownMode) {
                TimelineBreakdownMode.ARTISTS -> {
                    val maxMonthArtistPlays = selectedMonthArtists.firstOrNull()?.record?.playCount?.coerceAtLeast(1) ?: 1
                    items(selectedMonthArtists.take(30), key = { "a_${it.record.yearMonth}_${it.record.normalizedKey}" }) { item ->
                        val isSpotlit = spotlightArtistNorm == item.record.normalizedKey
                        TimelineArtistRow(
                            rankItem = item,
                            maxPlays = maxMonthArtistPlays,
                            artworkUrl = artistArtworkByNorm[item.record.normalizedKey] ?: item.record.artworkUrl,
                            isSpotlit = isSpotlit,
                            onClick = {
                                spotlightArtistNorm = if (isSpotlit) null else item.record.normalizedKey
                            }
                        )
                    }
                }

                TimelineBreakdownMode.SONGS -> {
                    if (selectedMonthSongs.isEmpty()) {
                        item {
                            Text(
                                text = "No songs recorded for this selection.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(selectedMonthSongs.take(40), key = { "s_${it.yearMonth}_${it.normalizedKey}" }) { song ->
                            TimelineSongRow(record = song)
                        }
                    }
                }

                TimelineBreakdownMode.DISCOVERIES -> {
                    if (selectedMonthDiscoveries.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = "No brand-new artist discoveries in ${formatFullMonth(selectedYearMonth)} — all artists listened to this month were already in your history.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        val maxDiscPlays = selectedMonthDiscoveries.firstOrNull()?.record?.playCount?.coerceAtLeast(1) ?: 1
                        items(selectedMonthDiscoveries.take(30), key = { "d_${it.record.yearMonth}_${it.record.normalizedKey}" }) { item ->
                            val isSpotlit = spotlightArtistNorm == item.record.normalizedKey
                            TimelineArtistRow(
                                rankItem = item,
                                maxPlays = maxDiscPlays,
                                artworkUrl = artistArtworkByNorm[item.record.normalizedKey] ?: item.record.artworkUrl,
                                isSpotlit = isSpotlit,
                                onClick = {
                                    spotlightArtistNorm = if (isSpotlit) null else item.record.normalizedKey
                                }
                            )
                        }
                    }
                }
            }
        }

        // Privacy note
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Month/year accuracy only — exact dates & timestamps are never stored.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TimelineKpiCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimelineArtistRow(
    rankItem: ArtistMonthRank,
    maxPlays: Int,
    artworkUrl: String?,
    isSpotlit: Boolean,
    onClick: () -> Unit
) {
    val rec = rankItem.record
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSpotlit) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimelineAvatar(imageUrl = artworkUrl, isArtist = true)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = rec.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TrendBadge(
                        current = rec.playCount,
                        previous = rankItem.previousMonthPlays,
                        isFirstEver = rankItem.isFirstEverMonth
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${rec.playCount}x",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSpotlit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { (rec.playCount.toFloat() / maxPlays).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isSpotlit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun TrendBadge(
    current: Int,
    previous: Int?,
    isFirstEver: Boolean
) {
    val (label, container, content) = when {
        isFirstEver -> Triple(
            "NEW",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        previous == null -> return
        current > previous -> Triple(
            "▲ +${current - previous}",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        current < previous -> Triple(
            "▼ ${current - previous}",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> return
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = container
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TimelineSongRow(record: MonthlyListeningRecord) {
    val context = LocalContext.current
    val openInYouTubeMusic = {
        val url = if (!record.youtubeVideoId.isNullOrBlank()) {
            "https://music.youtube.com/watch?v=${record.youtubeVideoId}"
        } else {
            val q = URLEncoder.encode("${record.artistName} ${record.displayName}", "UTF-8")
            "https://music.youtube.com/search?q=$q"
        }
        val uri = Uri.parse(url)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimelineAvatar(imageUrl = record.artworkUrl, isArtist = false)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${record.playCount}x",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            IconButton(onClick = openInYouTubeMusic) {
                Icon(
                    imageVector = Icons.Default.PlayCircleOutline,
                    contentDescription = "Open in YouTube Music",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun TimelineAvatar(imageUrl: String?, isArtist: Boolean) {
    val shape = if (isArtist) CircleShape else RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isArtist) Icons.Default.Person else Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private val shortMonthFormatter = DateTimeFormatter.ofPattern("MMM ''yy", Locale.US)
private val fullMonthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

private fun formatShortMonth(yearMonth: String): String =
    runCatching { YearMonth.parse(yearMonth).format(shortMonthFormatter) }.getOrDefault(yearMonth)

private fun formatFullMonth(yearMonth: String): String =
    runCatching { YearMonth.parse(yearMonth).format(fullMonthFormatter) }.getOrDefault(yearMonth)
