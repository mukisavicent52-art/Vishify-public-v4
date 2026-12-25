package com.example

import com.example.data.bulkimport.ArtistMatchConfidence
import com.example.data.bulkimport.ArtistMatchSource
import com.example.data.bulkimport.BulkCsvParser
import com.example.data.bulkimport.BulkFilenameParser
import com.example.data.bulkimport.BulkRowStatus
import com.example.data.model.Artist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkFilenameParserTest {

    private val johnBlaq = Artist(id = "art_jb", name = "John Blaq", artistCode = "ART010")
    private val eddyKenzo = Artist(id = "art_ek", name = "Eddy Kenzo", artistCode = "ART011")
    private val spiceDiana = Artist(id = "art_sd", name = "Spice Diana", artistCode = "ART012")
    private val theBen = Artist(id = "art_tb", name = "The Ben", artistCode = "ART013")
    private val catalogue = listOf(johnBlaq, eddyKenzo, spiceDiana, theBen)

    @Test
    fun recognizesAllFourJohnBlaqHyphenatedExamples() {
        val cases = listOf(
            "john-blaq-eyali-owange.mp3" to ("Eyali Owange" to emptyList()),
            "john-blaq-follow-official.mp3" to ("Follow" to listOf("official")),
            "john-blaq-maama-bulam.mp3" to ("Maama Bulam" to emptyList()),
            "john-blaq-makanika-official.mp3" to ("Makanika" to listOf("official"))
        )

        cases.forEach { (fileName, expected) ->
            val (expectedTitle, expectedRemoved) = expected
            val result = BulkFilenameParser.parseAudioFilename(
                fileName = fileName,
                existingArtists = catalogue
            )
            assertEquals("Failed artist for $fileName", "John Blaq", result.artistName)
            assertEquals("Failed artistId for $fileName", "art_jb", result.matchedArtistId)
            assertEquals("Failed artistCode for $fileName", "ART010", result.matchedArtistCode)
            assertEquals("Failed title for $fileName", expectedTitle, result.title)
            assertEquals("Failed confidence for $fileName", ArtistMatchConfidence.HIGH, result.confidence)
            assertEquals("Failed source for $fileName", ArtistMatchSource.CATALOGUE_EXACT_PREFIX, result.matchSource)
            assertFalse("Should not require review for $fileName", result.needsReview)
            assertEquals("Failed removedSuffixes for $fileName", expectedRemoved, result.removedSuffixes)
        }
    }

    @Test
    fun supportsUnderscoreSpaceCompactSlugAndNoiseSuffixStripping() {
        val underscore = BulkFilenameParser.parseAudioFilename(
            fileName = "john_blaq_follow_official_audio.mp3",
            existingArtists = catalogue
        )
        assertEquals("John Blaq", underscore.artistName)
        assertEquals("Follow", underscore.title)
        assertEquals(listOf("official audio"), underscore.removedSuffixes)
        assertEquals(ArtistMatchConfidence.HIGH, underscore.confidence)

        val space = BulkFilenameParser.parseAudioFilename(
            fileName = "John Blaq Follow (Official Video).mp3",
            existingArtists = catalogue
        )
        assertEquals("John Blaq", space.artistName)
        assertEquals("Follow", space.title)
        assertEquals(listOf("official video"), space.removedSuffixes)
        assertFalse(space.needsReview)

        val compact = BulkFilenameParser.parseAudioFilename(
            fileName = "johnblaq-follow-lyrics.mp3",
            existingArtists = catalogue
        )
        assertEquals("John Blaq", compact.artistName)
        assertEquals("Follow", compact.title)
        assertEquals(listOf("lyrics"), compact.removedSuffixes)

        val visualizer = BulkFilenameParser.parseAudioFilename(
            fileName = "eddy-kenzo-sitya-loss-visualizer.m4a",
            existingArtists = catalogue
        )
        assertEquals("Eddy Kenzo", visualizer.artistName)
        assertEquals("ART011", visualizer.matchedArtistCode)
        assertEquals("Sitya Loss", visualizer.title)
        assertEquals(listOf("visualizer"), visualizer.removedSuffixes)
    }

    @Test
    fun supportsParentheticalAliasAndLeadingArtistCode() {
        val withAlias = listOf(Artist(id = "art_jb", name = "John Blaq (JB)", artistCode = "ART010"))
        val aliasResult = BulkFilenameParser.parseAudioFilename(
            fileName = "jb-follow-audio.mp3",
            existingArtists = withAlias
        )
        assertEquals("John Blaq (JB)", aliasResult.artistName)
        assertEquals("ART010", aliasResult.matchedArtistCode)
        assertEquals("Follow", aliasResult.title)
        assertEquals(ArtistMatchSource.CATALOGUE_ALIAS, aliasResult.matchSource)
        assertEquals(ArtistMatchConfidence.HIGH, aliasResult.confidence)

        val codeResult = BulkFilenameParser.parseAudioFilename(
            fileName = "ART010-eyali-owange.mp3",
            existingArtists = catalogue
        )
        assertEquals("John Blaq", codeResult.artistName)
        assertEquals("art_jb", codeResult.matchedArtistId)
        assertEquals("Eyali Owange", codeResult.title)
        assertEquals(ArtistMatchSource.ARTIST_CODE, codeResult.matchSource)
        assertEquals(ArtistMatchConfidence.HIGH, codeResult.confidence)
    }

    @Test
    fun doesNotBlindlyAssumeFirstTwoWordsAreArtist() {
        val result = BulkFilenameParser.parseAudioFilename(
            fileName = "some-random-demo-track.mp3",
            existingArtists = catalogue
        )
        assertEquals("", result.artistName)
        assertNull(result.matchedArtistId)
        assertEquals("Some Random Demo Track", result.title)
        assertEquals(ArtistMatchConfidence.NONE, result.confidence)
        assertEquals(ArtistMatchSource.NONE, result.matchSource)
        assertTrue(result.needsReview)
    }

    @Test
    fun batchDefaultAppliesOnlyWhenNoFilenameArtistMatchesAndNeverOverridesDetectedArtist() {
        val fallback = BulkFilenameParser.parseAudioFilename(
            fileName = "some-random-demo-track.mp3",
            existingArtists = catalogue,
            defaultArtistOverride = spiceDiana
        )
        assertEquals("Spice Diana", fallback.artistName)
        assertEquals("art_sd", fallback.matchedArtistId)
        assertEquals("ART012", fallback.matchedArtistCode)
        assertEquals("Some Random Demo Track", fallback.title)
        assertEquals(ArtistMatchConfidence.MEDIUM, fallback.confidence)
        assertEquals(ArtistMatchSource.BATCH_DEFAULT, fallback.matchSource)
        assertFalse(fallback.needsReview)

        val detected = BulkFilenameParser.parseAudioFilename(
            fileName = "john-blaq-follow-official.mp3",
            existingArtists = catalogue,
            defaultArtistOverride = spiceDiana
        )
        assertEquals("John Blaq", detected.artistName)
        assertEquals("art_jb", detected.matchedArtistId)
        assertEquals("ART010", detected.matchedArtistCode)
        assertEquals("Follow", detected.title)
        assertEquals(ArtistMatchConfidence.HIGH, detected.confidence)
        assertEquals(ArtistMatchSource.CATALOGUE_EXACT_PREFIX, detected.matchSource)
    }

    @Test
    fun ambiguousArtistNamesAndFuzzyTyposRequireAdminReview() {
        val duplicateNamedArtists = listOf(
            Artist(id = "art_jb_1", name = "John Blaq", artistCode = "ART010"),
            Artist(id = "art_jb_2", name = "John Blaq", artistCode = "ART099")
        )
        val ambiguous = BulkFilenameParser.parseAudioFilename(
            fileName = "john-blaq-follow.mp3",
            existingArtists = duplicateNamedArtists
        )
        assertEquals(ArtistMatchConfidence.LOW, ambiguous.confidence)
        assertTrue(ambiguous.needsReview)
        assertEquals(2, ambiguous.candidateArtists.size)

        val typo = BulkFilenameParser.parseAudioFilename(
            fileName = "john-blak-follow.mp3",
            existingArtists = catalogue
        )
        assertEquals(ArtistMatchConfidence.LOW, typo.confidence)
        assertTrue(typo.needsReview)
        assertEquals("John Blaq", typo.candidateArtists.first().name)
    }

    @Test
    fun csvFallbackRecognizesJohnBlaqWhenArtistColumnIsBlank() {
        val csv = """
            title,artist,audio_https_url,genre
            "","" ,"https://cdn.example.com/john-blaq-eyali-owange.mp3","Afrobeat"
        """.trimIndent()

        val result = BulkCsvParser.parseSongsCsv(
            csvContent = csv,
            stagedAudioFiles = emptyList(),
            existingTracks = emptyList(),
            defaultGenre = "Afrobeat",
            defaultPublished = true,
            defaultDownloadable = true,
            existingArtists = catalogue
        )
        assertTrue(result.isSuccess)
        val row = result.getOrThrow().single()
        assertEquals("Eyali Owange", row.title)
        assertEquals("John Blaq", row.artist)
        assertEquals("art_jb", row.matchedArtistId)
        assertEquals("ART010", row.matchedArtistCode)
        assertEquals(ArtistMatchConfidence.HIGH, row.artistMatchConfidence)
        assertEquals(ArtistMatchSource.CATALOGUE_EXACT_PREFIX, row.artistMatchSource)
        assertEquals(BulkRowStatus.READY, row.status)
        assertNull(row.validationError)
    }
}
