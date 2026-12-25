package com.example

import com.example.data.idmanagement.IdEntityType
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.lyrics.LyricsImportCandidate
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Artist
import com.example.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VishifyV3CorrectionsTest {

    private fun track(
        id: String,
        songCode: String,
        title: String,
        artist: String = "Eddy Kenzo",
        lyrics: String? = null,
        instrumental: Boolean = false,
        published: Boolean = true
    ) = Track(
        id = id,
        songCode = songCode,
        title = title,
        artistName = artist,
        genre = "Afrobeat",
        audioUrl = "https://example.com/$id.mp3",
        lyrics = lyrics,
        instrumental = instrumental,
        status = if (published) "approved" else "draft",
        publicAccess = published
    )

    @Test
    fun idEntityType_fromCodeAndValidation() {
        assertEquals(IdEntityType.SONG, IdEntityType.fromCode("SNG001"))
        assertEquals(IdEntityType.ARTIST, IdEntityType.fromCode("art042"))
        assertEquals(IdEntityType.AUDIO, IdEntityType.fromCode("AUD1234"))
        assertEquals(IdEntityType.COVER, IdEntityType.fromCode("COV007"))
        assertEquals(IdEntityType.ARTIST_IMAGE, IdEntityType.fromCode("IMG009"))
        assertEquals(IdEntityType.LYRICS, IdEntityType.fromCode("LYR010"))
        assertEquals(IdEntityType.BATCH, IdEntityType.fromCode("BAT002"))
        assertEquals(IdEntityType.ACTIVITY, IdEntityType.fromCode("ACT005"))
        assertEquals(IdEntityType.DELETED, IdEntityType.fromCode("DEL001"))
        assertNull(IdEntityType.fromCode("SNG1"))
        assertNull(IdEntityType.fromCode("random"))
        assertEquals(12, IdEntityType.SONG.extractNumber("SNG012"))
    }

    @Test
    fun missingLyricsCounter_usesLinkedLyricsRecordsAndExcludesInstrumentals() {
        val tWithLinkedLyrics = track("t1", "SNG001", "Linked Lyrics Song", lyrics = null)
        val tWithDraftLyrics = track("t2", "SNG002", "Draft Lyrics Song", lyrics = null)
        val tInstrumental = track("t3", "SNG003", "Beat Only", lyrics = null, instrumental = true)
        val tTrulyMissing = track("t4", "SNG004", "Missing Song", lyrics = null)
        val tUnpublishedMissing = track("t5", "SNG005", "Unpublished Song", lyrics = null, published = false)

        val lyricsMap = mapOf(
            "t1" to LyricsRecord(
                id = "t1",
                lyricsCode = "LYR001",
                songDocId = "t1",
                songCode = "SNG001",
                format = "plain",
                content = "Line one of real lyrics\nLine two of real lyrics",
                status = LyricsStatus.AVAILABLE.value,
                published = true
            ),
            "t2" to LyricsRecord(
                id = "t2",
                lyricsCode = "LYR002",
                songDocId = "t2",
                songCode = "SNG002",
                format = "plain",
                content = "Draft line one of lyrics\nDraft line two",
                status = LyricsStatus.DRAFT.value,
                published = false
            )
        )

        val missingCount = LyricsManagementUtils.countMissingLyricsForPublishedTracks(
            tracks = listOf(tWithLinkedLyrics, tWithDraftLyrics, tInstrumental, tTrulyMissing, tUnpublishedMissing),
            lyricsBySongDocId = lyricsMap
        )
        assertEquals(1, missingCount)

        // Instrumental should evaluate as AVAILABLE (not MISSING)
        val (instStatus, _) = LyricsManagementUtils.evaluateTrackLyricsStatus(tInstrumental, null)
        assertEquals(LyricsStatus.AVAILABLE, instStatus)
    }

    @Test
    fun markInBatchDuplicates_flagsConflictingRowsWithoutAffectingValidUniqueRows() {
        val t1 = track("t1", "SNG001", "Song One")
        val t2 = track("t2", "SNG002", "Song Two")
        val candidates = listOf(
            LyricsImportCandidate(
                key = "k1",
                sourceLabel = "Row 2",
                rawSongId = "SNG001",
                content = "First version of lyrics for song one",
                detectedFormat = "plain",
                matchedTrack = t1
            ),
            LyricsImportCandidate(
                key = "k2",
                sourceLabel = "Row 3",
                rawSongId = "SNG001",
                content = "Second conflicting version for song one",
                detectedFormat = "plain",
                matchedTrack = t1
            ),
            LyricsImportCandidate(
                key = "k3",
                sourceLabel = "Row 4",
                rawSongId = "SNG002",
                content = "Clean valid lyrics for song two",
                detectedFormat = "plain",
                matchedTrack = t2
            )
        )

        val checked = LyricsManagementUtils.markInBatchDuplicates(candidates)
        assertTrue(checked[0].isAmbiguous)
        assertFalse(checked[0].isValidAndMatched)
        assertTrue(checked[1].isAmbiguous)
        assertFalse(checked[1].isValidAndMatched)
        assertFalse(checked[2].isAmbiguous)
        assertTrue(checked[2].isValidAndMatched)
    }

    @Test
    fun parseLyricsCsv_detectsDuplicateSongIdsAndParsesOptionalMetadata() {
        val t1 = track("t1", "SNG001", "Song One")
        val t2 = track("t2", "SNG002", "Song Two")
        val csv = """
            song_id,title,artist,format,language,source,rights_status,lyrics
            "SNG001","Song One","Eddy Kenzo","plain","English","label","cleared","First complete verse for song one"
            "SNG001","Song One","Eddy Kenzo","plain","English","label","cleared","Duplicate row targeting song one"
            "SNG002","Song Two","Eddy Kenzo","lrc","Luganda","publisher","cleared","[00:01.00] Clean synchronized line"
        """.trimIndent()

        val result = LyricsManagementUtils.parseLyricsCsv(csv, listOf(t1, t2), emptyMap())
        assertTrue(result.isSuccess)
        val rows = result.getOrThrow()
        assertEquals(3, rows.size)
        assertTrue(rows[0].isAmbiguous)
        assertTrue(rows[1].isAmbiguous)
        assertNotNull(rows[0].validationError)
        assertTrue(rows[2].isValidAndMatched)
        assertEquals("Luganda", rows[2].language)
        assertEquals("publisher", rows[2].source)
        assertEquals("cleared", rows[2].rightsStatus)
    }

    @Test
    fun detectIdConflicts_reportsDuplicateSongAndArtistCodes() {
        val conflicts = LyricsManagementUtils.detectIdConflicts(
            tracks = listOf(track("t1", "SNG001", "A"), track("t2", "SNG001", "B")),
            artists = listOf(
                Artist(id = "a1", artistCode = "ART001", name = "Artist A"),
                Artist(id = "a2", artistCode = "ART001", name = "Artist B")
            )
        )
        assertEquals(2, conflicts.size)
        assertTrue(conflicts.any { it.entityType == IdEntityType.SONG && it.code == "SNG001" })
        assertTrue(conflicts.any { it.entityType == IdEntityType.ARTIST && it.code == "ART001" })
    }
}
