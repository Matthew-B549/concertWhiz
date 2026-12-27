package com.concertwhiz.app.domain.usecase

import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.SongProfile
import com.concertwhiz.app.domain.model.TakeoutImportResult
import com.concertwhiz.app.domain.model.normalizeArtistName
import com.concertwhiz.app.domain.model.normalizeSongKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class TakeoutWatchEntry(
    val header: String? = null,
    val title: String? = null,
    val subtitles: List<TakeoutSubtitle>? = null
)

@Serializable
private data class TakeoutSubtitle(
    val name: String? = null
)

/**
 * Client-side parser for Google Takeout YouTube Music exports.
 *
 * Supports both:
 * 1. CSV library exports (e.g. `music library songs.csv` with `Song Title`, `Album Title`, `Artist Name 1`)
 * 2. JSON history exports (e.g. `watch-history.json` / `music-history.json`)
 *
 * Aggregates artist and song frequency counts without storing any per-play timestamps.
 */
@Singleton
class ParseTakeoutJsonUseCase @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(inputStream: InputStream, maxArtists: Int = 150): AppResult<TakeoutImportResult> {
        val rawText = runCatching { inputStream.bufferedReader().use { it.readText() } }
            .getOrElse { return AppResult.Error(AppError.ParseError(it.message ?: "Unable to read file.")) }
        return parseString(rawText, maxArtists)
    }

    fun parseString(rawContent: String, maxArtists: Int = 150): AppResult<TakeoutImportResult> {
        val trimmed = rawContent.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) {
            return AppResult.Error(AppError.ParseError("The selected Takeout file is empty."))
        }
        return if (trimmed.startsWith("[")) {
            parseJsonHistory(trimmed, maxArtists)
        } else {
            parseCsvLibrary(trimmed, maxArtists)
        }
    }

    private fun parseCsvLibrary(rawCsv: String, maxArtists: Int): AppResult<TakeoutImportResult> {
        val lines = rawCsv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) {
            return AppResult.Error(AppError.ParseError("CSV file has no song rows."))
        }

        val headerColumns = parseCsvRow(lines.first()).map { it.trim() }
        val videoIdColIndex = headerColumns.indexOfFirst { col ->
            col.equals("Video ID", ignoreCase = true)
        }
        val artistColIndex = headerColumns.indexOfFirst { col ->
            col.equals("Artist Name 1", ignoreCase = true) ||
                col.equals("Artist Name", ignoreCase = true) ||
                col.equals("Artist", ignoreCase = true)
        }
        val titleColIndex = headerColumns.indexOfFirst { col ->
            col.equals("Song Title", ignoreCase = true) ||
                col.equals("Title", ignoreCase = true)
        }
        val albumColIndex = headerColumns.indexOfFirst { col ->
            col.equals("Album Title", ignoreCase = true) ||
                col.equals("Album", ignoreCase = true)
        }

        if (artistColIndex == -1) {
            return AppResult.Error(
                AppError.ParseError(
                    "Could not find an 'Artist Name 1' column. Pick 'music library songs.csv' from Takeout -> music (library and uploads)."
                )
            )
        }

        val countsByNorm = LinkedHashMap<String, Pair<String, Int>>()
        val songsByKey = LinkedHashMap<String, SongProfile>()
        var totalSongs = 0

        for (line in lines.drop(1)) {
            val cols = parseCsvRow(line)
            val rawArtist = cols.getOrNull(artistColIndex)?.trim().orEmpty()
            val artistName = cleanArtistName(rawArtist)
            if (artistName.isBlank()) continue

            val norm = normalizeArtistName(artistName)
            if (norm.isBlank()) continue

            totalSongs++
            val existing = countsByNorm[norm]
            countsByNorm[norm] = if (existing == null) {
                artistName to 1
            } else {
                existing.first to (existing.second + 1)
            }

            if (titleColIndex != -1) {
                val songTitle = cols.getOrNull(titleColIndex)?.trim().orEmpty()
                val albumTitle = if (albumColIndex != -1) {
                    cols.getOrNull(albumColIndex)?.trim()?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val videoId = if (videoIdColIndex != -1) {
                    cols.getOrNull(videoIdColIndex)?.trim()?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val thumbUrl = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                if (songTitle.isNotBlank()) {
                    val key = normalizeSongKey(artistName, songTitle)
                    val existingSong = songsByKey[key]
                    songsByKey[key] = if (existingSong == null) {
                        SongProfile(
                            title = songTitle,
                            artistName = artistName,
                            albumTitle = albumTitle,
                            normalizedKey = key,
                            playCount = 1,
                            source = ArtistSource.YOUTUBE_TAKEOUT,
                            artworkUrl = thumbUrl,
                            youtubeVideoId = videoId
                        )
                    } else {
                        existingSong.copy(
                            playCount = existingSong.playCount + 1,
                            artworkUrl = existingSong.artworkUrl ?: thumbUrl,
                            youtubeVideoId = existingSong.youtubeVideoId ?: videoId
                        )
                    }
                }
            }
        }

        return buildResult(countsByNorm, songsByKey.values.toList(), totalSongs, maxArtists)
    }

    private fun parseJsonHistory(rawJson: String, maxArtists: Int): AppResult<TakeoutImportResult> {
        val entries = runCatching {
            json.decodeFromString<List<TakeoutWatchEntry>>(rawJson)
        }.getOrElse { ex ->
            return AppResult.Error(
                AppError.ParseError("Not a valid Google Takeout JSON array (${ex.message?.take(80)}).")
            )
        }

        if (entries.isEmpty()) {
            return AppResult.Error(AppError.ParseError("The Takeout file contains no history entries."))
        }

        val musicEntries = entries.filter { entry ->
            entry.header.equals("YouTube Music", ignoreCase = true) ||
                entry.subtitles?.any { it.name?.endsWith(" - Topic", ignoreCase = true) == true } == true
        }.ifEmpty { entries }

        val countsByNorm = LinkedHashMap<String, Pair<String, Int>>()
        val songsByKey = LinkedHashMap<String, SongProfile>()
        var totalPlays = 0

        for (entry in musicEntries) {
            val rawChannel = entry.subtitles?.firstOrNull()?.name ?: continue
            val artistName = cleanArtistName(rawChannel)
            if (artistName.isBlank()) continue

            val norm = normalizeArtistName(artistName)
            if (norm.isBlank()) continue

            totalPlays++
            val existing = countsByNorm[norm]
            countsByNorm[norm] = if (existing == null) {
                artistName to 1
            } else {
                existing.first to (existing.second + 1)
            }

            val rawTitle = entry.title?.removePrefix("Watched ")?.trim().orEmpty()
            if (rawTitle.isNotBlank()) {
                val key = normalizeSongKey(artistName, rawTitle)
                val existingSong = songsByKey[key]
                songsByKey[key] = if (existingSong == null) {
                    SongProfile(
                        title = rawTitle,
                        artistName = artistName,
                        normalizedKey = key,
                        playCount = 1,
                        source = ArtistSource.YOUTUBE_TAKEOUT
                    )
                } else {
                    existingSong.copy(playCount = existingSong.playCount + 1)
                }
            }
        }

        return buildResult(countsByNorm, songsByKey.values.toList(), totalPlays, maxArtists)
    }

    private fun buildResult(
        countsByNorm: Map<String, Pair<String, Int>>,
        songs: List<SongProfile>,
        totalItems: Int,
        maxArtists: Int
    ): AppResult<TakeoutImportResult> {
        if (countsByNorm.isEmpty()) {
            return AppResult.Error(
                AppError.ParseError("No artists were found in this Takeout file.")
            )
        }

        val sorted = countsByNorm.values
            .sortedByDescending { it.second }
            .take(maxArtists)

        val maxCount = sorted.first().second.coerceAtLeast(1)
        val profiles = sorted.map { (name, count) ->
            ArtistProfile(
                name = name,
                relationship = ArtistRelationship.FOLLOWED,
                source = ArtistSource.YOUTUBE_TAKEOUT,
                isPinned = false,
                playCount = count,
                affinityWeight = (0.4f + 0.6f * (count.toFloat() / maxCount)).coerceIn(0.4f, 1.0f)
            )
        }

        return AppResult.Success(
            TakeoutImportResult(
                totalPlaysParsed = totalItems,
                uniqueArtistsFound = countsByNorm.size,
                topArtists = profiles,
                songs = songs
            )
        )
    }

    /** RFC 4180-compatible single-line CSV parser supporting quoted fields and escaped quotes. */
    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun cleanArtistName(raw: String): String {
        var cleaned = raw.trim()
        cleaned = cleaned.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
        cleaned = cleaned.replace(Regex("\\s*Official\\s*(Artist\\s*)?Channel$", RegexOption.IGNORE_CASE), "")
        cleaned = cleaned.replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
        return cleaned.trim()
    }
}
