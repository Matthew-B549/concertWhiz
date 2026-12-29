package com.concertwhiz.app

import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.domain.model.ListeningItemType
import com.concertwhiz.app.domain.usecase.ParseTakeoutJsonUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParseTakeoutJsonUseCaseTest {

    private val parser = ParseTakeoutJsonUseCase()

    @Test
    fun `parses YouTube Music Takeout JSON and strips Topic suffixes`() {
        val sampleJson = """
            [
              {
                "header": "YouTube Music",
                "title": "Watched Let It Happen",
                "subtitles": [{"name": "Tame Impala - Topic"}]
              },
              {
                "header": "YouTube Music",
                "title": "Watched Borderline",
                "subtitles": [{"name": "Tame Impala - Topic"}]
              },
              {
                "header": "YouTube Music",
                "title": "Watched Time (You and I)",
                "subtitles": [{"name": "Khruangbin - Topic"}]
              },
              {
                "header": "YouTube",
                "title": "Watched Random Tech Review",
                "subtitles": [{"name": "TechChannel"}]
              }
            ]
        """.trimIndent()

        val result = parser.parseString(sampleJson)
        assertTrue(result is AppResult.Success)
        val data = (result as AppResult.Success).data

        assertEquals(3, data.totalPlaysParsed)
        assertEquals(2, data.uniqueArtistsFound)
        assertEquals("Tame Impala", data.topArtists[0].name)
        assertEquals(2, data.topArtists[0].playCount)
        assertEquals("Khruangbin", data.topArtists[1].name)
        assertEquals(1, data.topArtists[1].playCount)
    }

    @Test
    fun `parses YouTube Music library CSV using Artist Name 1 and handles quoted commas`() {
        val sampleCsv = """
            Video ID,Song Title,Album Title,Artist Name 1,Artist Name 2,Artist Name 3
            1On-ZHfTWOo,Optimistic,Kid A,Radiohead,Colin Greenwood,Nigel Godrich
            2Ab-CDfTWOo,"Everything, In Its Right Place",Kid A,Radiohead,Thom Yorke,Nigel Godrich
            8901V1M5lDk,Otherside,Californication,Red Hot Chili Peppers,Flea,Rick Rubin
            xEJkR5hNCgU,Out Loud,Neon Pill,Cage The Elephant,Matthew Shultz,John Hill
        """.trimIndent()

        val result = parser.parseString(sampleCsv)
        assertTrue(result is AppResult.Success)
        val data = (result as AppResult.Success).data

        assertEquals(4, data.totalPlaysParsed)
        assertEquals(3, data.uniqueArtistsFound)
        assertEquals("Radiohead", data.topArtists[0].name)
        assertEquals(2, data.topArtists[0].playCount)
        // Producers / secondary credits (Rick Rubin, Nigel Godrich) must not pollute artists
        assertTrue(data.topArtists.none { it.name == "Rick Rubin" || it.name == "Nigel Godrich" })
    }

    @Test
    fun `parses YouTube Music watch-history HTML, filters non-music, decodes entities, and extracts video IDs`() {
        val sampleHtml = """
            <html><head><title>My Activity History</title></head><body><div class="mdl-grid">
            <div class="outer-cell mdl-cell mdl-cell--12-col mdl-shadow--2dp"><div class="mdl-grid">
              <div class="header-cell mdl-cell mdl-cell--12-col"><p class="mdl-typography--title">YouTube Music<br></p></div>
              <div class="content-cell mdl-cell mdl-cell--6-col mdl-typography--body-1">Watched <a href="https://music.youtube.com/watch?v=GwKYErIF3VE">Why Won&#39;t They Talk To Me?</a><br><a href="https://www.youtube.com/channel/UC1">Tame Impala - Topic</a><br>Dec 26, 2026, 12:39:19 AM EST<br></div>
            </div></div>
            <div class="outer-cell mdl-cell mdl-cell--12-col mdl-shadow--2dp"><div class="mdl-grid">
              <div class="header-cell mdl-cell mdl-cell--12-col"><p class="mdl-typography--title">YouTube Music<br></p></div>
              <div class="content-cell mdl-cell mdl-cell--6-col mdl-typography--body-1">Watched <a href="https://music.youtube.com/watch?v=GwKYErIF3VE">Why Won&#39;t They Talk To Me?</a><br><a href="https://www.youtube.com/channel/UC1">Tame Impala - Topic</a><br>Dec 25, 2026, 11:00:00 PM EST<br></div>
            </div></div>
            <div class="outer-cell mdl-cell mdl-cell--12-col mdl-shadow--2dp"><div class="mdl-grid">
              <div class="header-cell mdl-cell mdl-cell--12-col"><p class="mdl-typography--title">YouTube Music<br></p></div>
              <div class="content-cell mdl-cell mdl-cell--6-col mdl-typography--body-1">Watched <a href="https://music.youtube.com/watch?v=abc12345678">Rock &amp; Roll</a><br><a href="https://www.youtube.com/channel/UC2">Led Zeppelin - Topic</a><br>Dec 24, 2026<br></div>
            </div></div>
            <div class="outer-cell mdl-cell mdl-cell--12-col mdl-shadow--2dp"><div class="mdl-grid">
              <div class="header-cell mdl-cell mdl-cell--12-col"><p class="mdl-typography--title">YouTube<br></p></div>
              <div class="content-cell mdl-cell mdl-cell--6-col mdl-typography--body-1">Watched <a href="https://www.youtube.com/watch?v=tech1234567">PCB Design Tutorial</a><br><a href="https://www.youtube.com/channel/UC3">Electronics Lab</a><br>Dec 24, 2026<br></div>
            </div></div>
            </div></body></html>
        """.trimIndent()

        val result = parser.parseString(sampleHtml)
        assertTrue(result is AppResult.Success)
        val data = (result as AppResult.Success).data

        assertEquals(3, data.totalPlaysParsed)
        assertEquals(2, data.uniqueArtistsFound)
        assertEquals("Tame Impala", data.topArtists[0].name)
        assertEquals(2, data.topArtists[0].playCount)
        assertEquals("Led Zeppelin", data.topArtists[1].name)
        assertEquals(1, data.topArtists[1].playCount)

        val tameSong = data.songs.first { it.artistName == "Tame Impala" }
        assertEquals("Why Won't They Talk To Me?", tameSong.title)
        assertEquals(2, tameSong.playCount)
        assertEquals("GwKYErIF3VE", tameSong.youtubeVideoId)
        assertEquals("https://i.ytimg.com/vi/GwKYErIF3VE/hqdefault.jpg", tameSong.artworkUrl)

        val zepSong = data.songs.first { it.artistName == "Led Zeppelin" }
        assertEquals("Rock & Roll", zepSong.title)

        // Verify month/year-only monthlyRecords were extracted (YYYY-MM accuracy max)
        val decTameArtist = data.monthlyRecords.first {
            it.yearMonth == "2026-12" &&
                it.itemType == ListeningItemType.ARTIST &&
                it.normalizedKey == "tameimpala"
        }
        assertEquals(2, decTameArtist.playCount)
        assertTrue(data.monthlyRecords.all { it.yearMonth.matches(Regex("\\d{4}-\\d{2}")) })
    }

    @Test
    fun `ignores dates inside song titles when extracting watch-history HTML yearMonth`() {
        val sampleHtml = """
            <html><body><div class="mdl-grid">
            <div class="outer-cell mdl-cell mdl-cell--12-col mdl-shadow--2dp"><div class="mdl-grid">
              <div class="header-cell mdl-cell mdl-cell--12-col"><p class="mdl-typography--title">YouTube Music<br></p></div>
              <div class="content-cell mdl-cell mdl-cell--6-col mdl-typography--body-1">Watched <a href="https://music.youtube.com/watch?v=ee32FzmaHNw">Keep On Chooglin&#39; (Live At The Oakland Coliseum / January 31, 1970)</a><br><a href="https://www.youtube.com/channel/UCRb">Creedence Clearwater Revival - Topic</a><br>Nov 26, 2026, 8:06:08 PM EST<br></div>
            </div></div>
            </div></body></html>
        """.trimIndent()

        val result = parser.parseString(sampleHtml)
        assertTrue(result is AppResult.Success)
        val data = (result as AppResult.Success).data
        assertEquals(
            setOf("2026-11"),
            data.monthlyRecords.map { it.yearMonth }.toSet()
        )
    }

    @Test
    fun `returns ParseError on invalid content`() {
        val result = parser.parseString("{not valid json")
        assertTrue(result is AppResult.Error)
    }
}
