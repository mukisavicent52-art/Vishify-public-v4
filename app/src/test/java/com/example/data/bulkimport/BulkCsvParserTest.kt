package com.example.data.bulkimport

import com.example.data.model.Artist
import com.example.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkCsvParserTest {

    @Test
    fun parseSongsCsv_handlesBomQuotesCommasAndNewlines() {
        val csv = "\uFEFFtitle,artist,album,genre,cover_artwork_url,audio_https_url,lyrics_lrc,release_date,published,downloadable,featured,trending,instrumental,public_access\r\n" +
            "\"Sunrise, Kampala\",\"Artist One\",\"Vol. 1\",\"Afrobeat\",\"https://cdn.example.com/c.jpg\",\"https://cdn.example.com/s.mp3\",\"[00:00.00] Line 1\n[00:05.00] \"\"Quoted\"\"\",2026-12-01,true,false,true,false,false,true\r\n"

        val result = BulkCsvParser.parseSongsCsv(
            csvContent = csv,
            stagedAudioFiles = emptyList(),
            existingTracks = emptyList(),
            defaultGenre = "Afrobeat",
            defaultPublished = false,
            defaultDownloadable = true
        )
        assertTrue(result.isSuccess)
        val rows = result.getOrThrow()
        assertEquals(1, rows.size)
        val row = rows.first()
        assertNull(row.validationError)
        assertEquals("Sunrise, Kampala", row.title)
        assertEquals("Artist One", row.artist)
        assertEquals("Vol. 1", row.album)
        assertEquals("[00:00.00] Line 1\n[00:05.00] \"Quoted\"", row.lyricsLrc)
        assertEquals("2026-12-01", row.releaseDate)
        assertTrue(row.published)
        assertTrue(row.featured)
        assertTrue(!row.downloadable)
    }

    @Test
    fun parseSongsCsv_flagsMissingAudioAndDuplicates() {
        val csv = "title,artist,audio_https_url\n" +
            "Existing Song,Known Artist,https://cdn.example.com/ok.mp3\n" +
            "Missing Audio,Another Artist,unmatched_file.mp3\n"

        val existing = listOf(Track(id = "t1", title = "existing song", artistName = "known artist"))
        val rows = BulkCsvParser.parseSongsCsv(
            csvContent = csv,
            stagedAudioFiles = emptyList(),
            existingTracks = existing,
            defaultGenre = "Afrobeat",
            defaultPublished = true,
            defaultDownloadable = true
        ).getOrThrow()

        assertEquals(BulkRowStatus.DUPLICATE, rows[0].status)
        assertEquals(BulkRowStatus.INVALID, rows[1].status)
        assertNotNull(rows[1].validationError)
    }

    @Test
    fun parseArtistsCsv_mapsCountryAndExistingArtists() {
        val csv = "name,primary_genre,artist_photo_url,biography,country,published,verified,popular\n" +
            "New Star,Dancehall,https://cdn.example.com/a.jpg,\"Bio, line\",Uganda,true,true,false\n" +
            "Existing Star,Afrobeat,,Updated bio,Kenya,true,false,true\n" +
            "Bad Photo,Afrobeat,http://insecure.example.com/a.jpg,Bio,Uganda,true,false,false\n"

        val existing = listOf(Artist(id = "artist_42", name = "existing star"))
        val rows = BulkCsvParser.parseArtistsCsv(
            csvContent = csv,
            existingArtists = existing,
            defaultGenre = "Afrobeat",
            defaultPublished = true
        ).getOrThrow()

        assertEquals(3, rows.size)
        assertEquals(BulkRowStatus.READY, rows[0].status)
        assertEquals("Uganda", rows[0].country)
        assertTrue(rows[0].verified)

        assertEquals(BulkRowStatus.DUPLICATE, rows[1].status)
        assertEquals("artist_42", rows[1].existingArtistId)
        assertTrue(rows[1].popular)

        assertEquals(BulkRowStatus.INVALID, rows[2].status)
        assertNotNull(rows[2].validationError)
    }
}
