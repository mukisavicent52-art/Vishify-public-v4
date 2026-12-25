package com.example.data.bulkimport

import android.net.Uri

enum class BulkRowStatus {
    READY,
    NEEDS_REVIEW,
    DUPLICATE,
    INVALID,
    UPLOADING,
    SUCCEEDED,
    UPDATED,
    SKIPPED,
    FAILED
}

data class StagedAudioFile(
    val uri: Uri,
    val displayName: String
)

data class BulkSongRow(
    val rowNumber: Int,
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "Afrobeat",
    val coverArtworkUrl: String? = null,
    val audioHttpsUrl: String = "",
    val matchedAudioUri: Uri? = null,
    val matchedAudioName: String? = null,
    val lyricsLrc: String? = null,
    val releaseDate: String? = null,
    val published: Boolean = true,
    val downloadable: Boolean = true,
    val featured: Boolean = false,
    val trending: Boolean = false,
    val instrumental: Boolean = false,
    val publicAccess: Boolean = true,
    val validationError: String? = null,
    val isDuplicate: Boolean = false,
    val sourceLabel: String = "CSV",
    val songId: String? = null,
    val existingTrackId: String? = null,
    val matchedArtistId: String? = null,
    val matchedArtistCode: String? = null,
    val artistMatchConfidence: ArtistMatchConfidence = ArtistMatchConfidence.HIGH,
    val artistMatchSource: ArtistMatchSource = ArtistMatchSource.CSV_COLUMN,
    val needsReview: Boolean = false,
    val approved: Boolean = true,
    val matchNote: String? = null,
    val candidateArtists: List<com.example.data.model.Artist> = emptyList(),
    val removedSuffixes: List<String> = emptyList(),
    val primaryArtistId: String? = null,
    val artistCredits: List<com.example.data.model.TrackArtistCredit> = emptyList(),
    val featuredArtistsRaw: String = "",
    val collaboratingArtistsRaw: String = "",
    val unmatchedArtists: List<String> = emptyList(),
    val coverMatchConfidence: String? = null,
    val coverSourceUrl: String? = null,
    val coverProvider: String? = null,
    val coverAttribution: String? = null,
    val coverApproved: Boolean = true,
    val coverReviewNeeded: Boolean = false,
    val coverSearchStatus: String? = null
) {
    val hasValidAudioSource: Boolean
        get() = matchedAudioUri != null || audioHttpsUrl.trim().startsWith("https://", ignoreCase = true)

    val status: BulkRowStatus
        get() = when {
            validationError != null -> BulkRowStatus.INVALID
            (needsReview && !approved) || unmatchedArtists.isNotEmpty() -> BulkRowStatus.NEEDS_REVIEW
            isDuplicate -> BulkRowStatus.DUPLICATE
            else -> BulkRowStatus.READY
        }
}

data class BulkArtistRow(
    val rowNumber: Int,
    val name: String,
    val primaryGenre: String = "Afrobeat",
    val artistPhotoUrl: String? = null,
    val biography: String = "",
    val country: String? = null,
    val published: Boolean = true,
    val verified: Boolean = false,
    val popular: Boolean = false,
    val existingArtistId: String? = null,
    val validationError: String? = null,
    val artistId: String? = null,
    val existingArtistCode: String? = null
) {
    val isExisting: Boolean
        get() = !existingArtistId.isNullOrBlank()

    val status: BulkRowStatus
        get() = when {
            validationError != null -> BulkRowStatus.INVALID
            isExisting -> BulkRowStatus.DUPLICATE
            else -> BulkRowStatus.READY
        }
}

data class BulkRowOutcome(
    val rowNumber: Int,
    val label: String,
    val status: BulkRowStatus,
    val message: String,
    val generatedCode: String? = null
)

data class BulkImportState(
    val isRunning: Boolean = false,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val createdCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val currentStatusText: String = "",
    val outcomes: List<BulkRowOutcome> = emptyList(),
    val finished: Boolean = false,
    val summaryMessage: String? = null
)
