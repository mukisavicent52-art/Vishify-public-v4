package com.example.data.idmanagement

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class IdEntityType(val prefix: String, val counterKey: String, val label: String) {
    SONG("SNG", "song", "Song"),
    ARTIST("ART", "artist", "Artist"),
    AUDIO("AUD", "audio", "Song Audio"),
    COVER("COV", "cover", "Song Cover"),
    ARTIST_IMAGE("IMG", "artist_image", "Artist Image"),
    LYRICS("LYR", "lyrics", "Lyrics"),
    BATCH("BAT", "batch", "Lyrics Batch"),
    ACTIVITY("ACT", "activity", "Activity"),
    DELETED("DEL", "deleted", "Deleted Record");

    fun formatCode(number: Int): String = "$prefix${number.coerceAtLeast(1).toString().padStart(3, '0')}"

    fun isValidCode(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return Regex("^${prefix}\\d{3,}$").matches(raw.trim().uppercase())
    }

    fun extractNumber(raw: String?): Int? {
        if (!isValidCode(raw)) return null
        return raw!!.trim().substring(prefix.length).toIntOrNull()
    }

    companion object {
        fun fromCode(raw: String?): IdEntityType? {
            val clean = raw?.trim()?.uppercase().orEmpty()
            if (clean.length < 6) return null
            return entries.firstOrNull { it.isValidCode(clean) }
        }
    }
}

enum class LyricsStatus(val value: String, val label: String) {
    AVAILABLE("available", "Available"),
    MISSING("missing", "Missing Lyrics"),
    DRAFT("draft", "Draft Lyrics"),
    NEEDS_REVIEW("needs_review", "Needs Review");

    companion object {
        fun fromRaw(raw: String?): LyricsStatus {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.value == clean } ?: MISSING
        }
    }
}

enum class LyricsApprovalMode(val value: String, val label: String) {
    MANUAL("manual", "Manual Approval"),
    AUTO("auto", "Automatic Publishing");

