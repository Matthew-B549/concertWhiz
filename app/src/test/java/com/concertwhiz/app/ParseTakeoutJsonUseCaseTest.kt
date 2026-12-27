package com.concertwhiz.app

import com.concertwhiz.app.core.util.AppResult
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
    fun `returns ParseError on invalid content`() {
        val result = parser.parseString("{not valid json")
        assertTrue(result is AppResult.Error)
    }
}
