package com.example.data.lyrics

import com.example.data.idmanagement.IdEntityType
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.model.Artist
import com.example.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IdAndLyricsUtilsTest {

    private fun track(
        id: String,
        songCode: String? = null,
        title: String,
        artistName: String,
        lyrics: String? = null,
        status: String = "approved",
        publicAccess: Boolean = true
    ) = Track(
        id = id,
        songCode = songCode,
        title = title,
        artistName = artistName,
        genre = "Afrobeat",
        audioUrl = "https://example.com/$id.mp3",
        durationMs = 180_000L,
        lyrics = lyrics,
        status = status,
        publicAccess = publicAccess
    )

    @Test
    fun idEntityType_formatsValidatesAndExtractsNumbers() {
        assertEquals("SNG001", IdEntityType.SONG.formatCode(1))
        assertEquals("SNG042", IdEntityType.SONG.formatCode(42))
        assertEquals("SNG1234", IdEntityType.SONG.formatCode(1234))
        assertEquals("ART001", IdEntityType.ARTIST.formatCode(1))
        assertEquals("AUD007", IdEntityType.AUDIO.formatCode(7))
        assertEquals("COV003", IdEntityType.COVER.formatCode(3))
        assertEquals("IMG012", IdEntityType.ARTIST_IMAGE.formatCode(12))
        assertEquals("LYR009", IdEntityType.LYRICS.formatCode(9))
        assertEquals("BAT005", IdEntityType.BATCH.formatCode(5))
        assertEquals("ACT100", IdEntityType.ACTIVITY.formatCode(100))
        assertEquals("DEL002", IdEntityType.DELETED.formatCode(2))

        assertTrue(IdEntityType.SONG.isValidCode("sng001"))
        assertTrue(IdEntityType.SONG.isValidCode("SNG1000"))
        assertFalse(IdEntityType.SONG.isValidCode("SNG12"))
        assertFalse(IdEntityType.SONG.isValidCode("ART001"))
        assertFalse(IdEntityType.SONG.isValidCode(null))

        assertEquals(1, IdEntityType.SONG.extractNumber("SNG001"))
        assertEquals(250, IdEntityType.ARTIST.extractNumber("art250"))
        assertNull(IdEntityType.SONG.extractNumber("ART001"))
        assertNull(IdEntityType.SONG.extractNumber("INVALID"))
    }

    @Test
    fun detectAndValidateLyrics_handlesPlainLrcAndInvalidInputs() {
        assertEquals("lrc", LyricsManagementUtils.detectFormat("[00:01.20] Hello Kampala"))
        assertEquals("plain", LyricsManagementUtils.detectFormat("Verse one singing under the stars"))

        val empty = LyricsManagementUtils.validateLyrics("   ")
        assertFalse(empty.isValid)
        assertEquals(LyricsStatus.MISSING, empty.status)

        val tooShort = LyricsManagementUtils.validateLyrics("Hey")
        assertFalse(tooShort.isValid)
        assertEquals(LyricsStatus.NEEDS_REVIEW, tooShort.status)

        val declaredLrcNoTimestamps = LyricsManagementUtils.validateLyrics("Plain line only here", declaredFormat = "lrc")
        assertFalse(declaredLrcNoTimestamps.isValid)
        assertEquals(LyricsStatus.NEEDS_REVIEW, declaredLrcNoTimestamps.status)

        val timestampsOnly = LyricsManagementUtils.validateLyrics("[00:01.00]\n[00:05.00]", declaredFormat = "lrc")
        assertFalse(timestampsOnly.isValid)
        assertEquals(LyricsStatus.NEEDS_REVIEW, timestampsOnly.status)

        val validLrc = LyricsManagementUtils.validateLyrics("[00:00.00] First line\n[00:04.50] Second line")
        assertTrue(validLrc.isValid)
        assertEquals("lrc", validLrc.detectedFormat)
        assertEquals(LyricsStatus.AVAILABLE, validLrc.status)

        val validPlain = LyricsManagementUtils.validateLyrics("First verse line\nSecond chorus line")
        assertTrue(validPlain.isValid)
        assertEquals("plain", validPlain.detectedFormat)
        assertEquals(LyricsStatus.AVAILABLE, validPlain.status)
    }

    @Test
    fun matchTrack_prefersSongIdAndRejectsTitleOnlyAndAmbiguous() {
        val t1 = track("doc1", "SNG001", "Kampala Night", "Azawi")
        val t2 = track("doc2", "SNG002", "Kampala Night", "Bebe Cool")
        val t3 = track("doc3", "SNG003", "Duplicate Name", "Same Artist")
        val t4 = track("doc4", "SNG004", "Duplicate Name", "Same Artist")
        val all = listOf(t1, t2, t3, t4)

        // Primary match by Song ID
        val (byId, byIdErr) = LyricsManagementUtils.matchTrack("sng001", "Wrong Title", "Wrong Artist", all)
        assertEquals("doc1", byId?.id)
        assertNull(byIdErr)

        // Missing Song ID must fail rather than guess
        val (missingId, missingIdErr) = LyricsManagementUtils.matchTrack("SNG999", "Kampala Night", "Azawi", all)
        assertNull(missingId)
        assertNotNull(missingIdErr)

        // Title-only matching must be rejected
        val (titleOnly, titleOnlyErr) = LyricsManagementUtils.matchTrack(null, "Kampala Night", null, all)
        assertNull(titleOnly)
        assertTrue(titleOnlyErr!!.contains("title-only", ignoreCase = true))

        // Unique exact (title, artist) match succeeds
        val (exact, exactErr) = LyricsManagementUtils.matchTrack(null, "kampala night", "  Azawi ", all)
        assertEquals("doc1", exact?.id)
        assertNull(exactErr)

        // Ambiguous exact (title, artist) must be rejected
        val (amb, ambErr) = LyricsManagementUtils.matchTrack(null, "Duplicate Name", "Same Artist", all)
        assertNull(amb)
        assertTrue(ambErr!!.contains("Ambiguous", ignoreCase = true))
    }

    @Test
    fun parseLyricsCsv_detectsExistingLyricsMatchesAndErrors() {
        val tracks = listOf(
            track("doc1", "SNG001", "Sunrise", "Artist A"),
            track("doc2", "SNG002", "Moonlight", "Artist B", lyrics = "Existing lyrics content here")
        )
        val csv = """
            song_id,title,artist,format,lyrics
            SNG001,Sunrise,Artist A,lrc,"[00:00.00] Good morning Uganda"
            SNG002,Moonlight,Artist B,plain,"New replacement lyrics line"
            ,Moonlight,,plain,"Missing artist should fail"
            SNG001,Sunrise,Artist A,plain,"Bad"
        """.trimIndent()

        val result = LyricsManagementUtils.parseLyricsCsv(csv, tracks, emptyMap()).getOrThrow()
        assertEquals(4, result.size)

        assertTrue(result[0].isValidAndMatched)
        assertFalse(result[0].hasExistingLyrics)
        assertEquals("lrc", result[0].detectedFormat)

        assertTrue(result[1].isValidAndMatched)
        assertTrue(result[1].hasExistingLyrics)

        assertFalse(result[2].isValidAndMatched)
        assertNotNull(result[2].validationError)

        assertFalse(result[3].isValidAndMatched)
        assertNotNull(result[3].validationError)
    }

    @Test
    fun parseLyricsZip_matchesBySongCodeAndArtistTitleFilename() {
        val tracks = listOf(
            track("doc1", "SNG001", "River Song", "Artist One"),
            track("doc2", "SNG002", "City Lights", "Artist Two")
        )
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("SNG001.lrc"))
            zos.write("[00:01.00] Flowing down the Nile".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("Artist Two - City Lights.txt"))
            zos.write("Walking through the bright city lights tonight".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("City Lights.txt"))
            zos.write("Title only file should not match".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("ignore_me.png"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
        }

        val candidates = LyricsManagementUtils.parseLyricsZip(
            ByteArrayInputStream(baos.toByteArray()),
            tracks,
            emptyMap()
        ).getOrThrow()

        assertEquals(3, candidates.size)
        val byCode = candidates.first { it.sourceLabel == "SNG001.lrc" }
        assertTrue(byCode.isValidAndMatched)
        assertEquals("doc1", byCode.matchedTrack?.id)
        assertEquals("lrc", byCode.detectedFormat)

        val byArtistTitle = candidates.first { it.sourceLabel == "Artist Two - City Lights.txt" }
        assertTrue(byArtistTitle.isValidAndMatched)
        assertEquals("doc2", byArtistTitle.matchedTrack?.id)

        val titleOnly = candidates.first { it.sourceLabel == "City Lights.txt" }
        assertFalse(titleOnly.isValidAndMatched)
    }

    @Test
    fun detectIdConflicts_reportsDuplicateSongAndArtistCodes() {
        val tracks = listOf(
            track("t1", "SNG001", "Song A", "Art"),
            track("t2", "sng001", "Song B", "Art"),
            track("t3", "SNG002", "Song C", "Art")
        )
        val artists = listOf(
            Artist(id = "a1", artistCode = "ART010", name = "One", primaryGenre = "Pop"),
            Artist(id = "a2", artistCode = "ART010", name = "Two", primaryGenre = "Pop")
        )

        val conflicts = LyricsManagementUtils.detectIdConflicts(tracks, artists)
        assertEquals(2, conflicts.size)
        assertTrue(conflicts.any { it.entityType == IdEntityType.SONG && it.code == "SNG001" && it.conflictingDocIds == listOf("t1", "t2") })
        assertTrue(conflicts.any { it.entityType == IdEntityType.ARTIST && it.code == "ART010" && it.conflictingDocIds == listOf("a1", "a2") })
    }

    @Test
    fun evaluateTrackLyricsStatus_andBuildAuditRow_coverAllFourStatuses() {
        val tMissing = track("t1", "SNG001", "No Words", "A")
        val missingRow = LyricsManagementUtils.buildAuditRow(tMissing, null)
        assertEquals(LyricsStatus.MISSING, missingRow.status)

        val tDraft = track("t2", "SNG002", "Draft Track", "A")
        val draftRec = LyricsRecord(
            id = "t2",
            lyricsCode = "LYR002",
            songDocId = "t2",
            songCode = "SNG002",
            format = "plain",
            content = "Valid draft lyrics line content",
            status = LyricsStatus.DRAFT.value,
            published = false,
            version = 1
        )
        assertEquals(LyricsStatus.DRAFT, LyricsManagementUtils.buildAuditRow(tDraft, draftRec).status)

        val availRec = draftRec.copy(status = LyricsStatus.AVAILABLE.value, published = true, version = 2)
        assertEquals(LyricsStatus.AVAILABLE, LyricsManagementUtils.buildAuditRow(tDraft, availRec).status)

        val badRec = draftRec.copy(format = "lrc", content = "Missing timestamps", status = LyricsStatus.AVAILABLE.value, published = true)
        assertEquals(LyricsStatus.NEEDS_REVIEW, LyricsManagementUtils.buildAuditRow(tDraft, badRec).status)

        val tUnmigrated = track("t3", null, "Legacy", "A", lyrics = "Legacy embedded lyrics line")
        val legacyRow = LyricsManagementUtils.buildAuditRow(tUnmigrated, null)
        assertEquals("UNMIGRATED", legacyRow.songCode)
        assertEquals(LyricsStatus.AVAILABLE, legacyRow.status)
    }
}
