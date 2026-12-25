package com.example

import com.example.data.export.AiResultImportParser
import com.example.data.export.CatalogueExportEngine
import com.example.data.export.ExportCategory
import com.example.data.export.ExportCoverStatus
import com.example.data.export.ExportFilter
import com.example.data.export.ExportFormat
import com.example.data.export.ExportLyricsStatus
import com.example.data.export.ExportScope
import com.example.data.export.MetadataConfidence
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.model.Artist
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class BulkExportAiTest {

    private val artist1 = Artist(
        id = "art_doc_1",
        name = "Azawi",
        artistCode = "ART001",
        primaryGenre = "Afrobeat"
    )
    private val artist2 = Artist(
        id = "art_doc_2",
        name = "Levixone",
        artistCode = "ART002",
        primaryGenre = "Gospel"
    )
    private val artistsById = mapOf(artist1.id to artist1, artist2.id to artist2)

    private val trackMissingBoth = Track(
        id = "trk_1",
        title = "Quinamino",
        artistId = "art_doc_1",
        artistName = "Azawi",
        artistCode = "ART001",
        songCode = "SNG001",
        album = "African Music",
        genre = "Afrobeat",
        releaseDate = "2021-10-09",
        audioUrl = "https://res.cloudinary.com/demo/video/upload/sng001.mp3",
        coverUrl = null,
        lyrics = null,
        publicAccess = true,
        status = TrackStatus.APPROVED.value
    )

    private val trackIncompleteLyricsBrokenCover = Track(
        id = "trk_2",
        title = "Turn The Replay",
        artistId = "art_doc_2",
        artistName = "Levixone",
        artistCode = "ART002",
        songCode = "SNG002",
        album = "",
        genre = "Gospel",
        releaseDate = "2022-05-01",
        audioUrl = "https://res.cloudinary.com/demo/video/upload/sng002.mp3",
        coverUrl = "https://res.cloudinary.com/demo/image/upload/broken.jpg",
        lyrics = "Short line only",
        publicAccess = false,
        status = TrackStatus.DRAFT.value
    )

    private val trackInvalidCoverCompleteLyrics = Track(
        id = "trk_3",
        title = "Kampala Breeze",
        artistId = "art_doc_1",
        artistName = "Azawi",
        artistCode = "ART001",
        songCode = "SNG003",
        album = "Singles",
        genre = "Ugandan Pop",
        releaseDate = "2023-03-14",
        audioUrl = "https://res.cloudinary.com/demo/video/upload/sng003.mp3",
        coverUrl = "http://insecure.example.com/cover.jpg",
        lyrics = "Verse one shining bright over Kampala hills\nChorus echoes softly through the evening air\nWe dance together under golden starlight",
        publicAccess = true,
        status = TrackStatus.APPROVED.value
    )

    private val trackInstrumental = Track(
        id = "trk_4",
        title = "Nile Instrumental",
        artistId = "art_doc_2",
        artistName = "Levixone",
        artistCode = "ART002",
        songCode = "SNG004",
        album = "Beats",
        genre = "Instrumental",
        releaseDate = "2024-01-01",
        audioUrl = "https://res.cloudinary.com/demo/video/upload/sng004.mp3",
        coverUrl = "https://res.cloudinary.com/demo/image/upload/ok.jpg",
        instrumental = true,
        publicAccess = true,
        status = TrackStatus.APPROVED.value
    )

    private val allTracks = listOf(
        trackMissingBoth,
        trackIncompleteLyricsBrokenCover,
        trackInvalidCoverCompleteLyrics,
        trackInstrumental
    )

    private val lyricsMap = mapOf(
        "trk_3" to LyricsRecord(
            id = "trk_3",
            lyricsCode = "LYR003",
            songDocId = "trk_3",
            songCode = "SNG003",
            format = "plain",
            language = "English",
            content = trackInvalidCoverCompleteLyrics.lyrics!!,
            status = LyricsStatus.AVAILABLE.value,
            published = true
        ),
        "trk_2" to LyricsRecord(
            id = "trk_2",
            lyricsCode = "LYR002",
            songDocId = "trk_2",
            songCode = "SNG002",
            format = "plain",
            language = "Luganda",
            content = "Short line only",
            status = LyricsStatus.NEEDS_REVIEW.value,
            published = false
        )
    )

    private val auditMap = mapOf(
        "trk_2" to "Cover ERROR: HTTP 404 Not Found"
    )

    @Test
    fun test01_missingLyricsExport_excludesInstrumentalAndComplete() {
        val rows = CatalogueExportEngine.buildMissingLyricsRows(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            filter = ExportFilter(includeIncompleteLyrics = true),
            scope = ExportScope.ALL_IN_CATEGORY
        )
        assertEquals(listOf("SNG001", "SNG002"), rows.map { it.songId })
        assertEquals(ExportLyricsStatus.MISSING, rows[0].lyricsStatus)
        assertEquals(ExportLyricsStatus.NEEDS_REVIEW, rows[1].lyricsStatus)
        assertTrue(rows[0].adminNotes.contains("Original-language"))
        assertEquals("ART001", rows[0].artistId)
        assertEquals("2021", rows[0].releaseYear)
    }

    @Test
    fun test02_missingCoversExport_detectsMissingBrokenInvalidAndSafePrompt() {
        val rows = CatalogueExportEngine.buildMissingCoverRows(
            tracks = allTracks,
            artistsById = artistsById,
            mediaAuditResults = auditMap,
            scope = ExportScope.ALL_IN_CATEGORY
        )
        assertEquals(listOf("SNG001", "SNG002", "SNG003"), rows.map { it.songId })
        assertEquals(ExportCoverStatus.MISSING, rows[0].coverStatus)
        assertEquals(ExportCoverStatus.BROKEN_URL, rows[1].coverStatus)
        assertEquals(ExportCoverStatus.INVALID_URL, rows[2].coverStatus)
        rows.forEach { r ->
            assertTrue(r.coverGenerationPrompt.contains("No artist portrait"))
            assertTrue(r.coverGenerationPrompt.contains("no copyrighted logos"))
            assertTrue(r.coverGenerationPrompt.contains(r.songTitle))
        }
    }

    @Test
    fun test03_selectedRecordsExport_onlyExportsCheckedTracks() {
        val rows = CatalogueExportEngine.buildMissingCoverRows(
            tracks = allTracks,
            artistsById = artistsById,
            mediaAuditResults = auditMap,
            selectedTrackIds = setOf("trk_2"),
            scope = ExportScope.SELECTED
        )
        assertEquals(1, rows.size)
        assertEquals("SNG002", rows.first().songId)
    }

    @Test
    fun test04_filteredRecordsExport_byArtistGenreLanguageYear() {
        val byGenre = CatalogueExportEngine.buildMissingLyricsRows(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            filter = ExportFilter(genre = "Gospel"),
            scope = ExportScope.FILTERED
        )
        assertEquals(listOf("SNG002"), byGenre.map { it.songId })

        val byLang = CatalogueExportEngine.buildMissingLyricsRows(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            filter = ExportFilter(language = "Luganda"),
            scope = ExportScope.FILTERED
        )
        assertEquals(listOf("SNG002"), byLang.map { it.songId })

        val byYear = buildMissingCoversRowsCompat()
        assertEquals(listOf("SNG001"), byYear)
    }

    private fun buildMissingCoversRowsCompat(): List<String> =
        CatalogueExportEngine.buildMissingCoverRows(
            tracks = allTracks,
            artistsById = artistsById,
            mediaAuditResults = auditMap,
            filter = ExportFilter(artistQuery = "Azawi", releaseYear = "2021"),
            scope = ExportScope.FILTERED
        ).map { it.songId }

    @Test
    fun test05_xlsxCsvJsonFormats_andExactFilenames() {
        val rows = CatalogueExportEngine.buildMissingLyricsRows(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            scope = ExportScope.ALL_IN_CATEGORY
        )

        val xlsx = CatalogueExportEngine.exportMissingLyrics(rows, ExportFormat.XLSX, ExportScope.ALL_IN_CATEGORY, "2026-12-19")
        assertEquals("VISHIFY_MISSING_LYRICS_2026-12-19.xlsx", xlsx.fileName)
        val zipEntries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsx.bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                zipEntries.add(e.name)
                z.closeEntry()
                e = z.nextEntry
            }
        }
        assertTrue("[Content_Types].xml" in zipEntries)
        assertTrue("xl/worksheets/sheet1.xml" in zipEntries)
        assertTrue("xl/worksheets/sheet2.xml" in zipEntries)

        // Round-trip XLSX back through AiResultImportParser
        val parsedXlsx = AiResultImportParser.parseXlsxRows(ByteArrayInputStream(xlsx.bytes))
        assertEquals(2, parsedXlsx.size)
        assertEquals("SNG001", parsedXlsx[0]["songid"])
        assertEquals("ART001", parsedXlsx[0]["artistid"])

        val csv = CatalogueExportEngine.exportMissingLyrics(rows, ExportFormat.CSV, ExportScope.ALL_IN_CATEGORY, "2026-12-19")
        assertEquals("VISHIFY_MISSING_LYRICS_2026-12-19.csv", csv.fileName)
        val csvText = csv.bytes.toString(Charsets.UTF_8)
        assertTrue(csvText.contains("\"song_id\",\"artist_id\""))
        assertTrue(csvText.contains("\"SNG001\""))

        // Formula injection neutralization
        assertEquals("\"'=CMD()\"", CatalogueExportEngine.escapeCsvCell("=CMD()", sanitizeFormula = true))
        assertEquals("\"SNG001\"", CatalogueExportEngine.escapeCsvCell("SNG001", sanitizeFormula = true))

        val json = CatalogueExportEngine.exportMissingLyrics(rows, ExportFormat.JSON, ExportScope.ALL_IN_CATEGORY, "2026-12-19")
        assertEquals("VISHIFY_MISSING_LYRICS_2026-12-19.json", json.fileName)
        val jsonText = json.bytes.toString(Charsets.UTF_8)
        assertTrue(jsonText.contains("\"export_date\": \"2026-12-19\""))
        assertTrue(jsonText.contains("\"record_count\": 2"))
        assertTrue(jsonText.contains("\"export_category\": \"missing_lyrics\""))
        assertTrue(jsonText.contains("NEEDS_MANUAL_VERIFICATION"))
    }

    @Test
    fun test06_idPreservation_andNoAdminPiiInExports() {
        val auditRows = CatalogueExportEngine.buildCatalogueAuditRows(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            mediaAuditResults = auditMap,
            scope = ExportScope.ALL_IN_CATEGORY
        )
        val pkg = CatalogueExportEngine.exportCatalogueAudit(auditRows, ExportFormat.JSON, ExportScope.ALL_IN_CATEGORY, "2026-12-19")
        val text = pkg.bytes.toString(Charsets.UTF_8)
        assertTrue(text.contains("\"song_id\": \"SNG001\""))
        assertTrue(text.contains("\"artist_id\": \"ART001\""))
        assertFalse(text.contains("birungicatherine069@gmail.com"))
        assertFalse(text.contains("adminUid"))
        assertFalse(text.contains("passcode"))

        val sng2 = auditRows.first { it.songId == "SNG002" }
        assertTrue("album_name" in sng2.missingFields)
        assertTrue("cover_url" in sng2.missingFields)
        assertNotNull(sng2.metadataConfidence)
        assertTrue(sng2.metadataConfidence in MetadataConfidence.entries)
    }

    @Test
    fun test07_aiResultReimport_diffAndApprovedProtection() {
        val json = """
            {
              "records": [
                {
                  "song_id": "SNG001",
                  "artist_id": "ART001",
                  "song_title": "Quinamino (Remastered)",
                  "cover_url": "https://res.cloudinary.com/demo/image/upload/new_cover.jpg",
                  "lyrics": "First original lyric line\nSecond original lyric line\nThird original lyric line",
                  "lyrics_language": "Luganda"
                }
              ]
            }
        """.trimIndent()
        val res = AiResultImportParser.parseAndValidate(
            bytes = json.toByteArray(Charsets.UTF_8),
            fileName = "chatgpt_return.json",
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap
        ).getOrThrow()

        assertEquals(1, res.matchedRows)
        assertEquals(0, res.rejectedRows)
        assertEquals(1, res.protectedApprovedFields) // song_title on approved track SNG001

        val preview = res.previews.first()
        val titleChange = preview.fieldChanges.first { it.fieldName == "song_title" }
        assertTrue(titleChange.isApprovedField)
        assertFalse(titleChange.isAccepted) // Protected! Requires explicit admin opt-in.

        val coverChange = preview.fieldChanges.first { it.fieldName == "cover_url" }
        assertFalse(coverChange.isApprovedField)
        assertTrue(coverChange.isAccepted) // Was missing, safe to pre-select.

        val lyricsChange = preview.fieldChanges.first { it.fieldName == "lyrics" }
        assertTrue(lyricsChange.isAccepted)
    }

    @Test
    fun test08_duplicateUnknownMissingAndMismatchedIds_rejected() {
        val csv = """
            song_id,artist_id,song_title,lyrics
            "","ART001","Quinamino","Should fail title-only match"
            "SNG999","ART001","Ghost Track","Unknown ID should fail"
            "SNG001","ART002","Quinamino","Mismatched artist ID should fail"
            "SNG002","ART002","Turn The Replay","Duplicate row 1 in batch"
            "SNG002","ART002","Turn The Replay","Duplicate row 2 in batch"
        """.trimIndent()
        val res = AiResultImportParser.parseAndValidate(
            bytes = csv.toByteArray(Charsets.UTF_8),
            fileName = "bad_ids.csv",
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap
        ).getOrThrow()

        assertEquals(0, res.matchedRows)
        assertEquals(5, res.rejectedRows)
        assertEquals(2, res.duplicateRows)
        assertTrue(res.previews[0].error!!.contains("Title-only matching is disabled"))
        assertTrue(res.previews[1].error!!.contains("Unknown song_id"))
        assertTrue(res.previews[2].error!!.contains("artist_id mismatch"))
        assertTrue(res.previews[3].isDuplicate)
        assertTrue(res.previews[4].isDuplicate)
    }

    @Test
    fun test09_coverUrlValidation_rejectsUnsafeUrls() {
        assertTrue(CatalogueExportEngine.isValidStrictHttpsUrl("https://res.cloudinary.com/demo/image/upload/a.jpg"))
        assertFalse(CatalogueExportEngine.isValidStrictHttpsUrl("http://res.cloudinary.com/demo/a.jpg"))
        assertFalse(CatalogueExportEngine.isValidStrictHttpsUrl("javascript:alert(1)"))
        assertFalse(CatalogueExportEngine.isValidStrictHttpsUrl("file:///etc/passwd"))
        assertFalse(CatalogueExportEngine.isValidStrictHttpsUrl("https://bad host.com/a.jpg"))
        assertFalse(CatalogueExportEngine.isValidStrictHttpsUrl("https://no-dot-host/a.jpg"))

        val json = """
            [{"song_id":"SNG001","artist_id":"ART001","cover_url":"javascript:alert(1)"}]
        """.trimIndent()
        val res = AiResultImportParser.parseAndValidate(
            bytes = json.toByteArray(Charsets.UTF_8),
            fileName = "unsafe_cover.json",
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap
        ).getOrThrow()
        val coverChange = res.previews.first().fieldChanges.first { it.fieldName == "cover_url" }
        assertNotNull(coverChange.validationWarning)
        assertFalse(coverChange.isAccepted)
    }

    @Test
    fun test10_chatGptPrepAndManualVerificationSentinel_preservesExistingTrackFields() {
        val originalAudio = trackMissingBoth.audioUrl
        val prep = CatalogueExportEngine.buildChatGptPrepRecords(
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap,
            mediaAuditResults = auditMap,
            scope = ExportScope.ALL_IN_CATEGORY
        )
        assertEquals(3, prep.size) // SNG004 instrumental + complete is skipped
        assertTrue(prep[0].requestedActions.contains("FIND_ORIGINAL_LANGUAGE_LYRICS"))
        assertTrue(prep[0].requestedActions.contains("GENERATE_UNIQUE_COVER_PROMPT"))
        // Export is strictly read-only on catalogue tracks
        assertEquals(originalAudio, trackMissingBoth.audioUrl)

        val pkg = CatalogueExportEngine.exportChatGptPrep(prep, ExportFormat.JSON, ExportScope.ALL_IN_CATEGORY, "2026-12-19")
        assertEquals("VISHIFY_CHATGPT_PREP_2026-12-19.json", pkg.fileName)
        val parsed = AiResultImportParser.parseAndValidate(
            bytes = """[{"song_id":"SNG001","artist_id":"ART001","lyrics":"NEEDS_MANUAL_VERIFICATION"}]""".toByteArray(Charsets.UTF_8),
            fileName = "manual_flag.json",
            tracks = allTracks,
            artistsById = artistsById,
            lyricsBySongDocId = lyricsMap
        ).getOrThrow()
        assertEquals(1, parsed.manualVerificationRows)
        val lyricChange = parsed.previews.first().fieldChanges.first()
        assertFalse(lyricChange.isAccepted)
        assertEquals("NEEDS_MANUAL_VERIFICATION", lyricChange.verificationStatus)
    }
    @Test
    fun test13_chatGptPrepFlagsMissingPermanentIdsAndInvalidAudio() {
        val legacyTrack = Track(
            id = "legacy_doc_1",
            title = "Known Song",
            artistId = "missing_artist_doc",
            artistName = "",
            genre = "Afrobeat",
            audioUrl = "not-a-valid-url",
            coverUrl = null,
            songCode = null,
            artistCode = null,
            status = TrackStatus.DRAFT.value
        )
        val rows = CatalogueExportEngine.buildChatGptPrepRecords(
            tracks = listOf(legacyTrack),
            artistsById = emptyMap(),
            lyricsBySongDocId = emptyMap(),
            scope = ExportScope.ALL_IN_CATEGORY
        )
        assertEquals(1, rows.size)
        val row = rows.single()
        assertTrue(row.missingFields.contains("song_id"))
        assertTrue(row.missingFields.contains("artist_id"))
        assertTrue(row.missingFields.contains("audio_url"))
        assertTrue(row.missingFields.contains("artist_record_link"))
        assertTrue(row.requestedActions.contains("REVIEW_PERMANENT_SONG_ID"))
        assertTrue(row.adminNotes.contains("do not invent them"))
    }

    @Test
    fun test14_catalogueAuditUsesActiveFirebaseGenreCatalogue() {
        val track = trackMissingBoth.copy(genre = "Lugaflow")
        val rows = CatalogueExportEngine.buildCatalogueAuditRows(
            tracks = listOf(track),
            artistsById = artistsById,
            lyricsBySongDocId = emptyMap(),
            availableGenreNames = setOf("Afrobeat", "Gospel"),
            scope = ExportScope.ALL_IN_CATEGORY
        )
        assertEquals(1, rows.size)
        assertTrue(rows.single().missingFields.contains("uncertain_genre"))
    }

    @Test
    fun test15_chatGptPrepResolvesArtistNameFromLinkedArtistRecord() {
        val track = trackMissingBoth.copy(artistName = "")
        val rows = CatalogueExportEngine.buildChatGptPrepRecords(
            tracks = listOf(track),
            artistsById = artistsById,
            lyricsBySongDocId = emptyMap(),
            scope = ExportScope.SELECTED,
            selectedTrackIds = setOf(track.id)
        )
        assertEquals("Azawi", rows.single().artistName)
        assertFalse(rows.single().missingFields.contains("artist_name"))
    }

    @Test
    fun test16_aiImportRejectsMissingArtistIdEvenWhenSongIdMatches() {
        val result = AiResultImportParser.validateRecords(
            rawRows = listOf(mapOf("song_id" to "SNG001", "song_title" to "Corrected Title")),
            sourceFileName = "missing-artist-id.csv",
            sourceFormat = ExportFormat.CSV,
            tracks = listOf(trackMissingBoth),
            artistsById = artistsById,
            lyricsBySongDocId = emptyMap()
        )
        assertEquals(1, result.rejectedRows)
        assertEquals("MISSING_ARTIST_ID", result.previews.single().verificationStatus)
        assertFalse(result.previews.single().hasAnyAcceptedChange)
    }

}
