package com.example.data.export

import androidx.annotation.Keep
import com.example.data.model.Track
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ExportCategory(val code: String, val label: String, val filePrefix: String) {
    MISSING_LYRICS("missing_lyrics", "Missing Lyrics", "VISHIFY_MISSING_LYRICS"),
    MISSING_COVERS("missing_covers", "Missing Covers", "VISHIFY_MISSING_COVERS"),
    CATALOGUE_AUDIT("catalogue_audit", "Catalogue Audit", "VISHIFY_CATALOGUE_AUDIT"),
    CHATGPT_READY("chatgpt_ready", "Prepare for ChatGPT", "VISHIFY_CHATGPT_PREP");

    companion object {
        fun fromCode(raw: String?): ExportCategory =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MISSING_LYRICS
    }
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
    CSV("csv", "text/csv", "CSV (.csv)"),
    JSON("json", "application/json", "JSON (.json)");

    companion object {
        fun fromExtension(raw: String?): ExportFormat =
            entries.firstOrNull { it.extension.equals(raw?.trim()?.removePrefix("."), ignoreCase = true) } ?: XLSX
    }
}

enum class ExportScope(val label: String) {
    SELECTED("Selected records"),
    FILTERED("All filtered records"),
    ALL_IN_CATEGORY("All records in category")
}

enum class ExportLyricsStatus(val value: String) {
    MISSING("MISSING"),
    INCOMPLETE("INCOMPLETE"),
    AVAILABLE("AVAILABLE"),
    NEEDS_REVIEW("NEEDS_REVIEW")
}

enum class ExportCoverStatus(val value: String) {
    MISSING("MISSING"),
    BROKEN_URL("BROKEN_URL"),
    INVALID_URL("INVALID_URL"),
    AVAILABLE("AVAILABLE")
}

enum class MetadataConfidence(val value: String) {
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    LOW("LOW"),
    NEEDS_MANUAL_VERIFICATION("NEEDS_MANUAL_VERIFICATION")
}

data class ExportFilter(
    val artistQuery: String = "",
    val genre: String = "",
    val language: String = "",
    val releaseYear: String = "",
    val includeIncompleteLyrics: Boolean = true,
    val includeMissingCovers: Boolean = true,
    val includeBrokenCovers: Boolean = true,
    val includeInvalidCovers: Boolean = true,
    val searchQuery: String = ""
)

data class MissingLyricsExportRow(
    val trackDocId: String,
    val songId: String,
    val artistId: String,
    val artistName: String,
    val songTitle: String,
    val currentGenre: String,
    val audioUrl: String,
    val coverUrl: String,
    val lyrics: String,
    val lyricsLanguage: String,
    val albumName: String,
    val releaseYear: String,
    val missingFields: List<String>,
    val adminNotes: String,
    val lyricsStatus: ExportLyricsStatus
)

data class MissingCoverExportRow(
    val trackDocId: String,
    val songId: String,
    val artistId: String,
    val artistName: String,
    val songTitle: String,
    val genre: String,
    val albumName: String,
    val releaseYear: String,
    val audioUrl: String,
    val currentCoverUrl: String,
    val coverStatus: ExportCoverStatus,
    val missingFields: List<String>,
    val coverGenerationPrompt: String,
    val adminNotes: String
)

data class CatalogueAuditExportRow(
    val trackDocId: String,
    val songId: String,
    val artistId: String,
    val artistName: String,
    val songTitle: String,
    val currentGenre: String,
    val albumName: String,
    val releaseYear: String,
    val audioUrl: String,
    val coverUrl: String,
    val lyricsStatus: ExportLyricsStatus,
    val coverStatus: ExportCoverStatus,
    val metadataConfidence: MetadataConfidence,
    val missingFields: List<String>,
    val adminNotes: String
)

data class ChatGptPrepRecord(
    val songId: String,
    val artistId: String,
    val artistName: String,
    val songTitle: String,
    val currentGenre: String,
    val albumName: String,
    val releaseYear: String,
    val audioUrl: String,
    val coverUrl: String,
    val lyrics: String,
    val lyricsLanguage: String,
    val missingFields: List<String>,
    val requestedActions: List<String>,
    val coverGenerationPrompt: String,
    val adminNotes: String
)

data class ExportPackageResult(
    val category: ExportCategory,
    val format: ExportFormat,
    val scope: ExportScope,
    val fileName: String,
    val exportDate: String,
    val recordCount: Int,
    val bytes: ByteArray,
    val summaryNote: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExportPackageResult) return false
        return fileName == other.fileName &&
            recordCount == other.recordCount &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + recordCount
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

data class AiImportFieldChange(
    val fieldName: String,
    val label: String,
    val originalValue: String,
    val proposedValue: String,
    val isApprovedField: Boolean,
    val isAccepted: Boolean,
    val verificationStatus: String,
    val validationWarning: String? = null
)

data class AiImportRowPreview(
    val rowKey: String,
    val sourceLabel: String,
    val rawSongId: String,
    val rawArtistId: String,
    val matchedTrack: Track? = null,
    val verificationStatus: String = "MATCHED",
    val fieldChanges: List<AiImportFieldChange> = emptyList(),
    val error: String? = null,
    val isDuplicate: Boolean = false,
    val needsManualVerification: Boolean = false
) {
    val isValidMatch: Boolean
        get() = matchedTrack != null && error == null && !isDuplicate

    val hasAnyAcceptedChange: Boolean
        get() = isValidMatch && fieldChanges.any { it.isAccepted && it.validationWarning == null }
}

data class AiImportValidationSummary(
    val sourceFileName: String,
    val sourceFormat: ExportFormat,
    val totalRows: Int,
    val matchedRows: Int,
    val rejectedRows: Int,
    val duplicateRows: Int,
    val manualVerificationRows: Int,
    val protectedApprovedFields: Int,
    val previews: List<AiImportRowPreview>
)

data class AiImportApplyResult(
    val appliedTracks: Int,
    val metadataUpdated: Int,
    val coversUpdated: Int,
    val lyricsUpdated: Int,
    val failedTracks: Int,
    val errors: List<String>
)

@Keep
@IgnoreExtraProperties
data class ExportHistoryEntry(
    @DocumentId val id: String = "",
    val exportCategory: String = "",
    val exportFormat: String = "",
    val exportScope: String = "",
    val recordCount: Int = 0,
    val fileName: String = "",
    val exportDate: String = "",
    val status: String = "success",
    val errorMessage: String? = null,
    val adminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("exportCategory", exportCategory.take(40))
        put("exportFormat", exportFormat.take(16))
        put("exportScope", exportScope.take(32))
        put("recordCount", recordCount.coerceAtLeast(0))
        put("fileName", fileName.take(200))
        put("exportDate", exportDate.take(32))
        put("status", status.take(24))
        errorMessage?.trim()?.takeIf { it.isNotBlank() }?.let { put("errorMessage", it.take(400)) }
        put("adminUid", adminUid)
        put("createdAt", FieldValue.serverTimestamp())
    }
}
