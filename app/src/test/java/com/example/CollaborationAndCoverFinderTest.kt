package com.example

import com.example.data.bulkimport.BulkCsvParser
import com.example.data.coverfinder.CoverMatchConfidence
import com.example.data.coverfinder.CoverProvider
import com.example.data.coverfinder.CoverSearchCandidate
import com.example.data.coverfinder.SongCoverFinder
import com.example.data.model.Artist
import com.example.data.model.ArtistRole
import com.example.data.model.Track
import com.example.data.model.TrackArtistCredit
import com.example.data.model.TrackArtistFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollaborationAndCoverFinderTest {

    @Test
    fun formatDisplayNames_handlesSingleCollabAndFeatured() {
        val solo = listOf(TrackArtistCredit("a1", "Fik Fameica", ArtistRole.PRIMARY.value, 0))
        assertEquals("Fik Fameica", TrackArtistFormatter.formatDisplayNames(solo))

        val feat = listOf(
            TrackArtistCredit("a1", "Artist One", ArtistRole.PRIMARY.value, 0),
            TrackArtistCredit("a2", "Artist Two", ArtistRole.FEATURED.value, 1)
        )
        assertEquals("Artist One feat. Artist Two", TrackArtistFormatter.formatDisplayNames(feat))

        val collabAndFeat = listOf(
            TrackArtistCredit("a1", "Artist One", ArtistRole.PRIMARY.value, 0),
            TrackArtistCredit("a2", "Artist Two", ArtistRole.COLLABORATOR.value, 1),
            TrackArtistCredit("a3", "Artist Three", ArtistRole.FEATURED.value, 2)
        )
        assertEquals("Artist One, Artist Two feat. Artist Three", TrackArtistFormatter.formatDisplayNames(collabAndFeat))
    }

    @Test
    fun normalizeCredits_deduplicatesAndEnforcesSinglePrimary() {
        val credits = listOf(
            TrackArtistCredit("a1", "Alpha", ArtistRole.PRIMARY.value, 0),
            TrackArtistCredit("a1", "Alpha Duplicate", ArtistRole.FEATURED.value, 1),
            TrackArtistCredit("a2", "Beta", ArtistRole.PRIMARY.value, 2)
        )
        val normalized = TrackArtistFormatter.normalizeCredits(credits)
        assertEquals(2, normalized.size)
        assertEquals(1, normalized.count { it.isPrimary })
        assertEquals("a1", normalized.first().artistId)
        assertEquals(ArtistRole.COLLABORATOR, normalized[1].parsedRole)
    }

    @Test
    fun changeArtistRole_preventsRemovingSolePrimary() {
        val credits = listOf(
            TrackArtistCredit("a1", "Alpha", ArtistRole.PRIMARY.value, 0),
            TrackArtistCredit("a2", "Beta", ArtistRole.FEATURED.value, 1)
        )
        // Attempting to demote sole primary leaves it primary
        val unchanged = TrackArtistFormatter.changeArtistRole(credits, "a1", ArtistRole.FEATURED)
        assertTrue(unchanged.first { it.artistId == "a1" }.isPrimary)

        // Promoting Beta demotes Alpha cleanly to collaborator
        val swapped = TrackArtistFormatter.setPrimaryArtist(credits, "a2")
        assertTrue(swapped.first { it.artistId == "a2" }.isPrimary)
        assertEquals(ArtistRole.COLLABORATOR, swapped.first { it.artistId == "a1" }.parsedRole)
    }

    @Test
    fun trackIncludesArtist_matchesPrimaryFeaturedAndCollaborator() {
        val track = Track(
            id = "t1",
            title = "Sitya Loss",
            artistId = "a1",
            primaryArtistId = "a1",
            artistName = "Artist One, Artist Three feat. Artist Two",
            artists = listOf(
                TrackArtistCredit("a1", "Artist One", ArtistRole.PRIMARY.value, 0),
                TrackArtistCredit("a3", "Artist Three", ArtistRole.COLLABORATOR.value, 1),
                TrackArtistCredit("a2", "Artist Two", ArtistRole.FEATURED.value, 2)
            )
        )
        assertTrue(TrackArtistFormatter.trackIncludesArtist(track, "a1", "Artist One"))
        assertTrue(TrackArtistFormatter.trackIncludesArtist(track, "a2", "Artist Two"))
        assertTrue(TrackArtistFormatter.trackIncludesArtist(track, "a3", "Artist Three"))
        assertFalse(TrackArtistFormatter.trackIncludesArtist(track, "a9", "Stranger"))
    }

    @Test
    fun coverFinder_scoresExactMatchHighAndDeduplicates() {
        val highScore = SongCoverFinder.scoreMatch(
            targetTitle = "Sikiwa",
            primaryArtist = "Fik Fameica",
            featuredArtists = emptyList(),
            targetAlbum = "Sikiwa",
            candidateTitle = "Sikiwa",
            candidateArtist = "Fik Fameica",
            candidateAlbum = "Sikiwa"
        )
        assertTrue("Expected high score >= 82, got $highScore", highScore >= 82)
        assertEquals(CoverMatchConfidence.HIGH, SongCoverFinder.classifyConfidence(highScore))

        val lowScore = SongCoverFinder.scoreMatch(
            targetTitle = "Sikiwa",
            primaryArtist = "Fik Fameica",
            featuredArtists = emptyList(),
            targetAlbum = "",
            candidateTitle = "Unrelated Ballad",
            candidateArtist = "Different Band",
            candidateAlbum = "Other Album"
        )
        assertEquals(CoverMatchConfidence.LOW, SongCoverFinder.classifyConfidence(lowScore))

        val c1 = CoverSearchCandidate("1", "Sikiwa", "Fik Fameica", "Single", "https://example.com/1.jpg", "https://example.com/1.jpg", "https://itunes.apple.com", CoverProvider.ITUNES, "iTunes", confidenceScore = 95, confidence = CoverMatchConfidence.HIGH)
        val c2 = c1.copy(id = "2", confidenceScore = 80)
        val deduped = SongCoverFinder.deduplicateAndRank(listOf(c2, c1))
        assertEquals(1, deduped.size)
        assertEquals(95, deduped.first().confidenceScore)
    }

    @Test
    fun coverFinder_buildsMissingArtworkCsvReport() {
        val csv = SongCoverFinder().buildMissingArtworkReportCsv(
            listOf(Triple("SNG001", "Song \"One\"", "Artist A"))
        )
        assertTrue(csv.contains("song_id,title,artist,cover_status"))
        assertTrue(csv.contains("\"SNG001\",\"Song \"\"One\"\"\",\"Artist A\",\"missing_artwork\""))
    }

    @Test
    fun bulkCsvParser_parsesMultiArtistColumnsAndFlagsUnmatchedArtists() {
        val existingArtists = listOf(
            Artist(id = "art_1", name = "Artist One", artistCode = "ART001"),
            Artist(id = "art_2", name = "Artist Two", artistCode = "ART002")
        )
        val csv = """
            title,primary_artist,featured_artists,collaborating_artists,genre,audio_https_url
            Collab Hit,Artist One,Artist Two,,Afrobeat,https://example.com/hit.mp3
            Needs Review Track,Artist One,Unknown Guest,,Afrobeat,https://example.com/rev.mp3
        """.trimIndent()

        val result = BulkCsvParser.parseSongsCsv(
            csvContent = csv,
            stagedAudioFiles = emptyList(),
            existingTracks = emptyList(),
            defaultGenre = "Afrobeat",
            defaultPublished = true,
            defaultDownloadable = true,
            existingArtists = existingArtists
        )
        assertTrue(result.isSuccess)
        val rows = result.getOrThrow()
        assertEquals(2, rows.size)

        // Row 1: Matched collaboration
        assertEquals("art_1", rows[0].primaryArtistId)
        assertEquals(2, rows[0].artistCredits.size)
        assertTrue(rows[0].unmatchedArtists.isEmpty())
        assertEquals("Artist One feat. Artist Two", rows[0].artist)

        // Row 2: Unmatched featured artist flagged for review (never auto-created)
        assertTrue(rows[1].unmatchedArtists.isNotEmpty())
        assertTrue(rows[1].needsReview)
        assertFalse(rows[1].approved)
    }
}
