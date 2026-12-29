package com.concertwhiz.app.domain.usecase

import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ArtistRelationship
import com.concertwhiz.app.domain.model.ArtistSource
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.model.MonthlyListeningRecord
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
    val titleUrl: String? = null,
    val time: String? = null,
    val subtitles: List<TakeoutSubtitle>? = null
)

@Serializable
private data class TakeoutSubtitle(
    val name: String? = null
)

/**
 * Client-side parser for Google Takeout YouTube Music exports.
 *
 * Supports:
 * 1. HTML watch history exports (e.g. `watch-history.html`, Google Takeout's default format)
 * 2. JSON history exports (e.g. `watch-history.json` / `music-history.json`)
 * 3. CSV library exports (e.g. `music library songs.csv` with `Song Title`, `Album Title`, `Artist Name 1`)
 *
 * Aggregates artist and song frequency counts without storing any per-play timestamps.
 */
@Singleton
class ParseTakeoutJsonUseCase @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val anchorRegex = Regex(
        """<a\s+[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val videoIdRegex = Regex("""[?&]v=([A-Za-z0-9_-]{6,})""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val numericEntityRegex = Regex("""&#(x?[0-9a-fA-F]+);""")
    private val usDateRegex = Regex(
        """\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2},\s+(\d{4})\b""",
        RegexOption.IGNORE_CASE
    )
    private val euDateRegex = Regex(
        """\b\d{1,2}\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{4})\b""",
        RegexOption.IGNORE_CASE
    )
    private val isoYearMonthRegex = Regex("""\b(\d{4})-(0[1-9]|1[0-2])\b""")

    private val monthNameToNumber = mapOf(
        "jan" to "01", "feb" to "02", "mar" to "03", "apr" to "04",
        "may" to "05", "jun" to "06", "jul" to "07", "aug" to "08",
        "sep" to "09", "oct" to "10", "nov" to "11", "dec" to "12"
    )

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
        return when {
            trimmed.startsWith("[") -> parseJsonHistory(trimmed, maxArtists)
            isHtmlTakeout(trimmed) -> parseHtmlHistory(trimmed, maxArtists)
            else -> parseCsvLibrary(trimmed, maxArtists)
        }
    }

    private fun isHtmlTakeout(trimmed: String): Boolean {
        val head = trimmed.take(512)
        return head.startsWith("<") && (
            head.contains("<html", ignoreCase = true) ||
                head.contains("<!doctype html", ignoreCase = true) ||
                head.contains("outer-cell", ignoreCase = true)
            )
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
        val monthlyByKey = LinkedHashMap<String, MonthlyListeningRecord>()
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

            val yearMonth = extractYearMonth(entry.time)
            val videoId = entry.titleUrl?.let { videoIdRegex.find(it)?.groupValues?.getOrNull(1) }
            val thumbUrl = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

            if (yearMonth != null) {
                accumulateMonthly(
                    map = monthlyByKey,
                    yearMonth = yearMonth,
                    itemType = ListeningItemType.ARTIST,
                    normalizedKey = norm,
                    displayName = artistName,
                    artistName = artistName,
                    artworkUrl = thumbUrl,
                    youtubeVideoId = null
                )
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
                if (yearMonth != null) {
                    accumulateMonthly(
                        map = monthlyByKey,
                        yearMonth = yearMonth,
                        itemType = ListeningItemType.SONG,
                        normalizedKey = key,
                        displayName = rawTitle,
                        artistName = artistName,
                        artworkUrl = thumbUrl,
                        youtubeVideoId = videoId
                    )
                }
            }
        }

        return buildResult(
            countsByNorm = countsByNorm,
            songs = songsByKey.values.toList(),
            totalItems = totalPlays,
            maxArtists = maxArtists,
            monthlyRecords = monthlyByKey.values.toList()
        )
    }

    private data class ParsedHtmlEntry(
        val header: String,
        val isMusic: Boolean,
        val artistName: String,
        val songTitle: String,
        val videoId: String?,
        val yearMonth: String?
    )

    /**
     * Linear-time scanner for Google Takeout `watch-history.html` exports (handles 20MB+ files
     * without regex backtracking or splitting the whole file into a list of strings).
     */
    private fun parseHtmlHistory(rawHtml: String, maxArtists: Int): AppResult<TakeoutImportResult> {
        val cellMarker = """<div class="outer-cell"""
        val titleStartMarker = """<p class="mdl-typography--title">"""
        val contentStartMarker = """<div class="content-cell"""

        val allEntries = ArrayList<ParsedHtmlEntry>(1024)
        var searchPos = rawHtml.indexOf(cellMarker)
        if (searchPos == -1) {
            return AppResult.Error(
                AppError.ParseError("Could not find any Takeout activity entries in this HTML file.")
            )
        }

        while (searchPos != -1) {
            val nextCellPos = rawHtml.indexOf(cellMarker, searchPos + cellMarker.length)
            val cellEnd = if (nextCellPos == -1) rawHtml.length else nextCellPos

            val header = extractBetween(rawHtml, titleStartMarker, "</p>", searchPos, cellEnd)
                ?.let { stripTagsAndUnescape(it) }
                .orEmpty()

            val contentOpen = rawHtml.indexOf(contentStartMarker, searchPos)
            if (contentOpen != -1 && contentOpen < cellEnd) {
                val contentTagEnd = rawHtml.indexOf('>', contentOpen)
                val contentClose = if (contentTagEnd != -1) rawHtml.indexOf("</div>", contentTagEnd) else -1
                if (contentTagEnd != -1 && contentClose != -1 && contentClose <= cellEnd) {
                    val contentBody = rawHtml.substring(contentTagEnd + 1, contentClose)
                    val links = anchorRegex.findAll(contentBody).toList()
                    if (links.size >= 2) {
                        val videoHref = links[0].groupValues[1]
                        val rawTitle = stripTagsAndUnescape(links[0].groupValues[2])
                            .removePrefix("Watched ")
                            .trim()
                        val rawChannel = stripTagsAndUnescape(links[1].groupValues[2])
                        val artistName = cleanArtistName(rawChannel)

                        if (artistName.isNotBlank() && normalizeArtistName(artistName).isNotBlank()) {
                            val isMusic = header.equals("YouTube Music", ignoreCase = true) ||
                                rawChannel.endsWith(" - Topic", ignoreCase = true) ||
                                videoHref.contains("music.youtube.com", ignoreCase = true)
                            val videoId = videoIdRegex.find(videoHref)?.groupValues?.getOrNull(1)
                            // Extract date ONLY from the timestamp text after the last </a> link,
                            // so dates inside song/live-album titles (e.g. "January 31, 1970") are ignored.
                            val timestampTail = contentBody.substring(links.last().range.last + 1)
                            val yearMonth = extractYearMonth(timestampTail)
                            allEntries.add(
                                ParsedHtmlEntry(
                                    header = header,
                                    isMusic = isMusic,
                                    artistName = artistName,
                                    songTitle = rawTitle,
                                    videoId = videoId,
                                    yearMonth = yearMonth
                                )
                            )
                        }
                    }
                }
            }

            searchPos = nextCellPos
        }

        if (allEntries.isEmpty()) {
            return AppResult.Error(
                AppError.ParseError("No artists were found in this Takeout HTML file.")
            )
        }

        val selectedEntries = allEntries.filter { it.isMusic }.ifEmpty { allEntries }
        val countsByNorm = LinkedHashMap<String, Pair<String, Int>>()
        val songsByKey = LinkedHashMap<String, SongProfile>()
        val monthlyByKey = LinkedHashMap<String, MonthlyListeningRecord>()
        var totalPlays = 0

        for (entry in selectedEntries) {
            val norm = normalizeArtistName(entry.artistName)
            if (norm.isBlank()) continue

            totalPlays++
            val existing = countsByNorm[norm]
            countsByNorm[norm] = if (existing == null) {
                entry.artistName to 1
            } else {
                existing.first to (existing.second + 1)
            }

            val thumbUrl = entry.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
            if (entry.yearMonth != null) {
                accumulateMonthly(
                    map = monthlyByKey,
                    yearMonth = entry.yearMonth,
                    itemType = ListeningItemType.ARTIST,
                    normalizedKey = norm,
                    displayName = entry.artistName,
                    artistName = entry.artistName,
                    artworkUrl = thumbUrl,
                    youtubeVideoId = null
                )
            }

            if (entry.songTitle.isNotBlank()) {
                val key = normalizeSongKey(entry.artistName, entry.songTitle)
                val existingSong = songsByKey[key]
                songsByKey[key] = if (existingSong == null) {
                    SongProfile(
                        title = entry.songTitle,
                        artistName = entry.artistName,
                        normalizedKey = key,
                        playCount = 1,
                        source = ArtistSource.YOUTUBE_TAKEOUT,
                        artworkUrl = thumbUrl,
                        youtubeVideoId = entry.videoId
                    )
                } else {
                    existingSong.copy(
                        playCount = existingSong.playCount + 1,
                        artworkUrl = existingSong.artworkUrl ?: thumbUrl,
                        youtubeVideoId = existingSong.youtubeVideoId ?: entry.videoId
                    )
                }
                if (entry.yearMonth != null) {
                    accumulateMonthly(
                        map = monthlyByKey,
                        yearMonth = entry.yearMonth,
                        itemType = ListeningItemType.SONG,
                        normalizedKey = key,
                        displayName = entry.songTitle,
                        artistName = entry.artistName,
                        artworkUrl = thumbUrl,
                        youtubeVideoId = entry.videoId
                    )
                }
            }
        }

        return buildResult(
            countsByNorm = countsByNorm,
            songs = songsByKey.values.toList(),
            totalItems = totalPlays,
            maxArtists = maxArtists,
            monthlyRecords = monthlyByKey.values.toList()
        )
    }

    private fun accumulateMonthly(
        map: MutableMap<String, MonthlyListeningRecord>,
        yearMonth: String,
        itemType: ListeningItemType,
        normalizedKey: String,
        displayName: String,
        artistName: String,
        artworkUrl: String?,
        youtubeVideoId: String?
    ) {
        val composite = "$yearMonth|${itemType.name}|$normalizedKey"
        val existing = map[composite]
        map[composite] = if (existing == null) {
            MonthlyListeningRecord(
                yearMonth = yearMonth,
                itemType = itemType,
                normalizedKey = normalizedKey,
                displayName = displayName,
                artistName = artistName,
                playCount = 1,
                artworkUrl = artworkUrl,
                youtubeVideoId = youtubeVideoId
            )
        } else {
            existing.copy(
                playCount = existing.playCount + 1,
                artworkUrl = existing.artworkUrl ?: artworkUrl,
                youtubeVideoId = existing.youtubeVideoId ?: youtubeVideoId
            )
        }
    }

    /** Extracts ONLY `YYYY-MM` (month/year accuracy max) from a timestamp string. */
    private fun extractYearMonth(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        isoYearMonthRegex.find(raw)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            if (year in 2005..2100) return "${m.groupValues[1]}-${m.groupValues[2]}"
        }
        usDateRegex.find(raw)?.let { m ->
            val year = m.groupValues[2].toIntOrNull() ?: return null
            if (year !in 2005..2100) return null
            val month = monthNameToNumber[m.groupValues[1].lowercase().take(3)] ?: return null
            return "${m.groupValues[2]}-$month"
        }
        euDateRegex.find(raw)?.let { m ->
            val year = m.groupValues[2].toIntOrNull() ?: return null
            if (year !in 2005..2100) return null
            val month = monthNameToNumber[m.groupValues[1].lowercase().take(3)] ?: return null
            return "${m.groupValues[2]}-$month"
        }
        return null
    }

    private fun extractBetween(
        source: String,
        startMarker: String,
        endMarker: String,
        fromIndex: Int,
        limitIndex: Int
    ): String? {
        val start = source.indexOf(startMarker, fromIndex)
        if (start == -1 || start >= limitIndex) return null
        val contentStart = start + startMarker.length
        val end = source.indexOf(endMarker, contentStart)
        if (end == -1 || end > limitIndex) return null
        return source.substring(contentStart, end)
    }

    private fun stripTagsAndUnescape(html: String): String {
        val noTags = htmlTagRegex.replace(html, "")
        return unescapeHtml(noTags).trim()
    }

    private fun unescapeHtml(text: String): String {
        if (!text.contains('&')) return text
        val decodedNumeric = numericEntityRegex.replace(text) { match ->
            val raw = match.groupValues[1]
            val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        return decodedNumeric
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&emsp;", " ")
    }

    private fun buildResult(
        countsByNorm: Map<String, Pair<String, Int>>,
        songs: List<SongProfile>,
        totalItems: Int,
        maxArtists: Int,
        monthlyRecords: List<MonthlyListeningRecord> = emptyList()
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
                songs = songs,
                monthlyRecords = monthlyRecords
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