    companion object {
        fun fromRaw(raw: String?): LyricsApprovalMode =
            entries.firstOrNull { it.value.equals(raw?.trim(), true) } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class MediaAssetRecord(
    @DocumentId val id: String = "",
    val assetCode: String = "",
    val assetType: String = "",
    val parentType: String = "",
    val parentDocId: String = "",
    val parentCode: String = "",
    val url: String = "",
    val publicId: String? = null,
    val format: String? = null,
    val bytes: Long? = null,
    val status: String = "active",
    val previousAssetCode: String? = null,
    val replacedByAssetCode: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("assetCode", assetCode.trim().uppercase())
        put("assetType", assetType.trim().lowercase())
        put("parentType", if (parentType.trim().equals("track", true)) "song" else parentType.trim().lowercase())
        put("parentDocId", parentDocId.trim())
        put("parentCode", parentCode.trim().uppercase())
        put("url", url.trim().take(1000))
        publicId?.trim()?.takeIf { it.isNotBlank() }?.let { put("publicId", it.take(300)) }
        format?.trim()?.takeIf { it.isNotBlank() }?.let { put("format", it.take(32)) }
        bytes?.takeIf { it >= 0L }?.let { put("bytes", it) }
        put("status", status.trim().lowercase())
        previousAssetCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("previousAssetCode", it.uppercase()) }
        replacedByAssetCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("replacedByAssetCode", it.uppercase()) }
        put("createdByUid", createdByUid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class LyricsRecord(
    @DocumentId val id: String = "",
    val lyricsCode: String = "",
    val songDocId: String = "",
    val songCode: String = "",
    val songTitle: String = "",
    val artistName: String = "",
    val format: String = "plain",
    val language: String? = null,
    val content: String = "",
    val status: String = LyricsStatus.DRAFT.value,
    val published: Boolean = false,
    val version: Int = 1,
    val source: String? = null,
    val rightsStatus: String? = null,
    val validationNotes: String? = null,
    val sourceFile: String? = null,
    val batchCode: String? = null,
    val createdByUid: String? = null,
    val createdByEmail: String? = null,
    val updatedByUid: String = "",
    val updatedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: LyricsStatus get() = LyricsStatus.fromRaw(status)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("lyricsCode", lyricsCode.trim().uppercase())
        put("songDocId", songDocId.trim())
        put("songCode", songCode.trim().uppercase())
        put("songTitle", songTitle.trim().take(120))
        put("artistName", artistName.trim().take(100))
        put("format", if (format.equals("lrc", true)) "lrc" else "plain")
        language?.trim()?.takeIf { it.isNotBlank() }?.let { put("language", it.take(40)) }
        put("content", content.take(20_000))
        put("status", LyricsStatus.fromRaw(status).value)
        put("published", published)
        put("version", version.coerceAtLeast(1))
        source?.trim()?.takeIf { it.isNotBlank() }?.let { put("source", it.take(80)) }
        rightsStatus?.trim()?.takeIf { it.isNotBlank() }?.let { put("rightsStatus", it.take(40)) }
        validationNotes?.trim()?.takeIf { it.isNotBlank() }?.let { put("validationNotes", it.take(500)) }
        sourceFile?.trim()?.takeIf { it.isNotBlank() }?.let { put("sourceFile", it.take(200)) }
        batchCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("batchCode", it.uppercase().take(32)) }
        createdByUid?.trim()?.takeIf { it.isNotBlank() }?.let { put("createdByUid", it) }
        createdByEmail?.trim()?.takeIf { it.isNotBlank() }?.let { put("createdByEmail", it.take(160)) }
        put("updatedByUid", updatedByUid)
        put("updatedByEmail", updatedByEmail.take(160))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class LyricsVersionEntry(
    @DocumentId val id: String = "",
    val versionNumber: Int = 1,
    val content: String = "",
    val previousContent: String? = null,
    val format: String = "plain",
    val status: String = LyricsStatus.DRAFT.value,
    val editedByUid: String = "",
    val editedByEmail: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("versionNumber", versionNumber.coerceAtLeast(1))
        put("content", content.take(20_000))
        previousContent?.take(20_000)?.let { put("previousContent", it) }
        put("format", if (format.equals("lrc", true)) "lrc" else "plain")
        put("status", LyricsStatus.fromRaw(status).value)
        put("editedByUid", editedByUid)
        put("editedByEmail", editedByEmail.take(160))
        put("reason", reason.take(300))
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class LyricsImportBatch(
    @DocumentId val id: String = "",
    val batchCode: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val sourceFile: String = "",
    val sourceType: String = "csv",
    val approvalMode: String = LyricsApprovalMode.MANUAL.value,
    val totalRecords: Int = 0,
    val matchedRecords: Int = 0,
    val failedRecords: Int = 0,
    val draftRecords: Int = 0,
    val publishedRecords: Int = 0,
    val completionStatus: String = "completed",
    val failedDetails: List<String> = emptyList(),
    val processedKeys: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "batchCode" to batchCode.trim().uppercase(),
        "adminUid" to adminUid,
        "adminEmail" to adminEmail.take(160),
        "sourceFile" to sourceFile.take(200),
        "sourceType" to sourceType.take(24),
        "approvalMode" to LyricsApprovalMode.fromRaw(approvalMode).value,
        "totalRecords" to totalRecords.coerceAtLeast(0),
        "matchedRecords" to matchedRecords.coerceAtLeast(0),
        "failedRecords" to failedRecords.coerceAtLeast(0),
        "draftRecords" to draftRecords.coerceAtLeast(0),
        "publishedRecords" to publishedRecords.coerceAtLeast(0),
        "completionStatus" to completionStatus.take(40),
        "failedDetails" to failedDetails.take(200).map { it.take(300) },
        "processedKeys" to processedKeys.take(500).map { it.take(160) },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class DeletedRecordEntry(
    @DocumentId val id: String = "",
    val deletedCode: String = "",
    val entityType: String = "",
    val entityCode: String = "",
    val entityDocId: String = "",
    val displayName: String = "",
    val relatedSummary: String = "",
    val restorableJson: String? = null,
    val deletedByUid: String = "",
    val deletedByEmail: String = "",
    @ServerTimestamp val deletedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("deletedCode", deletedCode.trim().uppercase())
        put("entityType", entityType.trim().lowercase())
        put("entityCode", entityCode.trim().uppercase())
        put("entityDocId", entityDocId.trim())
        put("displayName", displayName.take(200))
        put("relatedSummary", relatedSummary.take(500))
        restorableJson?.takeIf { it.isNotBlank() }?.let { put("restorableJson", it.take(15_000)) }
        put("deletedByUid", deletedByUid)
        put("deletedByEmail", deletedByEmail.take(160))
        put("deletedAt", FieldValue.serverTimestamp())
    }
}

data class IdConflictReport(
    val entityType: IdEntityType,
    val code: String,
    val conflictingDocIds: List<String>,
    val descriptions: List<String>
)

data class LegacyMigrationReport(
    val songsMigrated: Int = 0,
    val artistsMigrated: Int = 0,
    val assetsRegistered: Int = 0,
    val tracksLinkedToArtists: Int = 0,
    val conflicts: List<IdConflictReport> = emptyList(),
    val errors: List<String> = emptyList()
)

data class CatalogueAuditRow(
    val trackDocId: String,
    val songCode: String,
    val title: String,
    val artistName: String,
    val status: LyricsStatus,
    val isTrackPublished: Boolean,
    val reason: String
)

data class CatalogueAuditState(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val lastScanTimestampMs: Long? = null,
    val nextPageIndex: Int = 0,
    val nextCursorDocId: String? = null,
    val isPaused: Boolean = false,
    val availableCount: Int = 0,
    val missingCount: Int = 0,
    val draftCount: Int = 0,
    val needsReviewCount: Int = 0,
    val instrumentalCount: Int = 0,
    val rows: List<CatalogueAuditRow> = emptyList(),
    val conflicts: List<IdConflictReport> = emptyList(),
    val lastError: String? = null
)

@Keep
@IgnoreExtraProperties
data class CatalogueAuditSnapshot(
    @DocumentId val id: String = "current",
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val availableCount: Int = 0,
    val missingCount: Int = 0,
    val draftCount: Int = 0,
    val needsReviewCount: Int = 0,
    val instrumentalCount: Int = 0,
    val conflictCount: Int = 0,
    val nextCursorDocId: String? = null,
    val isPaused: Boolean = false,
    val status: String = "completed",
    val lastScanTimestampMs: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(): Map<String, Any> = buildMap {
        put("scannedCount", scannedCount.coerceAtLeast(0))
        put("totalCount", totalCount.coerceAtLeast(0))
        put("availableCount", availableCount.coerceAtLeast(0))
        put("missingCount", missingCount.coerceAtLeast(0))
        put("draftCount", draftCount.coerceAtLeast(0))
        put("needsReviewCount", needsReviewCount.coerceAtLeast(0))
        put("instrumentalCount", instrumentalCount.coerceAtLeast(0))
        put("conflictCount", conflictCount.coerceAtLeast(0))
        nextCursorDocId?.takeIf { it.isNotBlank() }?.let { put("nextCursorDocId", it.take(128)) }
        put("isPaused", isPaused)
        put("status", status.take(32))
        put("lastScanTimestampMs", lastScanTimestampMs.coerceAtLeast(0L))
        put("updatedByUid", updatedByUid)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

data class UniversalIdSearchResult(
    val code: String,
    val entityType: IdEntityType,
    val title: String,
    val subtitle: String,
    val status: String,
    val targetDocId: String,
    val targetSection: String
)
